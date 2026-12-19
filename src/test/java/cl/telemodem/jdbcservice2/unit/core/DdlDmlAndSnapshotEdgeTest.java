package cl.telemodem.jdbcservice2.unit.core;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.apache.calcite.sql.type.SqlTypeName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.ApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;

import cl.telemodem.jdbcservice2.domain.core.MetricsAspect;
import cl.telemodem.jdbcservice2.domain.model.ProviderStatementDTO;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.model.StatementDTO;
import cl.telemodem.jdbcservice2.domain.procedures.sp.LoadSnapshotProcedure;
import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.statements.CreateTableStatement;
import cl.telemodem.jdbcservice2.domain.statements.InsertIntoStatement;
import cl.telemodem.jdbcservice2.domain.types.SaveableMutableTable;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;
import cl.telemodem.jdbcservice2.infraestructure.output.providers.ColumnarDataProvider;
import cl.telemodem.jdbcservice2.infraestructure.output.providers.HashMapDataProvider;
import cl.telemodem.jdbcservice2.infraestructure.output.wal.WALBinOutputAdapter;
import cl.telemodem.jdbcservice2.infraestructure.serializers.KryoSerializer;
import net.sf.jsqlparser.expression.DateValue;
import net.sf.jsqlparser.expression.DoubleValue;
import net.sf.jsqlparser.expression.LongValue;
import net.sf.jsqlparser.expression.StringValue;
import net.sf.jsqlparser.expression.TimestampValue;

class DdlDmlAndSnapshotEdgeTest {

    @Test
    void insertIntoStatementHandlesCastsSignedValuesNullsAndInvalidForms() throws Exception {
        EngineService engine = mock(EngineService.class);
        when(engine.getOwner()).thenReturn(new AtomicReference<>("ADMIN"));
        when(engine.supportedDataTypes()).thenReturn(List.of(
                Map.of("expressionClass", LongValue.class),
                Map.of("expressionClass", StringValue.class)
        ));

        InsertIntoStatement stmt = new InsertIntoStatement();
        ReflectionTestUtils.setField(stmt, "engine", engine);

        // Missing column list -> IllegalArgumentException
        StatementDTO noCols = new StatementDTO();
        noCols.setQuery("INSERT INTO T VALUES (1)");
        assertThrows(IllegalArgumentException.class,
                () -> ReflectionTestUtils.invokeMethod(stmt, "parse", noCols));

        // Insert-select -> throws ClassCastException / UnsupportedOperationException
        StatementDTO insertSelect = new StatementDTO();
        insertSelect.setQuery("INSERT INTO T (ID) SELECT 1");
        assertThrows(Exception.class,
                () -> ReflectionTestUtils.invokeMethod(stmt, "parse", insertSelect));

        // Valid SignedExpression, NullValue and direct CAST via toJavaValue
        StatementDTO valid = new StatementDTO();
        valid.setQuery("INSERT INTO ADMIN.T (ID, NOTE) VALUES (-5, NULL)");
        ProviderStatementDTO parsed = ReflectionTestUtils.invokeMethod(stmt, "parse", valid);
        assertEquals("ADMIN", parsed.getSchema());
        assertEquals("T", parsed.getTable());
        assertEquals(-5.0, parsed.getValues().get("ID"));
        assertNull(parsed.getValues().get("NOTE"));

        var dateCast = net.sf.jsqlparser.parser.CCJSqlParserUtil.parseExpression("CAST('2026-01-15' AS DATE)");
        assertNotNull((Object) ReflectionTestUtils.invokeMethod(stmt, "toJavaValue", dateCast));
        var tsCast = net.sf.jsqlparser.parser.CCJSqlParserUtil.parseExpression("CAST('2026-01-15 10:20:30' AS TIMESTAMP)");
        assertNotNull((Object) ReflectionTestUtils.invokeMethod(stmt, "toJavaValue", tsCast));

        // Unsupported CAST
        var badCast = net.sf.jsqlparser.parser.CCJSqlParserUtil.parseExpression("CAST('1' AS XML)");
        assertThrows(RuntimeException.class,
                () -> ReflectionTestUtils.invokeMethod(stmt, "toJavaValue", badCast));

        // toExpression helper conversions
        assertInstanceOf(LongValue.class, ReflectionTestUtils.invokeMethod(stmt, "toExpression", "42"));
        assertInstanceOf(DoubleValue.class, ReflectionTestUtils.invokeMethod(stmt, "toExpression", "3.14"));
        assertInstanceOf(DateValue.class, ReflectionTestUtils.invokeMethod(stmt, "toExpression", "2026-01-15"));
        assertInstanceOf(TimestampValue.class, ReflectionTestUtils.invokeMethod(stmt, "toExpression", "2026-01-15 10:20:30"));
        assertInstanceOf(StringValue.class, ReflectionTestUtils.invokeMethod(stmt, "toExpression", "hello"));
    }

