package cl.telemodem.jdbcservice2.unit.cluster;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import org.apache.calcite.config.CalciteConnectionProperty;
import org.apache.calcite.jdbc.CalciteConnection;
import org.apache.calcite.sql.type.SqlTypeName;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.context.ApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;

import cl.telemodem.jdbcservice2.application.input.ClusterPort;
import cl.telemodem.jdbcservice2.application.output.ClusterOutputPort;
import cl.telemodem.jdbcservice2.domain.core.MetricsAspect;
import cl.telemodem.jdbcservice2.domain.core.QueryContextConfiguration;
import cl.telemodem.jdbcservice2.domain.model.IndexDTO;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.services.ProfileService;
import cl.telemodem.jdbcservice2.domain.services.QueryService;
import cl.telemodem.jdbcservice2.domain.types.SaveableMutableTable;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;
import cl.telemodem.jdbcservice2.infraestructure.output.providers.HashMapDataProvider;

class QueryServiceAndMutableTableEdgeTest {

    @AfterEach
    void tearDown() {
        QueryContextConfiguration.setQuery(null);
    }

    @Test
    void coerceToCalciteTypeHandlesAllSupportedTypesAndNulls() {
        QueryService qs = new QueryService();

        assertNull(ReflectionTestUtils.invokeMethod(qs, "coerceToCalciteType", null, SqlTypeName.INTEGER));
        assertNull(ReflectionTestUtils.invokeMethod(qs, "coerceToCalciteType", JSONObject.NULL, SqlTypeName.VARCHAR));
        assertEquals(Integer.valueOf(42), (Integer) ReflectionTestUtils.invokeMethod(qs, "coerceToCalciteType", "42", SqlTypeName.INTEGER));
        assertEquals(Integer.valueOf(42), (Integer) ReflectionTestUtils.invokeMethod(qs, "coerceToCalciteType", 42L, SqlTypeName.INTEGER));
        assertEquals(Long.valueOf(99L), (Long) ReflectionTestUtils.invokeMethod(qs, "coerceToCalciteType", "99", SqlTypeName.BIGINT));
        assertEquals(3.5d, ReflectionTestUtils.invokeMethod(qs, "coerceToCalciteType", "3.5", SqlTypeName.DOUBLE));
        assertEquals(2.5d, ReflectionTestUtils.invokeMethod(qs, "coerceToCalciteType", new BigDecimal("2.5"), SqlTypeName.DECIMAL));
        assertEquals(true, ReflectionTestUtils.invokeMethod(qs, "coerceToCalciteType", "true", SqlTypeName.BOOLEAN));
        assertEquals("123", ReflectionTestUtils.invokeMethod(qs, "coerceToCalciteType", 123, SqlTypeName.VARCHAR));
        assertEquals("raw", ReflectionTestUtils.invokeMethod(qs, "coerceToCalciteType", "raw", null));
    }

    @Test
    void fetchRemotePartitionRowsHandlesMissingUrlAndUnreachableNode() {
        EngineService engine = mock(EngineService.class);
        ClusterPort cluster = mock(ClusterPort.class);
        ClusterOutputPort localNode = mock(ClusterOutputPort.class);

        JdbcSchema schema = new JdbcSchema();
        schema.setPwd("secret");

        when(cluster.getMembers()).thenReturn("node-1,node-2");
        when(engine.getClusterID()).thenReturn("node-1");
        when(engine.getOwner()).thenReturn(new AtomicReference<>("ADMIN"));
        when(engine.getAllSchemas()).thenReturn(new ConcurrentHashMap<>(Map.of("ADMIN", schema)));

        QueryService qs = new QueryService();
        ReflectionTestUtils.setField(qs, "engine", engine);
        ReflectionTestUtils.setField(qs, "cluster", cluster);
        ReflectionTestUtils.setField(qs, "localNode", localNode);

        Map<String, SqlTypeName> colSchema = Map.of("ID", SqlTypeName.INTEGER);

        // Missing entryUrl wraps IllegalStateException
        when(localNode.getEntryUrl("node-2")).thenReturn(null);
        assertThrows(RuntimeException.class,
                () -> qs.fetchRemotePartitionRows("ADMIN", "T", List.of("ID"), colSchema, false));

        // Unreachable / invalid remote URL wraps failure immediately without waiting on OS socket timeout
        when(localNode.getEntryUrl("node-2")).thenReturn("not a valid ws url");
        assertThrows(RuntimeException.class,
                () -> qs.fetchRemotePartitionRows("ADMIN", "T", List.of("ID"), colSchema, true));
    }

