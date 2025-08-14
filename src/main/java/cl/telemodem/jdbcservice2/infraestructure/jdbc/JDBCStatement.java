package cl.telemodem.jdbcservice2.infraestructure.jdbc;

import java.io.InputStreamReader;
import java.io.BufferedReader;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.sql.SQLWarning;
import java.sql.Statement;
import java.util.stream.Collectors;
import org.json.JSONArray;
import org.json.JSONObject;
import lombok.extern.log4j.Log4j2;

@Log4j2
@SuppressWarnings("unused")
public class JDBCStatement implements Statement {

	private JDBCConnection connection; 
	private String sql;
	private Integer  resultSetType;
	private Integer  resultSetConcurrency;
	private Integer resultSetHoldability;
	private Integer maxFieldSize = 0;
	private Integer maxRows = 0;
	private Integer queryTimeout = 5;
	private Boolean active;
	private JDBCResultSet result = null;
	
	public JDBCStatement(JDBCConnection connection) {
		log.info("JDBCStatement");
		this.connection = connection;
		this.active = true;
	}

	public JDBCStatement(JDBCConnection connection, int resultSetType, int resultSetConcurrency) {
		this.connection = connection;
		this.resultSetType = resultSetType;
		this.resultSetConcurrency = resultSetConcurrency;
	}

	public JDBCStatement(JDBCConnection connection, int resultSetType, int resultSetConcurrency,
			int resultSetHoldability) {
		this.connection = connection;
		this.resultSetType = resultSetType;
		this.resultSetConcurrency = resultSetConcurrency;
	}

	@Override
	public <T> T unwrap(Class<T> iface) throws SQLException {
		throw new SQLFeatureNotSupportedException();
	}

	@Override
	public boolean isWrapperFor(Class<?> iface) throws SQLException {
		return iface.isInstance(this);
	}

	@Override
	public JDBCResultSet executeQuery(String sql) throws SQLException {
	    try {
	        this.sql = sql;
	        HttpURLConnection conn = JDBCConnection.makeConnection(this.connection.getHandler(),sql);
	        int responseCode = conn.getResponseCode();
	        if (responseCode == HttpURLConnection.HTTP_OK) {
	        	try {
	        		var result = JDBCParser.parseResultSet(conn.getInputStream(),this.connection.getHandler().getUsername());
	        		conn.disconnect();
	        		return result;
				} catch (Exception e) {
					e.printStackTrace();
					var intv = JDBCParser.readUpdateCount(conn.getInputStream());
		            conn.disconnect();	// TODO: handle exception
		            return null;
				}
	        } else {
	        	String errorMessage = JDBCParser.readErrorMessage(conn);
	        	conn.disconnect();
	        	throw new SQLException("Failed.HTTP response code: " + responseCode + ". Error: " + errorMessage);
	        }
	    } catch (Exception e) {
	        throw new SQLException("Error executing query: " + e.getMessage(), e);
	    }
	}

	
	@Override
	public int executeUpdate(String sql) throws SQLException {
	    try {
	        this.sql = sql;
	        HttpURLConnection conn = JDBCConnection.makeConnection(this.connection.getHandler(),sql);
	        int responseCode = conn.getResponseCode();
	        if (responseCode == HttpURLConnection.HTTP_OK) {
	            // Read the response and return the number of affected rows
	            var intv = JDBCParser.readUpdateCount(conn.getInputStream());
	            conn.disconnect();
	            return intv;
	        } else {
	        	conn.disconnect();
	            throw new SQLException("Failed to execute update. HTTP response code: " + responseCode);
	        }
	    } catch (Exception e) {
	        throw new SQLException("Error executing update: " + e.getMessage(), e);
	    } 
	}

	@Override
	public void close() throws SQLException {
		this.active = false;
	}

	@Override
	public int getMaxFieldSize() throws SQLException {
		return this.maxFieldSize.intValue();
	}

	@Override
	public void setMaxFieldSize(int max) throws SQLException {
		this.maxFieldSize = max;
	}

	@Override
	public int getMaxRows() throws SQLException {
		return this.maxRows.intValue();
	}

	@Override
	public void setMaxRows(int max) throws SQLException {
		this.maxRows = max;
	}

	@Override
	public void setEscapeProcessing(boolean enable) throws SQLException {
		throw new SQLFeatureNotSupportedException();
	}

	@Override
	public int getQueryTimeout() throws SQLException {
		return this.queryTimeout;
	}

	@Override
	public void setQueryTimeout(int seconds) throws SQLException {
		this.queryTimeout = seconds;
	}

	@Override
	public void cancel() throws SQLException {
		
	}

	@Override
	public SQLWarning getWarnings() throws SQLException {
		return null;
	}

	@Override
	public void clearWarnings() throws SQLException {		
	}

	@Override
	public void setCursorName(String name) throws SQLException {
		
	}

	@Override
	public boolean execute(String sql) throws SQLException {
		this.result = this.executeQuery(sql);
		return true;
	}

	@Override
	public JDBCResultSet getResultSet() throws SQLException {
		return result;
	}

	@Override
	public int getUpdateCount() throws SQLException {
		
		return 0;
	}

	@Override
	public boolean getMoreResults() throws SQLException {
		
		return false;
	}

	@Override
	public void setFetchDirection(int direction) throws SQLException {
		
		
	}

	@Override
	public int getFetchDirection() throws SQLException {
		
		return 0;
	}

	@Override
	public void setFetchSize(int rows) throws SQLException {
		
		
	}

	@Override
	public int getFetchSize() throws SQLException {
		
		return 0;
	}

	@Override
	public int getResultSetConcurrency() throws SQLException {
		
		return 0;
	}

	@Override
	public int getResultSetType() throws SQLException {
		
		return 0;
	}

	@Override
	public void addBatch(String sql) throws SQLException {
		
		
	}

	@Override
	public void clearBatch() throws SQLException {
		
		
	}

	@Override
	public int[] executeBatch() throws SQLException {
		
		return null;
	}

	@Override
	public JDBCConnection getConnection() throws SQLException {
		return this.connection;
	}

	@Override
	public boolean getMoreResults(int current) throws SQLException {
		
		return false;
	}

	@Override
	public JDBCResultSet getGeneratedKeys() throws SQLException {
		
		return null;
	}

	@Override
	public int executeUpdate(String sql, int autoGeneratedKeys) throws SQLException {
		return this.executeUpdate(sql);
	}

	@Override
	public int executeUpdate(String sql, int[] columnIndexes) throws SQLException {
		return this.executeUpdate(sql);
	}

	@Override
	public int executeUpdate(String sql, String[] columnNames) throws SQLException {
		return this.executeUpdate(sql);
	}

	@Override
	public boolean execute(String sql, int autoGeneratedKeys) throws SQLException {
		return this.execute(sql);
	}

	@Override
	public boolean execute(String sql, int[] columnIndexes) throws SQLException {
		return this.execute(sql);
	}

	@Override
	public boolean execute(String sql, String[] columnNames) throws SQLException {
		return this.execute(sql);
	}

	@Override
	public int getResultSetHoldability() throws SQLException {
		
		return 0;
	}

	@Override
	public boolean isClosed() throws SQLException {
		return !this.active;
	}

	@Override
	public void setPoolable(boolean poolable) throws SQLException {
		
		
	}

	@Override
	public boolean isPoolable() throws SQLException {
		
		return false;
	}

	@Override
	public void closeOnCompletion() throws SQLException {
		
		
	}

	@Override
	public boolean isCloseOnCompletion() throws SQLException {
		
		return false;
	}

}
