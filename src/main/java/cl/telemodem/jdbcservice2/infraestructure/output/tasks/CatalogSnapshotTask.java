package cl.telemodem.jdbcservice2.infraestructure.output.tasks;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import cl.telemodem.jdbcservice2.application.input.EnginePort;
import cl.telemodem.jdbcservice2.application.output.BackgroundOutputPort;
import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;
import cl.telemodem.jdbcservice2.domain.types.SaveableMutableTable;
import cl.telemodem.jdbcservice2.infraestructure.output.providers.BinDataProvider;
import cl.telemodem.jdbcservice2.infraestructure.serializers.KryoSerializer;
import lombok.extern.log4j.Log4j2;

@Log4j2
@Service("catalogSnapshotTask")
public class CatalogSnapshotTask implements BackgroundOutputPort {

    private final KryoSerializer kryoSerializer = new KryoSerializer();

    @Autowired
    private EnginePort engine;

    @Value("${catalog.persistence.filepath}")
    private String filepath;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final AtomicBoolean running = new AtomicBoolean(false);

    @Override
    public void start() {
        executor.submit(this::execute);
    }
    
    @Override
    public void stop() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
        createSnapshot();
    }

    @Scheduled(fixedRateString = "${catalog.snapshot.fixedRate}")
    public void runEveryMinute() {
        execute();
    }

    private void execute() {
        createSnapshot();
    }

	private void createSnapshot() {
		if (!running.compareAndSet(false, true)) {
            log.warn("Snapshot anterior aún en ejecución; se omite este ciclo.");
            return;
        }
        try {
            final var schemasNow = engine.getAllSchemas(); // Map<String, JdbcSchema>
            if (schemasNow == null || schemasNow.isEmpty()) {
                return;
            }
            log.info("ejecutando el snapshot del catalogo.");
            for (JdbcSchema schema : schemasNow.values()) {
                for (var table : schema.getTableMap().values()) {
                    if (table instanceof SaveableMutableTable smt
                            && smt.getProvider() instanceof BinDataProvider binProvider) {
                        smt.setBinSnapshotLength(binProvider.getFileLength());
                    }
                }
            }
            final Path zipPath = Paths.get(filepath, "catalog-snapshots.zip");
            Files.createDirectories(zipPath.getParent());
            Map<String, byte[]> prevBytes = new HashMap<>();
            Map<String, Long> prevOffsets = new HashMap<>();
            if (Files.exists(zipPath)) {
                try (ZipInputStream zis = new ZipInputStream(Files.newInputStream(zipPath))) {
                    ZipEntry e;
                    while ((e = zis.getNextEntry()) != null) {
                        if (e.isDirectory()) {
                            zis.closeEntry();
                            continue;
                        }
                        String name = e.getName();
                        byte[] data = readAll(zis);
                        prevBytes.put(name, data);
                        JdbcSchema prevSchema = safeDeserialize(data);
                        if (prevSchema != null) {
                            prevOffsets.put(name, prevSchema.getLastReadOffset());
                        }
                        zis.closeEntry();
                    }
                } catch (Exception ex) {
                    log.error("Error leyendo ZIP previo {}; se regenerará completo.", zipPath, ex);
                    prevBytes.clear();
                    prevOffsets.clear();
                }
            }
            int kept = 0, updated = 0, created = 0;
            try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
                 ZipOutputStream zos = new ZipOutputStream(baos)) {

                for (var entry : schemasNow.entrySet()) {
                    String schemaName = entry.getKey();
                    JdbcSchema schema = entry.getValue();
                    String fileName = schemaName + ".snapshot";

                    long nowOffset = schema.getLastReadOffset();
                    Long prevOffset = prevOffsets.get(fileName);

                    byte[] toWrite;
                    if (prevOffset != null && prevOffset >= nowOffset) {
                        // Reusar bytes previos (no hubo avance)
                        toWrite = prevBytes.get(fileName);
                        kept++;
                        log.debug("Schema {} sin cambios (offset prev={}, now={})", schemaName, prevOffset, nowOffset);
                    } else {
                        // Serializar nuevamente (nuevo o con avance de offset)
                        toWrite = kryoSerializer.serialize(schema);
                        if (prevOffset == null) created++; else updated++;
                        log.debug("Schema {} {} (prevOffset={}, now={})",
                                schemaName, (prevOffset == null ? "creado" : "actualizado"), prevOffset, nowOffset);
                    }

                    ZipEntry zipEntry = new ZipEntry(fileName);
                    zos.putNextEntry(zipEntry);
                    zos.write(toWrite);
                    zos.closeEntry();
                }
                zos.finish();
                Path tmpPath = zipPath.resolveSibling("catalog-snapshots.zip.tmp");
                Files.write(tmpPath, baos.toByteArray());
                try {
                    Files.move(tmpPath, zipPath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException ex) {
                    Files.move(tmpPath, zipPath, StandardCopyOption.REPLACE_EXISTING);
                }
            }

            log.debug("ZIP {} generado: total={}, creados={}, actualizados={}, conservados={}",
                    zipPath, schemasNow.size(), created, updated, kept);

        } catch (Exception e) {
            log.error("Error creando snapshots zip en memoria", e);
        } finally {
            running.set(false);
        }
	}

    private JdbcSchema safeDeserialize(byte[] data) {
        try {
            return kryoSerializer.deserialize(data, JdbcSchema.class);
        } catch (Exception e) {
            log.warn("No se pudo deserializar una entrada previa del ZIP.", e);
            return null;
        }
    }

    private byte[] readAll(InputStream in) throws Exception {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        byte[] tmp = new byte[8192];
        int n;
        while ((n = in.read(tmp)) != -1) {
            buf.write(tmp, 0, n);
        }
        return buf.toByteArray();
    }
}
