package cl.telemodem.jdbcservice2.infraestructure.input.consumers;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import cl.telemodem.jdbcservice2.application.input.EnginePort;
import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;
import cl.telemodem.jdbcservice2.infraestructure.confs.KryoSerializer;
import jakarta.annotation.PostConstruct;
import lombok.extern.log4j.Log4j2;

@Log4j2
@Component
public class CatalogSnapshotTask {
	
	private KryoSerializer kryoSerializer = new KryoSerializer();
	
	@Autowired
    private EnginePort engine;
	
	@Value("${catalog.persistence.filepath}")
	private String filepath;
	
	private final ExecutorService executor = Executors.newSingleThreadExecutor();
	
	@PostConstruct
    public void start() {
    	executor.submit(this::execute);
    }
	
    @Scheduled(fixedRate = 60000)
    public void runEveryMinute() {
    	execute();
    }

	private void execute() {
		var schemas = engine.getAllSchemas();
        schemas.forEach((schemaName, schema) -> {
            try {
                Path snapshotPath = Paths.get(filepath, schemaName + ".snapshot");
                Files.createDirectories(snapshotPath.getParent());
                // Si no existe snapshot, crearlo directamente
                if (!Files.exists(snapshotPath)) {
                    saveSnapshot(schema, snapshotPath);
                    log.info("Snapshot creado para schema {}", schemaName);
                    return;
                }

                // Leer snapshot existente para comparar offsets
                JdbcSchema snapshotSchema = loadSnapshot(snapshotPath);
                if (snapshotSchema == null || snapshotSchema.getLastReadOffset() < schema.getLastReadOffset()) {
                    saveSnapshot(schema, snapshotPath);
                    log.info("Snapshot actualizado para schema {}", schemaName);
                } else {
                    log.info("Snapshot para {} ya está actualizado (offset={})", schemaName, schema.getLastReadOffset());
                }

            } catch (Exception e) {
                log.error("Error procesando snapshot para schema {}", schemaName, e);
            }
        });
	}
    private void saveSnapshot(JdbcSchema schema, Path snapshotPath) throws Exception {
        log.info("save snapshot {}",snapshotPath);
    	byte[] data = kryoSerializer.serialize(schema);
        // escribir directamente los bytes al disco
        Files.write(snapshotPath, data);
    }

    private JdbcSchema loadSnapshot(Path snapshotPath) {
    	log.info("load snapshot {}",snapshotPath);
        File file = snapshotPath.toFile();
        if (!file.exists()) return null;
        try {
            // leer todos los bytes del archivo
            byte[] data = Files.readAllBytes(snapshotPath);
            return kryoSerializer.deserialize(data, JdbcSchema.class);
        } catch (Exception e) {
        	e.printStackTrace();
            log.error("Error cargando snapshot desde {}", snapshotPath, e);
            return null;
        }
    }
}
