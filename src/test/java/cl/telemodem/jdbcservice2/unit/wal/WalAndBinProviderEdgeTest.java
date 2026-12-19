package cl.telemodem.jdbcservice2.unit.wal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.ApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;

import cl.telemodem.jdbcservice2.domain.model.ProviderInfoDTO;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;
import cl.telemodem.jdbcservice2.infraestructure.output.providers.BinDataProvider;
import cl.telemodem.jdbcservice2.infraestructure.output.wal.WALBinOutputAdapter;

class WalAndBinProviderEdgeTest {

    private QueryContextDTO makeDto(String id, long snapshotId) {
        QueryContextDTO dto = new QueryContextDTO();
        dto.setQueryId(id);
        dto.setQuery("SELECT 1");
        dto.setOwner("ADMIN");
        dto.setSnapshotId(snapshotId);
        dto.setUndone(false);
        dto.setHasError(false);
        dto.setHasResultSet(false);
        return dto;
    }

    @Test
    void walHandlesMissingFileBatchingRollbackAndRotation(@TempDir Path tempDir) throws Exception {
        WALBinOutputAdapter wal = new WALBinOutputAdapter();
        ReflectionTestUtils.setField(wal, "walfilepath", tempDir.toString() + File.separator);
        ReflectionTestUtils.setField(wal, "maxFileSize", 10_000L);

        // Missing file returns null
        assertNull(wal.getItems(10));
        assertNull(wal.rollback(1L));

        // Commit 3 entries and read in batches of 2
        wal.commit(makeDto("q1", 10L));
        wal.commit(makeDto("q2", 20L));
        wal.save(makeDto("q3", 10L));

        var batch1 = wal.getItems(2);
        assertNotNull(batch1);
        assertEquals(2, batch1.getValue().size());
        assertEquals("q1", batch1.getValue().get(0).getQueryId());
        assertEquals("q2", batch1.getValue().get(1).getQueryId());

        var batch2 = wal.getItems(2);
        assertNotNull(batch2);
        assertEquals(1, batch2.getValue().size());
        assertEquals("q3", batch2.getValue().get(0).getQueryId());

        assertNull(wal.getItems(2));

        // Rollback snapshot 10L marks q1 and q3 undone; second rollback finds nothing
        List<String> rolledBack = wal.rollback(10L);
        assertEquals(List.of("q1", "q3"), rolledBack);
        assertTrue(wal.rollback(10L).isEmpty());

        // Rotation when maxFileSize is tiny resets lastReadOffset so new entries are still readable
        ReflectionTestUtils.setField(wal, "maxFileSize", 1L);
        wal.commit(makeDto("q4", 30L));
        File[] rotatedFiles = tempDir.toFile().listFiles((d, name) -> name.startsWith("wal-") && name.endsWith(".log"));
        assertNotNull(rotatedFiles);
        assertTrue(rotatedFiles.length >= 1);

        var afterRotation = wal.getItems(10);
        assertNotNull(afterRotation);
        assertEquals("q4", afterRotation.getValue().get(0).getQueryId());
    }

    @Test
    void walHandlesTruncatedHeaderAndCorruptSizeGracefully(@TempDir Path tempDir) throws Exception {
        WALBinOutputAdapter wal = new WALBinOutputAdapter();
        ReflectionTestUtils.setField(wal, "walfilepath", tempDir.toString() + File.separator);
        ReflectionTestUtils.setField(wal, "maxFileSize", 10_000L);

        // Write 2 truncated bytes (< 4 byte header)
        try (FileOutputStream fos = new FileOutputStream(wal.walFile())) {
            fos.write(new byte[]{0x01, 0x02});
        }
        assertNull(wal.getItems(10));

        // Write corrupt negative size (-1) -> 0xFFFFFFFF
        try (FileOutputStream fos = new FileOutputStream(wal.walFile())) {
            fos.write(new byte[]{(byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF});
        }
        assertNull(wal.getItems(10));
    }

    @Test
    void binDataProviderHandlesCrudCompactRollbackAndBounds(@TempDir Path tempDir) {
        ApplicationContext ctx = mock(ApplicationContext.class);
        EngineService engine = mock(EngineService.class);
        when(ctx.getBean("engineService", EngineService.class)).thenReturn(engine);
        when(engine.getTablesFilepath()).thenReturn(tempDir.toString() + File.separator);
        new ApplicationContextUtils().setApplicationContext(ctx);

        BinDataProvider provider = new BinDataProvider("EDGE_TBL");
        assertEquals(-1L, provider.last());
        assertTrue(provider.getData(0, 0).isEmpty());
        assertTrue(provider.getData(0, 10).isEmpty());
        assertNull(provider.getData((Long) null));

        Map<String, Object> r0 = new HashMap<>(Map.of("ID", 1, "V", "one"));
        Map<String, Object> r1 = new HashMap<>(Map.of("ID", 2, "V", "two"));
        List<Long> offsets = provider.addAll(List.of(r0, r1));
        assertEquals(2, offsets.size());
        assertTrue(provider.last() > 0);

        assertEquals("one", provider.getData(offsets.get(0)).get("V"));

        // Soft delete first record via update, rollback second
        provider.update(r0, offsets.get(0));
        assertNull(provider.getData(offsets.get(0)));

        List<ProviderInfoDTO> remaining = provider.getData(0, 10);
        assertEquals(1, remaining.size());
        assertEquals("two", remaining.get(0).getValue().get("V"));

        provider.compact();
        assertEquals(1, provider.getData(0, 10).size());

        provider.rollback(0L);
        assertTrue(provider.getData(0, 10).isEmpty());

        provider.close();
        assertEquals(-1L, provider.last());
    }
}
