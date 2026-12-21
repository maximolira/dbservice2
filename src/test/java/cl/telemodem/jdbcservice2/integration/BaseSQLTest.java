package cl.telemodem.jdbcservice2.integration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Comparator;

import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCDriver;
import org.apache.commons.lang.StringUtils;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;

public class BaseSQLTest {
	private String jdbcUrl = "jdbc:service:localhost:8080";
	private static Path tempDir;

	@BeforeAll
	public static void globalSetup() {
	    System.setProperty("WAL_ACTIVE", "0");
		try {
			tempDir = Files.createTempDirectory("bin_table_test_");
			cleanDirectory(tempDir.toString());
			System.setProperty("WAL_FILEPATH", tempDir.toString() + File.separator);
			System.setProperty("CATALOG_FILEPATH", tempDir.toString() + File.separator);
			System.setProperty("TABLES_FILEPATH", tempDir.toString() + File.separator);
			System.setProperty("CATALOG_SNAPSHOT_TIME", "30000");
		} catch (IOException e) {
			e.printStackTrace();
		}
	}

	@AfterAll
	public static void globalTearDown() {
		if (tempDir != null) {
			try {
				cleanDirectory(tempDir.toString());
				Files.deleteIfExists(tempDir);
			} catch (IOException ignored) {
			}
		}
	}

	private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    private static final SecureRandom RANDOM = new SecureRandom();

    protected String randomAlphaString(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            int index = RANDOM.nextInt(ALPHABET.length());
            sb.append(ALPHABET.charAt(index));
        }
        return sb.toString();
    }

	
	private static void cleanDirectory(String dirPath) throws IOException {
        if (dirPath == null) return;
        Path path = Paths.get(dirPath);
        if (Files.exists(path)) {
            Files.walk(path)
                .sorted(Comparator.reverseOrder())
                .map(Path::toFile)
                .forEach(File::delete);
        }
        Files.createDirectories(path);
    }
	
	protected ResultSet executeStatement(String[] sql,String username,String password) throws SQLException, ClassNotFoundException {
		DriverManager.registerDriver(new JDBCDriver());
	    try (Connection connection = DriverManager.getConnection(jdbcUrl, username, password);
	        Statement statement = connection.createStatement()) {
	        boolean isResultSet = statement.execute(StringUtils.join(sql, ";"));
	        if (isResultSet) {
	            return statement.getResultSet();
	        } else {
	            return null;
	        }
	    } catch (Throwable e) {
			throw new SQLException(e);
		}
	}
}
