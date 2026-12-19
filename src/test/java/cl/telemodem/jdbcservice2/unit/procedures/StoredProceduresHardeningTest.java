package cl.telemodem.jdbcservice2.unit.procedures;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.sql.ResultSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import org.apache.calcite.sql.type.SqlTypeName;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationContext;

import com.sun.net.httpserver.HttpServer;

import cl.telemodem.jdbcservice2.domain.core.QueryResultIterator;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.procedures.sp.DagExecutorProcedure;
import cl.telemodem.jdbcservice2.domain.procedures.sp.DiskUsageProcedure;
import cl.telemodem.jdbcservice2.domain.procedures.sp.GetEnvProcedure;
import cl.telemodem.jdbcservice2.domain.procedures.sp.MemoryUsageProcedure;
import cl.telemodem.jdbcservice2.domain.procedures.sp.ScheduleProcedure;
import cl.telemodem.jdbcservice2.domain.procedures.sp.UnscheduleProcedure;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.services.ExternalService;
import cl.telemodem.jdbcservice2.domain.services.ProfileService;
import cl.telemodem.jdbcservice2.domain.services.SchedulerService;
import cl.telemodem.jdbcservice2.domain.types.ProcedureExecutor;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;
import cl.telemodem.jdbcservice2.infraestructure.output.procedures.CustomProcedure;
import cl.telemodem.jdbcservice2.infraestructure.output.tasks.WALConsumerTask;

class StoredProceduresHardeningTest {

    private ApplicationContext setupBaseContext(boolean authorized) {
        ApplicationContext ctx = mock(ApplicationContext.class);
        EngineService engine = mock(EngineService.class);
        ProfileService profile = mock(ProfileService.class);
        when(engine.getOwner()).thenReturn(new AtomicReference<>("ADMIN"));
        when(engine.getPending()).thenReturn(new ConcurrentHashMap<>());
        when(ctx.getBean("engineService", EngineService.class)).thenReturn(engine);
        when(ctx.getBean("profileService", ProfileService.class)).thenReturn(profile);
        when(profile.isAbleTo(anyString(), anyString(), anyString())).thenReturn(authorized);
        new ApplicationContextUtils().setApplicationContext(ctx);
        return ctx;
    }

