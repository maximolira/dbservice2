package cl.telemodem.jdbcservice2.unit.core;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.format.DateTimeParseException;
import java.util.List;

import org.apache.calcite.sql.type.SqlTypeName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.jayway.jsonpath.PathNotFoundException;

import cl.telemodem.jdbcservice2.domain.core.ConcurrentLRUCache;
import cl.telemodem.jdbcservice2.domain.events.EventSQLStatement;
import cl.telemodem.jdbcservice2.domain.index.clustered.ClusteredColumnIndexLazy;
import cl.telemodem.jdbcservice2.domain.procedures.functions.CurrentTimestampFunction;
import cl.telemodem.jdbcservice2.domain.procedures.functions.JSONPathFunction;
import cl.telemodem.jdbcservice2.domain.procedures.functions.ToCharDateFunction;
import cl.telemodem.jdbcservice2.domain.procedures.functions.ToCharTimestampFunction;
import cl.telemodem.jdbcservice2.domain.procedures.functions.ToDateFunction;
import cl.telemodem.jdbcservice2.domain.procedures.functions.ToTimestampFunction;
import cl.telemodem.jdbcservice2.domain.procedures.functions.XPathFunction;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.services.SchedulerService;
import cl.telemodem.jdbcservice2.infraestructure.input.listeners.TriggersEventListener;

class FunctionsIndexAndUtilsHardeningTest {

    @Test
    void scalarFunctionsHandleValidNullBlankAndInvalidInputs() {
        JSONPathFunction jsonFn = new JSONPathFunction();
        assertNull(jsonFn.run(null, "$.a"));
        assertNull(jsonFn.run("   ", "$.a"));
        assertNull(jsonFn.run("{\"a\":1}", null));
        assertNull(jsonFn.run("{\"a\":1}", " "));
        assertEquals(1, jsonFn.run("{\"a\":1}", "$.a"));
        assertThrows(PathNotFoundException.class, () -> jsonFn.run("{\"a\":1}", "$.missing"));

        XPathFunction xpathFn = new XPathFunction();
        assertNull(xpathFn.run(null, "/root/a"));
        assertNull(xpathFn.run("<root><a>ok</a></root>", null));
        assertEquals("ok", xpathFn.run("<root><a>ok</a></root>", "/root/a/text()"));
        assertNull(xpathFn.run("<root><a>ok</a></root>", "///[invalid"));

        ToDateFunction toDate = new ToDateFunction();
        Integer epochDay = (Integer) toDate.run("2026-01-15", "yyyy-MM-dd");
        assertNotNull(epochDay);
        assertThrows(DateTimeParseException.class, () -> toDate.run("not-a-date", "yyyy-MM-dd"));

        ToTimestampFunction toTs = new ToTimestampFunction();
        Long tsMillis = (Long) toTs.run("2026-01-15 10:30:00", "yyyy-MM-dd HH:mm:ss");
        assertNotNull(tsMillis);
        assertThrows(DateTimeParseException.class, () -> toTs.run("bad", "yyyy-MM-dd HH:mm:ss"));

        ToCharDateFunction toCharDate = new ToCharDateFunction();
        assertEquals("2026-01-15", toCharDate.run(java.sql.Date.valueOf("2026-01-15"), "yyyy-MM-dd"));

        ToCharTimestampFunction toCharTs = new ToCharTimestampFunction();
        assertNotNull(toCharTs.run(new java.sql.Timestamp(tsMillis), "yyyy-MM-dd HH:mm:ss"));

        CurrentTimestampFunction nowFn = new CurrentTimestampFunction();
        assertTrue((Long) nowFn.run() > 0);
    }

