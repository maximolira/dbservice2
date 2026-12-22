package cl.telemodem.jdbcservice2.integration.tests;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import cl.telemodem.jdbcservice2.Jdbcservice2Application;
import cl.telemodem.jdbcservice2.application.input.EnginePort;
import cl.telemodem.jdbcservice2.application.output.ResponseOutputPort;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;

public class WALRestartRecoveryTest {

	@TempDir
	Path tempDir;

	@AfterEach
	void clearProps() {
		System.clearProperty("PORT");
		System.clearProperty("WAL_ACTIVE");
		System.clearProperty("WAL_FILEPATH");
		System.clearProperty("CATALOG_FILEPATH");
		System.clearProperty("TABLES_FILEPATH");
		System.clearProperty("CATALOG_SNAPSHOT_TIME");
	}

	private ConfigurableApplicationContext startNode() {
		String dir = tempDir.toAbsolutePath().toString() + File.separator;
		System.setProperty("PORT", "0");
		System.setProperty("WAL_ACTIVE", "1");
		System.setProperty("WAL_FILEPATH", dir);
		System.setProperty("CATALOG_FILEPATH", dir);
		System.setProperty("TABLES_FILEPATH", dir);
		System.setProperty("CATALOG_SNAPSHOT_TIME", "43200000");
		return new SpringApplicationBuilder(Jdbcservice2Application.class)
				.properties(
						"spring.profiles.active=test",
						"server.port=0"
				)
				.run();
	}

	private List<Map<String, Object>> selectRows(ConfigurableApplicationContext ctx, String sql) throws Exception {
		EnginePort engine = ctx.getBean(EnginePort.class);
		ResponseOutputPort serializer = ctx.getBean(ResponseOutputPort.class);
		List<QueryContextDTO> results = engine.executeStatements(sql, "admin");
		QueryContextDTO q = results.get(0);
		if (Boolean.TRUE.equals(q.getHasError())) {
			throw new RuntimeException(q.getException());
		}
		return serializer.getResultArray(q.getResultIterator(), q.getHasResultSet());
	}

	private void execWrite(ConfigurableApplicationContext ctx, String sql) {
		EnginePort engine = ctx.getBean(EnginePort.class);
		List<QueryContextDTO> results = engine.executeStatements(sql, "admin");
		for (QueryContextDTO q : results) {
			if (Boolean.TRUE.equals(q.getHasError())) {
				throw new RuntimeException(q.getException());
			}
		}
	}

	@Test
	@Tag("wal-tests")
	@DisplayName("Reinicio limpio multiple con tabla BIN no duplica registros")
	void cleanRestartDoesNotDuplicateBinRows() throws Exception {
		// Arranque 1: crear tabla BIN e insertar 1 registro
		try (ConfigurableApplicationContext ctx1 = startNode()) {
			execWrite(ctx1, "CREATE TABLE admin.items(ID INTEGER, NAME VARCHAR(100))");
			execWrite(ctx1, "INSERT INTO admin.items(ID, NAME) VALUES (1, 'uno')");
			List<Map<String, Object>> rows1 = selectRows(ctx1, "SELECT * FROM admin.items");
			Assertions.assertEquals(1, rows1.size());
		}

		Assertions.assertTrue(Files.exists(tempDir.resolve("catalog-snapshots.zip")));

		// Arranque 2: debe restaurar snapshot + offset del WAL sin duplicar
		try (ConfigurableApplicationContext ctx2 = startNode()) {
			List<Map<String, Object>> rows2 = selectRows(ctx2, "SELECT * FROM admin.items");
			Assertions.assertEquals(1, rows2.size(), "No debe duplicar el registro tras el primer reinicio");
		}

		// Arranque 3: segundo reinicio consecutivo tampoco debe duplicar
		try (ConfigurableApplicationContext ctx3 = startNode()) {
			List<Map<String, Object>> rows3 = selectRows(ctx3, "SELECT * FROM admin.items");
			Assertions.assertEquals(1, rows3.size(), "No debe duplicar el registro tras el segundo reinicio");
		}
	}

	@Test
	@Tag("wal-tests")
	@DisplayName("Crash recovery: trunca bin al snapshot y reproduce WAL pendiente sin duplicar")
	void crashRecoveryAfterSnapshotDoesNotDuplicatePendingWalRows() throws Exception {
		Path snapshotZip = tempDir.resolve("catalog-snapshots.zip");
		Path staleSnapshotBackup = tempDir.resolve("catalog-snapshots-stale.zip");

		// Arranque 1: crear tabla e insertar 1 registro, y hacer apagado limpio para generar snapshot
		try (ConfigurableApplicationContext ctx1 = startNode()) {
			execWrite(ctx1, "CREATE TABLE admin.crash_items(ID INTEGER, NAME VARCHAR(100))");
			execWrite(ctx1, "INSERT INTO admin.crash_items(ID, NAME) VALUES (1, 'uno')");
		}
		// Respaldar el snapshot en el estado de 1 registro
		Files.copy(snapshotZip, staleSnapshotBackup);

		// Arranque 2: insertar un segundo registro (se escribe en bin-CRASH_ITEMS.data y wal.log)
		try (ConfigurableApplicationContext ctx2 = startNode()) {
			execWrite(ctx2, "INSERT INTO admin.crash_items(ID, NAME) VALUES (2, 'dos')");
			List<Map<String, Object>> rows2 = selectRows(ctx2, "SELECT * FROM admin.crash_items");
			Assertions.assertEquals(2, rows2.size());
		}

		// Simular crash antes del segundo snapshot restaurando el snapshot viejo (1 registro)
		// mientras bin-CRASH_ITEMS.data y wal.log ya tienen el registro 2
		Files.copy(staleSnapshotBackup, snapshotZip, java.nio.file.StandardCopyOption.REPLACE_EXISTING);

		// Arranque 3: debe truncar bin-CRASH_ITEMS.data al tamaño del snapshot 1 y reproducir solo el INSERT 2
		try (ConfigurableApplicationContext ctx3 = startNode()) {
			// Esperar brevemente si el WALConsumerTask tarda unos ms en reproducir el offset pendiente
			Thread.sleep(500);
			List<Map<String, Object>> rows3 = selectRows(ctx3, "SELECT * FROM admin.crash_items");
			Assertions.assertEquals(2, rows3.size(), "Debe haber exactamente 2 registros sin duplicados tras crash recovery");
		}
	}