    @Test
    void dagExecutorHandlesUnauthorizedMissingDatasourceAndSuccessHttp() throws Exception {
        ApplicationContext ctx = setupBaseContext(false);
        DagExecutorProcedure dag = new DagExecutorProcedure();
        assertNotNull(dag.getComments());
        assertEquals(3, dag.getTypes().size());

        Map<String, Object> params = Map.of("DATASOURCENAME", "DS1", "JARNAME", "job.jar", "DAGNAME", "dag1");
        assertThrows(IllegalArgumentException.class, () -> dag.run(new QueryContextDTO(), params, 1L));

        // Authorized, but datasource URL missing -> fails and throws
        setupBaseContext(true);
        ExternalService ext = mock(ExternalService.class);
        when(ApplicationContextUtils.getApplicationContext().getBean("externalService", ExternalService.class)).thenReturn(ext);
        when(ext.getRegisteredDatasources()).thenReturn(List.of());
        assertThrows(IllegalArgumentException.class, () -> dag.run(new QueryContextDTO(), params, 1L));

        // Local mock HTTP server for DAG success path
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/api/execute", exchange -> {
            byte[] resp = "{\"status\":\"ok\"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, resp.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(resp);
            }
        });
        server.start();
        try {
            int port = server.getAddress().getPort();
            when(ext.getRegisteredDatasources()).thenReturn(List.of(
                    Map.of("NAME", "DS1", "URL", "http://localhost:" + port, "USER", "u", "PWD", "secret")
            ));
            QueryResultIterator it = dag.run(new QueryContextDTO(), params, 1L);
            assertNotNull(it);
            assertTrue(it.hasNext());
            assertEquals("{\"status\":\"ok\"}", it.next().get("OUTPUT_BODY"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void procedureExecutorGeneratesResultSetForEmptyAndPopulatedData() throws Exception {
        setupBaseContext(true);
        ProcedureExecutor exec = new ProcedureExecutor() {
            @Override public String getComments() { return "c"; }
            @Override public java.util.LinkedHashMap<String, SqlTypeName> getTypes() { return new java.util.LinkedHashMap<>(); }
            @Override public QueryResultIterator run(QueryContextDTO contextq, Map<String, Object> params, Long snapshot) { return null; }

            public ResultSet callGenerate(List<Map<String, Object>> data) throws Exception {
                return generateResultSet(data);
            }
        };

        assertTrue(exec.hasPrivileges("EXECUTE", "BASE"));
        // Empty list
        ResultSet emptyRs = ((ResultSet) exec.getClass().getMethod("callGenerate", List.class).invoke(exec, List.of()));
        assertFalse(emptyRs.next());

        // Populated list
        ResultSet popRs = ((ResultSet) exec.getClass().getMethod("callGenerate", List.class).invoke(
                exec, List.of(Map.of("COL1", "val1"))));
        assertTrue(popRs.next());
        assertEquals("val1", popRs.getString("COL1"));
    }

    @Test
    void customProcedureHandlesUnauthorizedRollbackOnFailureAndSuccess() {
        ApplicationContext ctx = setupBaseContext(false);
        EngineService engine = ctx.getBean("engineService", EngineService.class);
        WALConsumerTask consumer = mock(WALConsumerTask.class);
        when(ctx.getBean("walConsumer", WALConsumerTask.class)).thenReturn(consumer);

        CustomProcedure proc = new CustomProcedure();
        proc.setOwner("ADMIN");
        proc.setName("P1");
        proc.setBody("SELECT @X");

        QueryContextDTO qctx = new QueryContextDTO();
        qctx.setQueryId("q-sp");

        assertThrows(IllegalArgumentException.class, () -> proc.run(qctx, Map.of("X", "abc"), 10L));

        // Authorized & throws during execution -> must rollback(snapshot)
        setupBaseContext(true);
        ctx = ApplicationContextUtils.getApplicationContext();
        engine = ctx.getBean("engineService", EngineService.class);
        when(ctx.getBean("walConsumer", WALConsumerTask.class)).thenReturn(consumer);
        when(engine.parseSQLStatements(anyString())).thenReturn(new String[]{"SELECT @X"});
        when(engine.supportedDataTypes()).thenReturn(List.of(Map.of("name", "VARCHAR")));
        when(engine.executeStatements(anyString(), anyString(), anyLong(), anyBoolean()))
                .thenThrow(new RuntimeException("boom"));

        assertThrows(RuntimeException.class, () -> proc.run(qctx, Map.of("X", "abc"), 10L));
        verify(engine).rollback(10L);

        // Authorized & succeeds without result set -> returns null
        QueryContextDTO okDto = new QueryContextDTO();
        okDto.setHasResultSet(false);
        reset(engine);
        when(engine.getOwner()).thenReturn(new AtomicReference<>("ADMIN"));
        when(engine.getPending()).thenReturn(new ConcurrentHashMap<>());
        when(engine.parseSQLStatements(anyString())).thenReturn(new String[]{"INSERT INTO T VALUES (@X)"});
        when(engine.supportedDataTypes()).thenReturn(List.of(Map.of("name", "VARCHAR")));
        when(engine.executeStatements(anyString(), anyString(), anyLong(), anyBoolean()))
                .thenReturn(List.of(okDto));

        assertNull(proc.run(qctx, Map.of("X", "abc"), 11L));
    }

    @Test
    void systemAndScheduleProceduresHandleValidAndInvalidInputs() {
        ApplicationContext ctx = setupBaseContext(true);
        EngineService engine = ctx.getBean("engineService", EngineService.class);
        when(engine.getUserDir()).thenReturn(".");
        SchedulerService scheduler = mock(SchedulerService.class);
        when(ctx.getBean(SchedulerService.class)).thenReturn(scheduler);
        when(ctx.getBean("schedulerService", SchedulerService.class)).thenReturn(scheduler);

        assertNotNull(new GetEnvProcedure().run(new QueryContextDTO(), Map.of("ENVNAME", "PATH"), 1L));
        assertThrows(RuntimeException.class, () -> new GetEnvProcedure().run(new QueryContextDTO(), Map.of(), 1L));
        assertNotNull(new DiskUsageProcedure().run(new QueryContextDTO(), Map.of(), 1L));
        assertNotNull(new MemoryUsageProcedure().run(new QueryContextDTO(), Map.of(), 1L));

        ScheduleProcedure schedProc = new ScheduleProcedure();
        assertNotNull(schedProc.getTypes());
        assertNotNull(new UnscheduleProcedure().getTypes());
    }
}
