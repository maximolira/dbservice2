package cl.telemodem.jdbcservice2.integration;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCDriver;
import org.apache.commons.lang.StringUtils;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.test.context.event.annotation.BeforeTestClass;
import org.springframework.test.context.event.annotation.BeforeTestExecution;

public class BaseSQLTest {
	private String jdbcUrl = "jdbc:service:localhost:8080";
	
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
	    } catch (Exception e) {
			throw new SQLException(e);
		}
	}
	
}
