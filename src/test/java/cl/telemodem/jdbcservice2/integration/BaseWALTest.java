package cl.telemodem.jdbcservice2.integration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCDriver;
import org.apache.commons.lang.StringUtils;
import org.junit.jupiter.api.BeforeAll;

public class BaseWALTest {
	private String jdbcUrl = "jdbc:service:localhost:8080";
	@BeforeAll
	public static void globalSetup() {
		Path tempDir;
		try {
			tempDir = Files.createTempDirectory("wal_test_");
			System.setProperty("WAL_ACTIVE", "1");
		    System.setProperty("WAL_FILEPATH",tempDir.toString());
		    System.setProperty("CATALOG_FILEPATH",tempDir.toString());
		} catch (IOException e) {
			e.printStackTrace();
		}
	}
	
	protected ResultSet executeStatement(String[] sql,String username,String password) throws SQLException, ClassNotFoundException {
		DriverManager.registerDriver(new JDBCDriver(null));
	    try (Connection connection = DriverManager.getConnection(jdbcUrl, username, password);
	        Statement statement = connection.createStatement()) {
	        boolean isResultSet = statement.execute(StringUtils.join(sql, ";"));
	        if (isResultSet) {
	            return statement.getResultSet();
	        } else {
	            return null;
	        }
	    } catch (Exception e) {
			throw new SQLException(e);
		}
	}
	
}
