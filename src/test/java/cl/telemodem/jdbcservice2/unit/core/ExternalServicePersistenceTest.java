package cl.telemodem.jdbcservice2.unit.core;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import cl.telemodem.jdbcservice2.domain.services.ExternalService;

class ExternalServicePersistenceTest {

	@TempDir
	Path tempDir;

	@Test
	void testRegisteredDatasourcesPersistAcrossRestartAndOverwriteByName() {
		ExternalService firstBoot = new ExternalService();
		firstBoot.setCatalogFilepath(tempDir.toString());
		firstBoot.loadPersistedDatasources();

		firstBoot.registerDatasource(Map.of(
				"NAME", "MI_ORACLE",
				"URL", "hikari:jdbc:oracle:thin:@//localhost:1521/ORCL",
				"USER", "ora_user",
				"PWD", "ora_pwd"
		));
		firstBoot.registerDatasource(Map.of(
				"NAME", "MI_PG",
				"URL", "hikari:jdbc:postgresql://localhost:5432/db",
				"USER", "pg_user",
				"PWD", "pg_pwd"
		));
		// Update existing datasource by NAME
		firstBoot.registerDatasource(Map.of(
				"NAME", "MI_ORACLE",
				"URL", "hikari:jdbc:oracle:thin:@//10.0.0.5:1521/ORCL",
				"USER", "ora_user2",
				"PWD", "ora_pwd2"
		));

		assertTrue(Files.exists(tempDir.resolve("external-services.dat")));
		assertFalse(Files.exists(tempDir.resolve("external-services.dat.tmp")));

		// Simulate restart with a fresh ExternalService instance
		ExternalService restarted = new ExternalService();
		restarted.setCatalogFilepath(tempDir.toString());
		restarted.loadPersistedDatasources();

		assertEquals(2, restarted.getRegisteredDatasources().size());
		Map<String, String> ora = restarted.getRegisteredDatasources().stream()
				.filter(m -> "MI_ORACLE".equals(m.get("NAME")))
				.findFirst()
				.orElseThrow();
		assertEquals("hikari:jdbc:oracle:thin:@//10.0.0.5:1521/ORCL", ora.get("URL"));
		assertEquals("ora_user2", ora.get("USER"));
	}

	@Test
	void testCorruptOrEmptyFileDoesNotCrashStartup() throws Exception {
		Path file = tempDir.resolve("external-services.dat");
		Files.write(file, new byte[] { 1, 2, 3, 4, 5 });

		ExternalService service = new ExternalService();
		service.setCatalogFilepath(tempDir.toString());
		assertDoesNotThrow(service::loadPersistedDatasources);
		assertTrue(service.getRegisteredDatasources().isEmpty());

		Files.write(file, new byte[0]);
		assertDoesNotThrow(service::loadPersistedDatasources);
		assertTrue(service.getRegisteredDatasources().isEmpty());
	}

	@Test
	void testNullOrBlankCatalogPathAndInvalidMetadata() {
		ExternalService service = new ExternalService();
		service.loadPersistedDatasources(); // null path -> no-op
		service.registerDatasource(Map.of("NAME", "MEM_ONLY", "URL", "jdbc:sqlite::memory:", "USER", "u", "PWD", "p"));
		assertEquals(1, service.getRegisteredDatasources().size());

		assertThrows(IllegalArgumentException.class, () -> service.registerDatasource(null));
		assertThrows(IllegalArgumentException.class, () -> service.registerDatasource(Map.of("URL", "jdbc:sqlite::memory:")));
	}
}