    @Test
    void distributedScanDeduplicatesByRowIdHandlesIndexedRexFiltersAndDistributedJoin() throws Exception {
        ApplicationContext ctx = mock(ApplicationContext.class);
        EngineService engine = mock(EngineService.class);
        ProfileService profile = mock(ProfileService.class);
        QueryService queryService = mock(QueryService.class);
        MetricsAspect metrics = new MetricsAspect();

        when(engine.getChunkSize()).thenReturn(500);
        when(engine.getOwner()).thenReturn(new AtomicReference<>("ADMIN"));
        when(engine.supportedDataTypes()).thenReturn(new EngineService().supportedDataTypes());
        when(profile.isAbleTo(anyString(), anyString(), anyString())).thenReturn(true);
        when(ctx.getBean("engineService", EngineService.class)).thenReturn(engine);
        when(ctx.getBean(EngineService.class)).thenReturn(engine);
        when(ctx.getBean("profileService", ProfileService.class)).thenReturn(profile);
        when(ctx.getBean("metricsAspect", MetricsAspect.class)).thenReturn(metrics);
        when(ctx.getBean(QueryService.class)).thenReturn(queryService);
        new ApplicationContextUtils().setApplicationContext(ctx);

        long now = System.currentTimeMillis();
        QueryContextDTO q = new QueryContextDTO();
        q.setQueryId("q-dist-join");
        q.setOwner("ADMIN");
        q.setSnapshotId(now + 1000);
        q.setWithMvcc(true);
        q.setCollectStatistics(false);
        q.setDistributedScan(true);
        QueryContextConfiguration.setQuery(q);

        HashMapDataProvider usersProvider = new HashMapDataProvider();
        usersProvider.addAll(List.of(
                Map.of("ID", 1, "NAME", "Ana", "SCORE", 9.5, "MVCC_ROW_ID", "u1",
                        "MVCC_VALID_FROM", now - 1000, "MVCC_VALID_TO", Long.MAX_VALUE)
        ));

        Map<String, SqlTypeName> usersSchema = new LinkedHashMap<>();
        usersSchema.put("ID", SqlTypeName.INTEGER);
        usersSchema.put("NAME", SqlTypeName.VARCHAR);
        usersSchema.put("SCORE", SqlTypeName.DOUBLE);
        usersSchema.put("MVCC_ROW_ID", SqlTypeName.VARCHAR);
        usersSchema.put("MVCC_VALID_FROM", SqlTypeName.BIGINT);
        usersSchema.put("MVCC_VALID_TO", SqlTypeName.BIGINT);

        SaveableMutableTable usersTable = new SaveableMutableTable();
        usersTable.setTablename("USERS");
        usersTable.setOwner1("ADMIN");
        usersTable.setColumnSchema(usersSchema);
        usersTable.attach(usersProvider);
        IndexDTO idxUsersId = new IndexDTO();
        idxUsersId.setKey("IDX_USERS_ID");
        idxUsersId.setValue("ID");
        usersTable.getIndexesList().add(idxUsersId);
        usersTable.reconstructIndexes();
        usersTable.setProtoRowType(tf -> {
            var b = tf.builder();
            usersSchema.forEach((k, v) -> b.add(k, tf.createSqlType(v)));
            return b.build();
        });

        assertEquals("INTEGER", usersTable.getDataType("ID").get("calciteType"));
        assertThrows(IllegalArgumentException.class, () -> usersTable.getDataType("NO_SUCH_COL"));

        HashMapDataProvider ordersProvider = new HashMapDataProvider();
        ordersProvider.addAll(List.of(
                Map.of("OID", 100, "UID", 1, "MVCC_ROW_ID", "o1",
                        "MVCC_VALID_FROM", now - 1000, "MVCC_VALID_TO", Long.MAX_VALUE)
        ));
        Map<String, SqlTypeName> ordersSchema = new LinkedHashMap<>();
        ordersSchema.put("OID", SqlTypeName.INTEGER);
        ordersSchema.put("UID", SqlTypeName.INTEGER);
        ordersSchema.put("MVCC_ROW_ID", SqlTypeName.VARCHAR);
        ordersSchema.put("MVCC_VALID_FROM", SqlTypeName.BIGINT);
        ordersSchema.put("MVCC_VALID_TO", SqlTypeName.BIGINT);

        SaveableMutableTable ordersTable = new SaveableMutableTable();
        ordersTable.setTablename("ORDERS");
        ordersTable.setOwner1("ADMIN");
        ordersTable.setColumnSchema(ordersSchema);
        ordersTable.attach(ordersProvider);
        ordersTable.setProtoRowType(tf -> {
            var b = tf.builder();
            ordersSchema.forEach((k, v) -> b.add(k, tf.createSqlType(v)));
            return b.build();
        });

        // Remote partition returns duplicate u1 plus new u2
        when(queryService.fetchRemotePartitionRows(eq("ADMIN"), eq("USERS"), anyList(), anyMap(), anyBoolean()))
                .thenReturn(List.<Object[]>of(
                        new Object[]{1, "Ana", 9.5, "u1", now - 1000, Long.MAX_VALUE},
                        new Object[]{2, "Luis", 8.0, "u2", now - 1000, Long.MAX_VALUE}
                ));
        when(queryService.fetchRemotePartitionRows(eq("ADMIN"), eq("ORDERS"), anyList(), anyMap(), anyBoolean()))
                .thenReturn(List.<Object[]>of(
                        new Object[]{101, 2, "o2", now - 1000, Long.MAX_VALUE}
                ));

        JdbcSchema jdbcSchema = new JdbcSchema();
        jdbcSchema.setName("ADMIN");
        jdbcSchema.getTableMap().put("USERS", usersTable);
        jdbcSchema.getTableMap().put("ORDERS", ordersTable);

        Properties props = new Properties();
        props.setProperty(CalciteConnectionProperty.CASE_SENSITIVE.camelName(), "false");
        try (CalciteConnection calciteConn = DriverManager.getConnection("jdbc:calcite:", props).unwrap(CalciteConnection.class)) {
            calciteConn.getRootSchema().add("ADMIN", jdbcSchema);
            calciteConn.setSchema("ADMIN");

            try (Statement st = calciteConn.createStatement()) {
                // Indexed filter on ID + deduplication across local/remote
                try (ResultSet rs = st.executeQuery("SELECT ID, NAME FROM ADMIN.USERS WHERE ID = 1")) {
                    List<String> names = new ArrayList<>();
                    while (rs.next()) {
                        names.add(rs.getString("NAME"));
                    }
                    assertEquals(List.of("Ana"), names);
                }

                // Distributed JOIN across two partitioned tables
                try (ResultSet rsJoin = st.executeQuery(
                        "SELECT U.NAME, O.OID FROM ADMIN.USERS U JOIN ADMIN.ORDERS O ON U.ID = O.UID ORDER BY O.OID")) {
                    assertTrue(rsJoin.next());
                    assertEquals("Ana", rsJoin.getString("NAME"));
                    assertEquals(100, rsJoin.getInt("OID"));
                    assertTrue(rsJoin.next());
                    assertEquals("Luis", rsJoin.getString("NAME"));
                    assertEquals(101, rsJoin.getInt("OID"));
                    assertFalse(rsJoin.next());
                }
            }
        }
    }
}