	@Test
	@Tag("wal-tests")
	@DisplayName("Reinicio limpio con tabla BIN y PI=ID no duplica registros")
	void cleanRestartWithPrimaryIndexDoesNotDuplicateBinRows() throws Exception {
		try (ConfigurableApplicationContext ctx1 = startNode()) {
			execWrite(ctx1, "CREATE TABLE admin.usuarios (ID INTEGER, NOMBRE VARCHAR(100), EDAD INTEGER) PI=ID");
			execWrite(ctx1, "INSERT INTO admin.usuarios(ID, NOMBRE, EDAD) VALUES (1, 'uno', 30)");
			List<Map<String, Object>> rows1 = selectRows(ctx1, "SELECT * FROM admin.usuarios");
			Assertions.assertEquals(1, rows1.size());
		}

		try (ConfigurableApplicationContext ctx2 = startNode()) {
			List<Map<String, Object>> rows2 = selectRows(ctx2, "SELECT * FROM admin.usuarios");
			Assertions.assertEquals(1, rows2.size(), "No debe duplicar con PI=ID tras primer reinicio");
		}
	}

	@Test
	@Tag("wal-tests")
	@DisplayName("Crash con snapshot inicial vacio: limpia bin-TABLA.data huerfano y reconstruye sin duplicar")
	void crashWithInitialEmptySnapshotDoesNotDuplicateNewTableRows() throws Exception {
		Path snapshotZip = tempDir.resolve("catalog-snapshots.zip");
		Path initialEmptySnapshot = tempDir.resolve("catalog-snapshots-empty.zip");

		// Arranque 1: inicia vacio (CatalogSnapshotTask.start() genera snapshot inicial con lastOffset=0)
		try (ConfigurableApplicationContext ctx1 = startNode()) {
			Thread.sleep(500);
			Files.copy(snapshotZip, initialEmptySnapshot, java.nio.file.StandardCopyOption.REPLACE_EXISTING);

			execWrite(ctx1, "CREATE TABLE admin.usuarios (ID INTEGER, NOMBRE VARCHAR(100), EDAD INTEGER) PI=ID");
			execWrite(ctx1, "INSERT INTO admin.usuarios (ID, NOMBRE, EDAD) VALUES (1, 'Ana', 30)");
			List<Map<String, Object>> rows1 = selectRows(ctx1, "SELECT * FROM admin.usuarios");
			Assertions.assertEquals(1, rows1.size());
		}

		// Simular kill abrupto (sin @PreDestroy): restaurar el snapshot inicial vacio mientras bin-USUARIOS.data y wal.log existen
		Files.copy(initialEmptySnapshot, snapshotZip, java.nio.file.StandardCopyOption.REPLACE_EXISTING);

		// Arranque 2: debe borrar bin-USUARIOS.data huerfano y reproducir wal.log desde 0 sin duplicar
		try (ConfigurableApplicationContext ctx2 = startNode()) {
			Thread.sleep(500);
			List<Map<String, Object>> rows2 = selectRows(ctx2, "SELECT * FROM admin.usuarios");
			Assertions.assertEquals(1, rows2.size(), "No debe duplicar registros cuando el snapshot inicial no contenia la tabla");
		}
	}

	@Test
	@Tag("wal-tests")
	@DisplayName("Crash antes del primer snapshot: limpia bin residual y reconstruye desde WAL")
	void crashBeforeFirstSnapshotRebuildsCleanlyFromWal() throws Exception {
		// Arranque 1: crear tabla e insertar 1 registro
		try (ConfigurableApplicationContext ctx1 = startNode()) {
			execWrite(ctx1, "CREATE TABLE admin.nosnap_items(ID INTEGER, NAME VARCHAR(100))");
			execWrite(ctx1, "INSERT INTO admin.nosnap_items(ID, NAME) VALUES (1, 'uno')");
		}

		// Simular que nunca hubo snapshot (borrar catalog-snapshots.zip), pero bin-*.data y wal.log existen
		Files.deleteIfExists(tempDir.resolve("catalog-snapshots.zip"));

		// Arranque 2: sin snapshot, debe limpiar bin-*.data y reproducir el WAL desde 0 sin duplicar
		try (ConfigurableApplicationContext ctx2 = startNode()) {
			Thread.sleep(500);
			List<Map<String, Object>> rows2 = selectRows(ctx2, "SELECT * FROM admin.nosnap_items");
			Assertions.assertEquals(1, rows2.size(), "Debe reconstruir exactamente 1 registro desde el WAL");
		}
	}
}
