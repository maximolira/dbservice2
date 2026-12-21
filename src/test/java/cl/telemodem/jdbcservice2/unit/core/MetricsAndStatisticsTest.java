package cl.telemodem.jdbcservice2.unit.core;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.apache.calcite.sql.type.SqlTypeName;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationContext;

import cl.telemodem.jdbcservice2.domain.catalog.StatisticsTable;
import cl.telemodem.jdbcservice2.domain.core.MetricsAspect;
import cl.telemodem.jdbcservice2.domain.core.QueryContextConfiguration;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;

class MetricsAndStatisticsTest {

    private ApplicationContext previousCtx;

    @AfterEach
    void cleanup() {
        QueryContextConfiguration.setQuery(null);
        if (previousCtx != null) {
            new ApplicationContextUtils().setApplicationContext(previousCtx);
            previousCtx = null;
        }
    }

    @Test
    void runWithMetricsRecordsIsoTimestampAndLongValuesOnlyWhenEnabled() {
        MetricsAspect aspect = new MetricsAspect();

        // When QueryContext is null, nothing is recorded
        String skipped = aspect.runWithMetrics(() -> "ok", "TestType", "testMethod");
        assertEquals("ok", skipped);
        assertTrue(aspect.getStatistics().isEmpty());

        // When collectStatistics is false, nothing is recorded
        QueryContextDTO disabledCtx = new QueryContextDTO();
        disabledCtx.setQueryId("q-disabled");
        disabledCtx.setCollectStatistics(false);
        QueryContextConfiguration.setQuery(disabledCtx);
        aspect.runWithMetrics(() -> { }, "TestType", "disabledMethod");
        assertTrue(aspect.getStatistics().isEmpty());

        // When collectStatistics is true, records ISO-8601 CREATED_AT, CREATED_AT_MS, and Long metrics
        QueryContextDTO enabledCtx = new QueryContextDTO();
        enabledCtx.setQueryId("q-enabled");
        enabledCtx.setCollectStatistics(true);
        QueryContextConfiguration.setQuery(enabledCtx);

        long beforeMs = System.currentTimeMillis();
        Integer res = aspect.runWithMetrics(() -> 42, "TestType", "enabledMethod");
        long afterMs = System.currentTimeMillis();

        assertEquals(42, res);
        assertEquals(1, aspect.getStatistics().size());
        Map<String, Object> entry = aspect.getStatistics().get(0);
        assertEquals("q-enabled", entry.get("QUERY_ID"));
        assertEquals("TestType", entry.get("TYPE"));
        assertEquals("enabledMethod", entry.get("METHOD"));

        assertInstanceOf(Long.class, entry.get("ELAPSED_NS"));
        assertInstanceOf(Long.class, entry.get("MEMORY_B"));
        assertTrue((Long) entry.get("ELAPSED_NS") >= 0L);

        assertInstanceOf(Long.class, entry.get("CREATED_AT_MS"));
        long createdAtMs = (Long) entry.get("CREATED_AT_MS");
        assertTrue(createdAtMs >= beforeMs && createdAtMs <= afterMs);

        String createdAtIso = assertInstanceOf(String.class, entry.get("CREATED_AT"));
        Instant parsed = Instant.parse(createdAtIso);
        assertEquals(createdAtMs, parsed.toEpochMilli());
    }

    @Test
    void clearStatisticsEvictsEntriesOlderThanOneHourAndKeepsRecentOnes() {
        MetricsAspect aspect = new MetricsAspect();
        long nowMs = System.currentTimeMillis();

        Map<String, Object> oldByMs = new HashMap<>();
        oldByMs.put("QUERY_ID", "old-ms");
        oldByMs.put("CREATED_AT_MS", nowMs - TimeUnit.HOURS.toMillis(2));
        oldByMs.put("CREATED_AT", Instant.ofEpochMilli(nowMs - TimeUnit.HOURS.toMillis(2)).toString());

        Map<String, Object> oldByIsoFallback = new HashMap<>();
        oldByIsoFallback.put("QUERY_ID", "old-iso");
        oldByIsoFallback.put("CREATED_AT", Instant.ofEpochMilli(nowMs - TimeUnit.HOURS.toMillis(2)).toString());

        Map<String, Object> recent = new HashMap<>();
        recent.put("QUERY_ID", "recent");
        recent.put("CREATED_AT_MS", nowMs - TimeUnit.MINUTES.toMillis(5));
        recent.put("CREATED_AT", Instant.ofEpochMilli(nowMs - TimeUnit.MINUTES.toMillis(5)).toString());

        aspect.getStatistics().addAll(List.of(oldByMs, oldByIsoFallback, recent));
        aspect.clearStatistics();

        assertEquals(1, aspect.getStatistics().size());
        assertEquals("recent", aspect.getStatistics().get(0).get("QUERY_ID"));
    }

    @Test
    void statisticsTableUsesBigintAndPreservesLargeLongValues() {
        previousCtx = ApplicationContextUtils.getApplicationContext();

        MetricsAspect aspect = new MetricsAspect();
        long largeElapsedNs = 3_000_000_000L; // > Integer.MAX_VALUE (~2.14s)
        long largeMemoryB = 5_000_000_000L;   // > Integer.MAX_VALUE (~2GB)

        Map<String, Object> row = new HashMap<>();
        row.put("QUERY_ID", "q-large");
        row.put("CREATED_AT", "2026-12-21T20:50:00Z");
        row.put("TYPE", "Engine");
        row.put("METHOD", "execute");
        row.put("ELAPSED_NS", largeElapsedNs);
        row.put("MEMORY_B", largeMemoryB);
        aspect.getStatistics().add(row);

        ApplicationContext ctx = mock(ApplicationContext.class);
        EngineService engine = mock(EngineService.class);
        when(engine.getClusterID()).thenReturn("node-1");
        when(ctx.getBean("metricsAspect", MetricsAspect.class)).thenReturn(aspect);
        when(ctx.getBean("engineService", EngineService.class)).thenReturn(engine);
        new ApplicationContextUtils().setApplicationContext(ctx);

        StatisticsTable table = new StatisticsTable();
        Map<String, SqlTypeName> types = table.getTypes();
        assertEquals(SqlTypeName.BIGINT, types.get("ELAPSED_NS"));
        assertEquals(SqlTypeName.BIGINT, types.get("MEMORY_B"));

        List<Object[]> rows = table.select(null, List.of());
        assertEquals(1, rows.size());

        List<String> cols = List.copyOf(types.keySet());
        Object[] selected = rows.get(0);
        assertEquals("2026-12-21T20:50:00Z", selected[cols.indexOf("CREATED_AT")]);
        assertEquals(largeElapsedNs, selected[cols.indexOf("ELAPSED_NS")]);
        assertEquals(largeMemoryB, selected[cols.indexOf("MEMORY_B")]);
        assertEquals("node-1", selected[cols.indexOf("MPP_PARTITION")]);
    }
}