    @Test
    void createTableStatementHandlesProvidersAutoincrementPiAndDuplicateTable() throws Exception {
        ApplicationContext ctx = mock(ApplicationContext.class);
        EngineService engine = mock(EngineService.class);
        when(engine.getOwner()).thenReturn(new AtomicReference<>("ADMIN"));
        when(engine.supportedDataTypes()).thenReturn(new EngineService().supportedDataTypes());
        when(ctx.getBean("engineService", EngineService.class)).thenReturn(engine);
        when(ctx.getBean(EngineService.class)).thenReturn(engine);
        new ApplicationContextUtils().setApplicationContext(ctx);

        JdbcSchema schema = new JdbcSchema();
        schema.setName("ADMIN");
        ConcurrentHashMap<String, JdbcSchema> schemas = new ConcurrentHashMap<>(Map.of("ADMIN", schema));
        when(engine.getAllSchemas()).thenReturn(schemas);

        CreateTableStatement stmt = new CreateTableStatement();
        ReflectionTestUtils.setField(stmt, "engine", engine);

        StatementDTO qHash = new StatementDTO();
        qHash.setQuery("CREATE TABLE ADMIN.USERS (ID INTEGER AUTO_INCREMENT, NAME VARCHAR(50)) PI=ID type='HASHMAP'");
        qHash.setOffset(10L);
        ProviderStatementDTO pHash = ReflectionTestUtils.invokeMethod(stmt, "parse", qHash);
        ReflectionTestUtils.invokeMethod(stmt, "run", qHash, pHash, new QueryContextDTO());

        SaveableMutableTable created = (SaveableMutableTable) schema.getTableMap().get("USERS");
        assertNotNull(created);
        assertInstanceOf(HashMapDataProvider.class, created.getProvider());
        assertTrue(created.hasValidIndex("ID"));
        assertEquals(0, created.getAutonumbers().get("ID"));
        assertEquals(10L, schema.getLastReadOffset());

        // Duplicate table fails
        assertThrows(IllegalArgumentException.class,
                () -> ReflectionTestUtils.invokeMethod(stmt, "run", qHash, pHash, new QueryContextDTO()));

        // Columnar provider
        StatementDTO qCol = new StatementDTO();
        qCol.setQuery("CREATE TABLE ADMIN.METRICS (ID INTEGER, VAL VARCHAR(20)) type='COLUMNS'");
        qCol.setOffset(11L);
        ProviderStatementDTO pCol = ReflectionTestUtils.invokeMethod(stmt, "parse", qCol);
        ReflectionTestUtils.invokeMethod(stmt, "run", qCol, pCol, new QueryContextDTO());
        assertInstanceOf(ColumnarDataProvider.class,
                ((SaveableMutableTable) schema.getTableMap().get("METRICS")).getProvider());

        // UPI=ID without explicit type= defaults to BIN and registers UPI index
        StatementDTO qUpi = new StatementDTO();
        qUpi.setQuery("CREATE TABLE ADMIN.USERS_UPI (ID INTEGER, NAME VARCHAR(50)) UPI=ID");
        qUpi.setOffset(12L);
        ProviderStatementDTO pUpi = ReflectionTestUtils.invokeMethod(stmt, "parse", qUpi);
        ReflectionTestUtils.invokeMethod(stmt, "run", qUpi, pUpi, new QueryContextDTO());
        SaveableMutableTable upiTable = (SaveableMutableTable) schema.getTableMap().get("USERS_UPI");
        assertTrue(upiTable.hasValidIndex("ID"));
        assertTrue(upiTable.getIndexesList().stream().anyMatch(i -> "UPI".equals(i.getKey()) && "ID".equals(i.getValue())));

        // Rejects specifying both PI and UPI, or non-existent UPI column
        StatementDTO qBoth = new StatementDTO();
        qBoth.setQuery("CREATE TABLE ADMIN.BAD_BOTH (ID INTEGER) PI=ID UPI=ID");
        ProviderStatementDTO pBoth = ReflectionTestUtils.invokeMethod(stmt, "parse", qBoth);
        assertThrows(IllegalArgumentException.class,
                () -> ReflectionTestUtils.invokeMethod(stmt, "run", qBoth, pBoth, new QueryContextDTO()));

        StatementDTO qMissingCol = new StatementDTO();
        qMissingCol.setQuery("CREATE TABLE ADMIN.BAD_UPI (ID INTEGER) UPI=NO_COL");
        ProviderStatementDTO pMissing = ReflectionTestUtils.invokeMethod(stmt, "parse", qMissingCol);
        assertThrows(IllegalArgumentException.class,
                () -> ReflectionTestUtils.invokeMethod(stmt, "run", qMissingCol, pMissing, new QueryContextDTO()));
    }

