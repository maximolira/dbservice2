package cl.telemodem.jdbcservice2.unit.core;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.AbstractMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.ApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;

import cl.telemodem.jdbcservice2.application.input.EnginePort;
import cl.telemodem.jdbcservice2.domain.model.ProviderStatementDTO;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.model.StatementDTO;
import cl.telemodem.jdbcservice2.domain.procedures.sp.LoadSnapshotProcedure;
import cl.telemodem.jdbcservice2.domain.procedures.sp.SaveSnapshotProcedure;
import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.statements.DropTableStatement;
import cl.telemodem.jdbcservice2.domain.types.MutableTable;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;
import cl.telemodem.jdbcservice2.infraestructure.output.tasks.WALConsumerTask;
import cl.telemodem.jdbcservice2.infraestructure.output.wal.WALBinOutputAdapter;
import cl.telemodem.jdbcservice2.infraestructure.serializers.KryoSerializer;

class DropTableAndWalConsumerTest {

    @Test
    void dropTableCallsUnattachBeforeRemovingAndHandlesMissingSchema() {
        EngineService engine = mock(EngineService.class);
        Map<String, JdbcSchema> schemas = new ConcurrentHashMap<>();
        when(engine.getAllSchemas()).thenReturn(schemas);

        DropTableStatement dropStmt = new DropTableStatement();
        ReflectionTestUtils.setField(dropStmt, "engine", engine);

        StatementDTO query = new StatementDTO();
        query.setOffset(10L);
        ProviderStatementDTO stmtDto = new ProviderStatementDTO();
        stmtDto.setSchema("ADMIN");
        stmtDto.setTable("MY_TABLE");

        // Missing schema should not throw
        ReflectionTestUtils.invokeMethod(dropStmt, "run", query, stmtDto, new QueryContextDTO());

        // Existing MutableTable must have unattach() invoked
        JdbcSchema schema = new JdbcSchema();
        schema.setLastReadOffset(1L);
        MutableTable table = mock(MutableTable.class);
        schema.getTableMap().put("MY_TABLE", table);
        schemas.put("ADMIN", schema);

        ReflectionTestUtils.invokeMethod(dropStmt, "run", query, stmtDto, new QueryContextDTO());

        verify(table, times(1)).unattach();
        assertFalse(schema.getTableMap().containsKey("MY_TABLE"));
        assertEquals(10L, schema.getLastReadOffset());
    }

    @Test
    void walConsumerPairsOffsetsCorrectlyWhenUndoneItemsExist() {
        EnginePort engine = mock(EnginePort.class);
        WALConsumerTask task = new WALConsumerTask();
        ReflectionTestUtils.setField(task, "engine", engine);
        ReflectionTestUtils.setField(task, "walFlag", 1);

        QueryContextDTO q0 = new QueryContextDTO();
        q0.setQueryId("q0");
        q0.setUndone(true);

        QueryContextDTO q1 = new QueryContextDTO();
        q1.setQueryId("q1");
        q1.setUndone(false);

        when(engine.getItems()).thenReturn(new AbstractMap.SimpleEntry<>(
                List.of(100L, 200L),
                List.of(q0, q1)
        ));
        when(engine.getPending()).thenReturn(new ConcurrentHashMap<>());
        when(engine.getClusterID()).thenReturn("node-1");

        task.runOnly();

        verify(engine, never()).resolveStatements(eq(q0), anyLong());
        verify(engine, times(1)).resolveStatements(q1, 200L);
    }

    @Test
    void loadSnapshotConnectsSchemasToEngineAndValidatesParams(@TempDir Path tempDir) throws Exception {
        LoadSnapshotProcedure proc = new LoadSnapshotProcedure();

        assertThrows(IllegalArgumentException.class, () -> proc.run(new QueryContextDTO(), Map.of(), 1L));
        assertThrows(RuntimeException.class,
                () -> proc.run(new QueryContextDTO(), Map.of("SNAPSHOT_FILE", tempDir.resolve("missing.zip").toString()), 1L));

        // Create a valid snapshot zip
        JdbcSchema schema = new JdbcSchema();
        schema.setName("ADMIN");
        schema.setLastReadOffset(77L);
        byte[] serialized = new KryoSerializer().serialize(schema);

        Path zipPath = tempDir.resolve("snap.zip");
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(zipPath))) {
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

        var iter = proc.run(new QueryContextDTO(), Map.of("SNAPSHOT_FILE", zipPath.toString()), 1L);
        assertNotNull(iter);
        verify(engine, times(1)).connect(argThat(map -> map.containsKey("ADMIN")));
        verify(walAdapter, times(1)).setLastReadOffset(77L);

        // SaveSnapshotProcedure handles filename without parent directory (zipPath.getParent() == null)
        when(ctx.getBean(EnginePort.class)).thenReturn(engine);
        when(engine.getAllSchemas()).thenReturn(Map.of("ADMIN", schema));
        String relSnap = "test-rel-snap-" + System.nanoTime() + ".zip";
        try {
            var saveIter = new SaveSnapshotProcedure().run(new QueryContextDTO(), Map.of("SNAPSHOT_FILE", relSnap), 1L);
            assertNotNull(saveIter);
            assertTrue(Files.exists(Path.of(relSnap)));
        } finally {
            Files.deleteIfExists(Path.of(relSnap));
        }
    }

    @Test
    void engineSplitSqlRespectsQuotedSemicolons() {
        EngineService engine = new EngineService();
        @SuppressWarnings("unchecked")
        List<String> parts = ReflectionTestUtils.invokeMethod(
                engine,
                "splitSqlRespectingQuotes",
                "INSERT INTO T VALUES ('a;b', 'it''s;ok'); SELECT 1;"
        );
        assertNotNull(parts);
        assertEquals(2, parts.size());
        assertEquals("INSERT INTO T VALUES ('a;b', 'it''s;ok')", parts.get(0).trim());
        assertEquals("SELECT 1", parts.get(1).trim());
    }
}
