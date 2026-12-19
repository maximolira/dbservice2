package cl.telemodem.jdbcservice2.unit.core;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.GregorianCalendar;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

import org.apache.calcite.sql.type.SqlTypeName;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationContext;

import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.Multimap;

import cl.telemodem.jdbcservice2.domain.core.Condition;
import cl.telemodem.jdbcservice2.domain.core.MetricsAspect;
import cl.telemodem.jdbcservice2.domain.core.QueryContextConfiguration;
import cl.telemodem.jdbcservice2.domain.index.bplustree.BPlusTree;
import cl.telemodem.jdbcservice2.domain.index.clustered.ClusteredColumnIndexLazy;
import cl.telemodem.jdbcservice2.domain.model.IndexDTO;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.types.SaveableMutableTable;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;
import cl.telemodem.jdbcservice2.infraestructure.output.providers.ColumnarDataProvider;
import cl.telemodem.jdbcservice2.infraestructure.output.providers.HashMapDataProvider;
import net.sf.jsqlparser.statement.alter.AlterExpression;
import net.sf.jsqlparser.statement.alter.AlterExpression.ColumnDataType;
import net.sf.jsqlparser.statement.create.table.ColDataType;

class SaveableMutableTableEdgeTest {

    private EngineService engine;

    @BeforeEach
    void setUp() {
        ApplicationContext ctx = mock(ApplicationContext.class);
        engine = mock(EngineService.class);
        var clusterRouter = mock(cl.telemodem.jdbcservice2.domain.mpp.ClusterRouter.class);
        when(clusterRouter.resolveTargetNode(anyString())).thenReturn("node-1");
        when(engine.getAssignedPartitions()).thenReturn(List.of("node-1"));
        when(engine.supportedDataTypes()).thenReturn(new EngineService().supportedDataTypes());
        when(ctx.getBean("engineService", EngineService.class)).thenReturn(engine);
        when(ctx.getBean(EngineService.class)).thenReturn(engine);
        when(ctx.getBean("configClusterRouter", cl.telemodem.jdbcservice2.domain.mpp.ClusterRouter.class))
                .thenReturn(clusterRouter);
        when(ctx.getBean("metricsAspect", MetricsAspect.class)).thenReturn(new MetricsAspect());
        new ApplicationContextUtils().setApplicationContext(ctx);

        QueryContextDTO q = new QueryContextDTO();
        q.setQueryId("q-test");
        q.setWithMvcc(true);
        q.setCollectStatistics(false);
        QueryContextConfiguration.setQuery(q);
    }

    @AfterEach
    void tearDown() {
        QueryContextConfiguration.setQuery(null);
    }

    private IndexDTO index(String key, String value) {
        IndexDTO dto = new IndexDTO();
        dto.setKey(key);
        dto.setValue(value);
        return dto;
    }

    private SaveableMutableTable createTable(HashMapDataProvider provider) {
        Map<String, SqlTypeName> schema = new LinkedHashMap<>();
        schema.put("ID", SqlTypeName.INTEGER);
        schema.put("NAME", SqlTypeName.VARCHAR);
        schema.put("CREATED_AT", SqlTypeName.DATE);
        schema.put("MVCC_SOURCE", SqlTypeName.VARCHAR);
        schema.put("MVCC_VALID_FROM", SqlTypeName.BIGINT);
        schema.put("MVCC_VALID_TO", SqlTypeName.BIGINT);

        SaveableMutableTable table = new SaveableMutableTable();
        table.setTablename("T_EDGE");
        table.setOwner1("ADMIN");
        table.setColumnSchema(schema);
        table.attach(provider);
        return table;
    }

    @Test
    void reconstructIndexesChoosesBPlusTreeForHashMapAndClusteredForColumnar() {
        HashMapDataProvider hm = new HashMapDataProvider();
        long now = System.currentTimeMillis();
        hm.addAll(List.of(
                new HashMap<>(Map.of("ID", 1, "NAME", "Ana", "MVCC_ROW_ID", "r1",
                        "MVCC_VALID_FROM", now - 1000, "MVCC_VALID_TO", Long.MAX_VALUE))
        ));
        SaveableMutableTable tHash = createTable(hm);
        tHash.getIndexesList().add(index("IDX_ID", "ID"));
        tHash.reconstructIndexes();

        assertTrue(tHash.hasValidIndex("ID"));
        assertFalse(tHash.hasValidIndex("UNKNOWN"));
        assertInstanceOf(BPlusTree.class, tHash.getBox().get("ID"));
        assertEquals("TABLE", tHash.getTableType());
        assertEquals(6, tHash.getTypes().size());

        ColumnarDataProvider colProvider = new ColumnarDataProvider();
        colProvider.addAll(List.of(
                new HashMap<>(Map.of("ID", 1, "NAME", "Ana", "MVCC_ROW_ID", "r1",
                        "MVCC_VALID_FROM", now - 1000, "MVCC_VALID_TO", Long.MAX_VALUE))
        ));
        SaveableMutableTable tCol = createTable(colProvider);
        tCol.getIndexesList().add(index("IDX_ID", "ID"));
        tCol.reconstructIndexes();

        assertInstanceOf(ClusteredColumnIndexLazy.class, tCol.getBox().get("ID"));
    }