    @Test
    void loadSnapshotProcedureDeserializesZipRestoresProvidersAndReplaysWal(@TempDir Path tempDir) throws Exception {
        ApplicationContext ctx = mock(ApplicationContext.class);
        EngineService engine = mock(EngineService.class);
        WALBinOutputAdapter wal = mock(WALBinOutputAdapter.class);
        ConcurrentHashMap<String, JdbcSchema> targetSchemas = new ConcurrentHashMap<>();

        when(engine.getAllSchemas()).thenReturn(targetSchemas);
        when(ctx.getBean("engineService", EngineService.class)).thenReturn(engine);
        when(ctx.getBean("wALBinOutputAdapter", WALBinOutputAdapter.class)).thenReturn(wal);
        when(ctx.getBean("metricsAspect", MetricsAspect.class)).thenReturn(new MetricsAspect());
        new ApplicationContextUtils().setApplicationContext(ctx);

        SaveableMutableTable table = new SaveableMutableTable();
        table.setTablename("T_SNAP");
        table.setOwner1("ADMIN");
        Map<String, SqlTypeName> cols = new LinkedHashMap<>();
        cols.put("ID", SqlTypeName.INTEGER);
        table.setColumnSchema(cols);

        JdbcSchema schema = new JdbcSchema();
        schema.setName("ADMIN");
        schema.setLastReadOffset(42L);
        schema.getTableMap().put("T_SNAP", table);

        KryoSerializer kryo = new KryoSerializer();
        byte[] serializedSchema = kryo.serialize(schema);

        Path snapZip = tempDir.resolve("backup.zip");
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(snapZip))) {
            zos.putNextEntry(new ZipEntry("ADMIN.snapshot"));
            zos.write(serializedSchema);
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("ignored.txt"));
            zos.write("ignore".getBytes());
            zos.closeEntry();
        }

        LoadSnapshotProcedure proc = new LoadSnapshotProcedure();
        assertTrue(proc.getTypes().containsKey("SNAPSHOT_FILE"));
        assertNotNull(proc.getComments());

        var result = proc.run(new QueryContextDTO(), Map.of("SNAPSHOT_FILE", snapZip.toString()), 0L);
        assertNotNull(result);

        verify(wal).setLastReadOffset(42L);
        verify(engine).connect(anyMap());
    }
}