    @Test
    void clusteredColumnIndexLazyCoversEmptySortingAndRanges() {
        ClusteredColumnIndexLazy<Integer, Long> idx = new ClusteredColumnIndexLazy<>();
        idx.setName("IDX_TEST");
        idx.setDatatype(SqlTypeName.INTEGER);
        assertEquals("IDX_TEST", idx.getName());
        assertEquals(SqlTypeName.INTEGER, idx.getDatatype());

        assertNull(idx.getMinKey());
        assertNull(idx.getMaxKey());
        assertNull(idx.search(10));
        assertTrue(idx.searchRange(1, 10).isEmpty());

        idx.insert(30, List.of(3L));
        idx.insert(10, List.of(1L));
        idx.insert(20, List.of(2L, 22L));

        assertEquals(10, idx.getMinKey());
        assertEquals(30, idx.getMaxKey());
        assertEquals(List.of(2L, 22L), idx.search(20));
        assertNull(idx.search(99));

        List<List<Long>> range = idx.searchRange(10, 25);
        assertEquals(2, range.size());
        assertTrue(idx.searchRange(50, 60).isEmpty());
        assertTrue(idx.searchRange(25, 10).isEmpty());
    }

    @Test
    void lruCacheEvictsUpdatesAndComputesSafely() {
        ConcurrentLRUCache<String, Integer> cache = new ConcurrentLRUCache<>(2);
        assertEquals(0, cache.size());
        assertFalse(cache.containsKey("a"));
        assertNull(cache.get("a"));

        cache.put("a", 1);
        cache.put("b", 2);
        assertEquals(2, cache.size());
        assertTrue(cache.containsKey("a"));

        // Access "a" so "b" becomes LRU, then insert "c" -> "b" is evicted
        assertEquals(1, cache.get("a"));
        cache.put("c", 3);
        assertFalse(cache.containsKey("b"));
        assertTrue(cache.containsKey("a"));
        assertTrue(cache.containsKey("c"));

        // Update existing key "a" without evicting "c"
        cache.put("a", 10);
        assertEquals(10, cache.get("a"));
        assertTrue(cache.containsKey("c"));

        // computeIfAbsent hit & miss
        assertEquals(10, cache.computeIfAbsent("a", k -> 99));
        assertEquals(4, cache.computeIfAbsent("d", k -> 4));
        assertEquals(2, cache.size());

        cache.clear();
        assertEquals(0, cache.size());
    }

    @Test
    void schedulerAndTriggerListenerValidateInputsAndDelegate() {
        EngineService engine = mock(EngineService.class);
        when(engine.getDefaultUsername()).thenReturn("ADMIN");

        SchedulerService scheduler = new SchedulerService();
        ReflectionTestUtils.setField(scheduler, "engine", engine);

        assertThrows(RuntimeException.class, () -> scheduler.scheduledStatement(null, "SELECT 1", "0 * * * * *"));
        assertThrows(RuntimeException.class, () -> scheduler.scheduledStatement("  ", "SELECT 1", "0 * * * * *"));
        assertThrows(RuntimeException.class, () -> scheduler.unscheduledStatement(null));
        assertThrows(RuntimeException.class, () -> scheduler.unscheduledStatement(""));
        assertThrows(IllegalArgumentException.class, () -> scheduler.scheduledStatement("bad-cron", "SELECT 1", "invalid"));

        scheduler.scheduledStatement("job1", "SELECT 1", "0 0 * * * *");
        assertEquals(1, scheduler.getScheduled().size());
        // Overwriting existing job cancels old and registers new
        scheduler.scheduledStatement("job1", "SELECT 2", "0 0 * * * *");
        assertEquals(1, scheduler.getScheduled().size());

        scheduler.unscheduledStatement("job1");
        assertTrue(scheduler.getScheduled().isEmpty());
        // Unscheduling non-existent job is safe
        scheduler.unscheduledStatement("missing-job");

        TriggersEventListener listener = new TriggersEventListener();
        ReflectionTestUtils.setField(listener, "engine", engine);
        listener.onApplicationEvent(new EventSQLStatement(this, "INSERT INTO T VALUES (1)", "ADMIN"));
        verify(engine, times(1)).executeStatements("INSERT INTO T VALUES (1)", "ADMIN", true, false);
    }
}