    private SaveableMutableTable createTable(ColumnarDataProvider provider) {
        Map<String, SqlTypeName> schema = new LinkedHashMap<>();
        schema.put("ID", SqlTypeName.INTEGER);
        schema.put("NAME", SqlTypeName.VARCHAR);
        schema.put("MVCC_VALID_FROM", SqlTypeName.BIGINT);
        schema.put("MVCC_VALID_TO", SqlTypeName.BIGINT);
        SaveableMutableTable table = new SaveableMutableTable();
        table.setTablename("T_COL");
        table.setOwner1("ADMIN");
        table.setColumnSchema(schema);
        table.attach(provider);
        return table;
    }

    @Test
    void validateMvccFiltersExpiredAndFutureRowsAndBypassedInNoMvccMode() {
        HashMapDataProvider hm = new HashMapDataProvider();
        long now = System.currentTimeMillis();
        hm.addAll(List.of(
                new HashMap<>(Map.of("ID", 1, "NAME", "Visible", "MVCC_ROW_ID", "r1",
                        "MVCC_VALID_FROM", now - 5000, "MVCC_VALID_TO", Long.MAX_VALUE)),
                new HashMap<>(Map.of("ID", 2, "NAME", "Expired", "MVCC_ROW_ID", "r2",
                        "MVCC_VALID_FROM", now - 5000, "MVCC_VALID_TO", now - 100)),
                new HashMap<>(Map.of("ID", 3, "NAME", "Future", "MVCC_ROW_ID", "r3",
                        "MVCC_VALID_FROM", now + 50000, "MVCC_VALID_TO", Long.MAX_VALUE))
        ));
        SaveableMutableTable table = createTable(hm);

        List<Map<String, Object>> mvccVisible = table.select(List.of("ID", "NAME"), 0, 10, now);
        assertEquals(1, mvccVisible.size());
        assertEquals(1, mvccVisible.get(0).get("ID"));

        // NO_MVCC mode returns all rows
        QueryContextConfiguration.getQuery().setWithMvcc(false);
        List<Map<String, Object>> noMvcc = table.select(List.of("ID", "NAME"), 0, 10, now);
        assertEquals(3, noMvcc.size());
    }

    @Test
    void indexedSelectHandlesEqGtLtAndCalendarDate() {
        HashMapDataProvider hm = new HashMapDataProvider();
        long now = System.currentTimeMillis();
        GregorianCalendar cal = new GregorianCalendar(TimeZone.getTimeZone("UTC"));
        cal.set(2026, 0, 15, 0, 0, 0);
        int epochDays = (int) cal.toZonedDateTime().toLocalDate().toEpochDay();

        hm.addAll(List.of(
                new HashMap<>(Map.of("ID", 10, "NAME", "A", "CREATED_AT", epochDays, "MVCC_ROW_ID", "r1",
                        "MVCC_VALID_FROM", now - 1000, "MVCC_VALID_TO", Long.MAX_VALUE)),
                new HashMap<>(Map.of("ID", 20, "NAME", "B", "CREATED_AT", epochDays + 1, "MVCC_ROW_ID", "r2",
                        "MVCC_VALID_FROM", now - 1000, "MVCC_VALID_TO", Long.MAX_VALUE))
        ));
        SaveableMutableTable table = createTable(hm);
        table.getIndexesList().add(index("IDX_ID", "ID"));
        table.getIndexesList().add(index("IDX_DATE", "CREATED_AT"));
        table.reconstructIndexes();

        List<Object[]> eqRes = table.select(List.of("NAME"), now,
                List.of(new Condition("ID", Condition.Operator.EQ, 10)));
        assertEquals(1, eqRes.size());
        assertEquals("A", eqRes.get(0)[0]);

        List<Object[]> missingRes = table.select(List.of("NAME"), now,
                List.of(new Condition("ID", Condition.Operator.EQ, 99999)));
        assertTrue(missingRes.isEmpty());

        // Tombstone null row from provider.getData(offset) is skipped safely
        hm.update(Map.of(), 0L); // no-op for HashMapDataProvider, test with spy
        var spyProvider = spy(hm);
        when(spyProvider.getData(0L)).thenReturn(null);
        table.attach(spyProvider);
        List<Object[]> tombstoneRes = table.select(List.of("NAME"), now,
                List.of(new Condition("ID", Condition.Operator.EQ, 10)));
        assertTrue(tombstoneRes.isEmpty());
        table.attach(hm);

        List<Object[]> gtRes = table.select(List.of("NAME"), now,
                List.of(new Condition("ID", Condition.Operator.GT, 10)));
        assertFalse(gtRes.isEmpty());

        List<Object[]> ltRes = table.select(List.of("NAME"), now,
                List.of(new Condition("ID", Condition.Operator.LT, 20)));
        assertFalse(ltRes.isEmpty());

        List<Object[]> dateRes = table.select(List.of("NAME"), now,
                List.of(new Condition("CREATED_AT", Condition.Operator.EQ, cal)));
        assertEquals(1, dateRes.size());
        assertEquals("A", dateRes.get(0)[0]);
    }

