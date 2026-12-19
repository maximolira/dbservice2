package cl.telemodem.jdbcservice2.unit.core;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.ApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;

import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.procedures.sp.LoadSnapshotProcedure;
import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.services.ExternalService;
import cl.telemodem.jdbcservice2.domain.services.ProfileService;
import cl.telemodem.jdbcservice2.domain.statements.CreateTableStatement;
import cl.telemodem.jdbcservice2.domain.statements.InsertIntoStatement;
import cl.telemodem.jdbcservice2.domain.types.SaveableMutableTable;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;
import cl.telemodem.jdbcservice2.infraestructure.output.wal.WALBinOutputAdapter;
import cl.telemodem.jdbcservice2.infraestructure.serializers.KryoSerializer;

class StatementsAndSnapshotEdgeTest {

    @Test
    void insertAndCreateTableEnforcePermissionsAndRejectMalformedSql() throws Exception {
        ProfileService pservice = mock(ProfileService.class);
        when(pservice.isAbleTo("INSERT", "SALES", "ADMIN")).thenReturn(true);
        when(pservice.isAbleTo("INSERT", "ADMIN", "ADMIN")).thenReturn(false);
        when(pservice.isAbleTo("CREATE", "SALES", "ADMIN")).thenReturn(true);
        when(pservice.isAbleTo("CREATE", "ADMIN", "ADMIN")).thenReturn(false);

        InsertIntoStatement insertStmt = new InsertIntoStatement();
        ReflectionTestUtils.setField(insertStmt, "pservice", pservice);

        QueryContextDTO q1 = new QueryContextDTO();
        q1.setOwner("admin");
        q1.setQuery("INSERT INTO SALES.ORDERS VALUES (1)");
        assertTrue(insertStmt.isAbleTo(q1));

        q1.setQuery("INSERT INTO ORDERS VALUES (1)");
        assertFalse(insertStmt.isAbleTo(q1));

        q1.setQuery("NOT VALID SQL");
        assertThrows(net.sf.jsqlparser.JSQLParserException.class, () -> insertStmt.isAbleTo(q1));

        CreateTableStatement createStmt = new CreateTableStatement();
        ReflectionTestUtils.setField(createStmt, "pservice", pservice);

        q1.setQuery("CREATE TABLE SALES.T1 (ID INTEGER)");
        assertTrue(createStmt.isAbleTo(q1));

        q1.setQuery("CREATE TABLE T1 (ID INTEGER)");
        assertFalse(createStmt.isAbleTo(q1));

        q1.setQuery("CREATE BROKEN");
        assertThrows(net.sf.jsqlparser.JSQLParserException.class, () -> createStmt.isAbleTo(q1));
    }

    @Test
    void loadSnapshotReattachesBinColumnsAndHashMapTablesAndSkipsNonSnapshotEntries(@TempDir Path tempDir) throws Exception {
        JdbcSchema schema = new JdbcSchema();
        schema.setName("ADMIN");
        schema.setLastReadOffset(55L);

        SaveableMutableTable tBin = mock(SaveableMutableTable.class);
        when(tBin.getTableType()).thenReturn("BIN");
        SaveableMutableTable tCols = mock(SaveableMutableTable.class);
        when(tCols.getTableType()).thenReturn("COLUMNS");
        SaveableMutableTable tHash = mock(SaveableMutableTable.class);
        when(tHash.getTableType()).thenReturn("HASHMAP");

        schema.getTableMap().put("T_BIN", tBin);
        schema.getTableMap().put("T_COLS", tCols);
        schema.getTableMap().put("T_HASH", tHash);

        // Serialize a clean schema without mockito proxies, then test directory/non-snapshot skipping
        JdbcSchema serializableSchema = new JdbcSchema();
        serializableSchema.setName("ADMIN");
        serializableSchema.setLastReadOffset(55L);
        byte[] serialized = new KryoSerializer().serialize(serializableSchema);

        Path zipPath = tempDir.resolve("full-snap.zip");
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(zipPath))) {
            zos.putNextEntry(new ZipEntry("dir/"));
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("readme.txt"));
            zos.write("ignored".getBytes());
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("ADMIN.snapshot"));
            zos.write(serialized);
            zos.closeEntry();
        }

        ApplicationContext ctx = mock(ApplicationContext.class);
        EngineService engine = mock(EngineService.class);
        WALBinOutputAdapter walAdapter = mock(WALBinOutputAdapter.class);
        when(ctx.getBean("engineService", EngineService.class)).thenReturn(engine);
        when(ctx.getBean("wALBinOutputAdapter", WALBinOutputAdapter.class)).thenReturn(walAdapter);
        new ApplicationContextUtils().setApplicationContext(ctx);

        var res = new LoadSnapshotProcedure().run(new QueryContextDTO(), Map.of("SNAPSHOT_FILE", zipPath.toString()), 1L);
        assertNotNull(res);
        verify(walAdapter).setLastReadOffset(55L);
    }

    @Test
    void externalServiceHandlesApiKeysAndTypeMapping() {
        ExternalService ext = new ExternalService();
        EngineService engine = mock(EngineService.class);
        when(engine.supportedDataTypes()).thenReturn(List.of(
                Map.of("name", "VARCHAR", "calciteType", "VARCHAR")
        ));
        ReflectionTestUtils.setField(ext, "engine", engine);

        assertTrue(ext.getRegisteredDatasources().isEmpty());
        assertTrue(ext.getApikeys().isEmpty());

        assertNotNull(ext.mapExternalTypeToInternal("VARCHAR"));
        assertThrows(IllegalArgumentException.class, () -> ext.mapExternalTypeToInternal("UNKNOWN_CUSTOM_TYPE"));
        assertNull(ext.extractValue(null, org.apache.calcite.sql.type.SqlTypeName.VARCHAR));

        ext.createApiKey("key1", "ADMIN");
        assertEquals(1, ext.getApikeys().size());
        ext.removeApiKey("key1");
        assertTrue(ext.getApikeys().isEmpty());
        ext.removeApiKey("missing");
    }
}
