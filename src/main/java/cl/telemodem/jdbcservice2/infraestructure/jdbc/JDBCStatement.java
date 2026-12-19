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
	private int updateCount = -1;
	private Integer queryTimeout = 5;
	private Boolean active;
	private JDBCResultSet result = null;
	private JSONArray resultUpd = new JSONArray();
	private JSONArray metadataResultUpd = new JSONArray();
	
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
		if (iface != null && iface.isInstance(this)) {
			return iface.cast(this);
		}
		throw new SQLFeatureNotSupportedException("Not a wrapper for " + iface);
	}

	@Override
	public boolean isWrapperFor(Class<?> iface) throws SQLException {
		return iface.isInstance(this);
	}

	@Override
	public JDBCResultSet executeQuery(String sql) throws SQLException {
	    try {
	        this.sql = sql;
	        this.updateCount = -1;
	        // Enviar la consulta usando WebSocket
	        String response = this.connection.sendQuery(sql);
	        return JDBCParser.parseResultSet(response, this.connection.getHandler().getUsername());
	    } catch (SQLException e) {
	        throw e;
	    } catch (Exception e) {
	        throw new SQLException("Error executing query via WebSocket: " + e.getMessage(), e);
	    }
	}
	
	
	
	@Override
	public int executeUpdate(String sql) throws SQLException {
	    try {
	        this.sql = sql;
	        String response = this.connection.sendQuery(sql);
	        JSONArray arr = new JSONArray(response);
	        var resultobj = arr.getJSONObject(0);
	        this.resultUpd = resultobj.getJSONArray("resultArray");
	        this.metadataResultUpd = resultobj.getJSONArray("metadataArray");
	        int count = JDBCParser.readUpdateCount(response);
	        this.updateCount = count;
	        return count;
	    } catch (SQLException e) {
	        throw e;
	    } catch (Exception e) {
	        throw new SQLException("Error executing update via WebSocket: " + e.getMessage(), e);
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
		return this.updateCount;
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
		return new JDBCResultSet(this.resultUpd, this.metadataResultUpd, connection.getHandler().getUsername());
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
