package cl.telemodem.jdbcservice2.unit.providers;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import cl.telemodem.jdbcservice2.domain.model.ProviderInfoDTO;
import cl.telemodem.jdbcservice2.infraestructure.output.providers.ColumnarDataProvider;
import cl.telemodem.jdbcservice2.infraestructure.output.providers.HashMapDataProvider;

class InMemoryProvidersTest {

    @Test
    void columnarUpdateSoftDeletesWithoutShiftingSubsequentOffsets() {
        ColumnarDataProvider provider = new ColumnarDataProvider();
        assertEquals(-1L, provider.last());

        Map<String, Object> r0 = new HashMap<>(Map.of("ID", 1, "NAME", "a"));
        Map<String, Object> r1 = new HashMap<>(Map.of("ID", 2, "NAME", "b"));
        Map<String, Object> r2 = new HashMap<>(Map.of("ID", 3, "NAME", "c"));
        List<Long> offsets = provider.addAll(List.of(r0, r1, r2));
        assertEquals(List.of(0L, 1L, 2L), offsets);
        assertEquals(2L, provider.last());

        // Soft-delete row 1
        provider.update(r1, 1L);

        // Row 2 must still be at key 2L, not shifted to 1L
        List<ProviderInfoDTO> active = provider.getData(0, 10);
        assertEquals(2, active.size());
        assertEquals(0L, active.get(0).getKey());
        assertEquals(2L, active.get(1).getKey());
        assertEquals("c", active.get(1).getValue().get("NAME"));

        // Compact physically removes deleted rows
        provider.compact();
        List<ProviderInfoDTO> afterCompact = provider.getData(0, 10);
        assertEquals(2, afterCompact.size());
        assertEquals(0L, afterCompact.get(0).getKey());
        assertEquals(1L, afterCompact.get(1).getKey());
        assertEquals("c", afterCompact.get(1).getValue().get("NAME"));
    }

    @Test
    void columnarBoundsAndInvalidInputsDoNotThrow() {
        ColumnarDataProvider provider = new ColumnarDataProvider();
        provider.compact(); // no-op when no __DELETED__
        assertTrue(provider.getData(-1, 10).isEmpty());
        assertTrue(provider.getData(0, 0).isEmpty());
        assertTrue(provider.getData(5, 10).isEmpty());
        assertTrue(provider.getData(-1L).isEmpty());
        assertTrue(provider.getData(99L).isEmpty());

        provider.update(null, -1L);
        provider.update(null, null);
        provider.rollback(-1L);
        provider.rollback(99L);

        provider.addAll(List.of(new HashMap<>(Map.of("ID", 1))));
        provider.rollback(0L);
        assertEquals(-1L, provider.last());
        provider.close();
    }

    @Test
    void hashMapUpdateAndBoundsHandleInvalidInputsSafely() {
        HashMapDataProvider provider = new HashMapDataProvider();
        assertEquals(-1L, provider.last());
        provider.compact();
        assertTrue(provider.getData(-1, 5).isEmpty());
        assertTrue(provider.getData(0, 0).isEmpty());
        assertTrue(provider.getData(-1L).isEmpty());
        assertTrue(provider.getData(null).isEmpty());
        provider.rollback(null);
        provider.rollback(10L);

        Map<String, Object> r0 = new HashMap<>();
        r0.put("ID", 1);
        r0.put("MVCC_ROW_ID", "uuid-1");
        Map<String, Object> r1 = new HashMap<>();
        r1.put("ID", 2);
        r1.put("MVCC_ROW_ID", "uuid-2");

        provider.addAll(List.of(r0, r1));
        assertEquals(1L, provider.last());

        // Invalid updates should be no-ops without throwing
        provider.update(null, 0L);
        provider.update(new HashMap<>(), 0L);
        provider.update(Map.of("MVCC_ROW_ID", "wrong"), 0L);
        provider.update(Map.of("MVCC_ROW_ID", "uuid-1"), 99L);
        assertEquals(2, provider.getData(0, 10).size());

        // Valid update soft-deletes row 0
        provider.update(Map.of("MVCC_ROW_ID", "uuid-1"), 0L);
        List<ProviderInfoDTO> active = provider.getData(0, 10);
        assertEquals(1, active.size());
        assertEquals(1L, active.get(0).getKey());

        provider.compact();
        assertEquals(1, provider.getData(0, 10).size());
        provider.rollback(0L);
        assertEquals(-1L, provider.last());
        provider.close();
    }
}