    @Test
    void updateDeleteAlterAndRollbackEdgeCases() {
        HashMapDataProvider hm = new HashMapDataProvider();
        SaveableMutableTable table = createTable(hm);
        table.getIndexesList().add(index("IDX_ROWID", "MVCC_ROW_ID"));
        table.getIndexesList().add(index("IDX_SRC", "MVCC_SOURCE"));
        table.reconstructIndexes();

        table.insert(List.of(
                new HashMap<>(Map.of("ID", 1, "NAME", "One")),
                new HashMap<>(Map.of("ID", 2, "NAME", "Two"))
        ));

        // Update non-existent row
        Multimap<Condition.Operator, Condition> noMatch = ArrayListMultimap.create();
        noMatch.put(Condition.Operator.EQ, new Condition("ID", Condition.Operator.EQ, 999));
        assertEquals(0, table.update(noMatch, List.of(Map.of("NAME", "Ghost"))));
        assertEquals(0, table.delete(noMatch));

        // Update all (empty conditions)
        assertEquals(0, table.update(ArrayListMultimap.create(), List.of(Map.of("NAME", "AllUpdated"))));

        // Alter add column on populated rows + duplicate rejection
        AlterExpression addExpr = new AlterExpression();
        ColDataType cdt = new ColDataType("VARCHAR");
        addExpr.addColDataType(new ColumnDataType("EXTRA", false, cdt, List.of()));
        table.alterAdd(addExpr);
        assertTrue(table.getTypes().containsKey("EXTRA"));
        assertThrows(IllegalArgumentException.class, () -> table.alterAdd(addExpr));

        // Alter remove column
        AlterExpression dropExpr = new AlterExpression();
        dropExpr.setColumnName("EXTRA");
        table.alterRemove(dropExpr);
        assertFalse(table.getTypes().containsKey("EXTRA"));

        // Rollback by queryId
        table.rollback(List.of("q-test"));

        // Delete all via null conditions
        assertEquals(0, table.delete(null));
        table.compact();
        table.unattach();
    }

    @Test
    void uniquePrimaryIndexEnforcesUniquenessOnInsertAndUpdateAndAllowsReinsertAfterDelete() {
        HashMapDataProvider hm = new HashMapDataProvider();
        SaveableMutableTable table = createTable(hm);
        table.getIndexesList().add(index("IDX_ROWID", "MVCC_ROW_ID"));
        table.getIndexesList().add(index("UPI", "ID"));
        table.reconstructIndexes();

        // Null UPI value rejected
        Map<String, Object> nullUpiRow = new HashMap<>();
        nullUpiRow.put("ID", null);
        nullUpiRow.put("NAME", "NoId");
        assertThrows(IllegalArgumentException.class, () -> table.insert(List.of(nullUpiRow)));

        table.insert(List.of(new HashMap<>(Map.of("ID", 1, "NAME", "Ana"))));

        // Duplicate UPI value in another query is rejected
        QueryContextConfiguration.getQuery().setQueryId("q-upi-2");
        assertThrows(IllegalArgumentException.class,
                () -> table.insert(List.of(new HashMap<>(Map.of("ID", 1, "NAME", "AnaDup")))));

        // Duplicate UPI value in the same batch is rejected
        QueryContextConfiguration.getQuery().setQueryId("q-upi-3");
        assertThrows(IllegalArgumentException.class, () -> table.insert(List.of(
                new HashMap<>(Map.of("ID", 2, "NAME", "Luis")),
                new HashMap<>(Map.of("ID", 2, "NAME", "LuisDup"))
        )));

        // Insert ID=2, then UPDATE ID=2 -> ID=1 collides and is rejected
        QueryContextConfiguration.getQuery().setQueryId("q-upi-4");
        table.insert(List.of(new HashMap<>(Map.of("ID", 2, "NAME", "Luis"))));
        Multimap<Condition.Operator, Condition> byId2 = ArrayListMultimap.create();
        byId2.put(Condition.Operator.AND, new Condition("ID", Condition.Operator.EQ, 2));
        assertThrows(IllegalArgumentException.class,
                () -> table.update(byId2, List.of(Map.of("ID", 1))));

        // Updating multiple rows to the same UPI value via updateAll is rejected
        assertThrows(IllegalArgumentException.class,
                () -> table.update(ArrayListMultimap.create(), List.of(Map.of("ID", 99))));

        // Updating non-UPI column succeeds
        assertEquals(1, table.update(byId2, List.of(Map.of("NAME", "LuisUpdated"))));

        // After deleting ID=1, reinserting ID=1 succeeds
        Multimap<Condition.Operator, Condition> byId1 = ArrayListMultimap.create();
        byId1.put(Condition.Operator.AND, new Condition("ID", Condition.Operator.EQ, 1));
        assertEquals(1, table.delete(byId1));

        QueryContextConfiguration.getQuery().setQueryId("q-upi-5");
        assertDoesNotThrow(() -> table.insert(List.of(new HashMap<>(Map.of("ID", 1, "NAME", "AnaReinserted")))));
    }
}
