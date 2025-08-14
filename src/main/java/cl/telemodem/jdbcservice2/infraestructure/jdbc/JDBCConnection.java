package cl.telemodem.jdbcservice2.infraestructure.jdbc;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.sql.Array;
import java.sql.Blob;
import java.sql.Clob;
import java.sql.Connection;
import java.sql.NClob;
import java.sql.SQLClientInfoException;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.sql.SQLWarning;
import java.sql.SQLXML;
import java.sql.Savepoint;
import java.sql.Struct;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.Executor;

public class JDBCConnection implements Connection {

	private Boolean active;
	private JDBCAuth handler;
	
	public JDBCConnection(JDBCAuth handler) throws SQLException {
		this.handler = handler;
		this.active = true;
		this.validateCredentials();
	}

	static public HttpURLConnection makeConnection(JDBCAuth handler,String sqlQuery) throws IOException {
		URL endpoint = URI.create(handler.getNurl()).toURL();
        HttpURLConnection conn = (HttpURLConnection) endpoint.openConnection();
        conn.setRequestMethod("POST");
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json");
        handler.secure(conn); // Agregar autenticación
        String jsonBody = "{\"sql\":\""+sqlQuery+"\"}";
        System.out.println(jsonBody);
        conn.getOutputStream().write(jsonBody.getBytes());
        return conn;
	}
	
	private void validateCredentials() throws SQLException {
        try {
            HttpURLConnection conn = makeConnection(handler,"SELECT * FROM BASE.TABLES");
            int responseCode = conn.getResponseCode();
            if (responseCode != HttpURLConnection.HTTP_OK) {
                String errorMessage = JDBCParser.readErrorMessage(conn);
                conn.disconnect();
                throw new SQLException("Authentication failed. HTTP response code: " + responseCode + ". Error: " + errorMessage);
            }

            conn.disconnect();
        } catch (Exception e) {
        	e.printStackTrace();
            throw new SQLException("Error validating credentials: " + e.getMessage(), e);
        }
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
	public JDBCStatement createStatement() throws SQLException {
		return new JDBCStatement(this);
	}

	@Override
	public JDBCPreparedStatement prepareStatement(String sql) throws SQLException {
		return new JDBCPreparedStatement(this, sql);
	}

	@Override
	public JDBCCallableStatement prepareCall(String sql) throws SQLException {
		return new JDBCCallableStatement(this,sql);
	}

	@Override
	public String nativeSQL(String sql) throws SQLException {
		throw new SQLFeatureNotSupportedException();
	}

	@Override
	public void setAutoCommit(boolean autoCommit) throws SQLException {
		throw new SQLFeatureNotSupportedException();
	}

	@Override
	public boolean getAutoCommit() throws SQLException {
		return true;
	}

	@Override
	public void commit() throws SQLException {
		throw new SQLFeatureNotSupportedException();
		
	}

	@Override
	public void rollback() throws SQLException {
		throw new SQLFeatureNotSupportedException();
	}

	@Override
	public void close() throws SQLException {
		this.active = false;
	}

	@Override
	public boolean isClosed() throws SQLException {
		return !this.active;
	}

	@Override
	public JDBCDatabaseMetadata getMetaData() throws SQLException {
		return new JDBCDatabaseMetadata(this);
	}

	@Override
	public void setReadOnly(boolean readOnly) throws SQLException {
	}

	@Override
	public boolean isReadOnly() throws SQLException {
		return false;
	}

	@Override
	public void setCatalog(String catalog) throws SQLException {
	}

	@Override
	public String getCatalog() throws SQLException {
		return null;
	}

	@Override
	public void setTransactionIsolation(int level) throws SQLException {
	}

	@Override
	public int getTransactionIsolation() throws SQLException {
		return Connection.TRANSACTION_NONE;
	}

	@Override
	public SQLWarning getWarnings() throws SQLException {
		return null;
	}

	@Override
	public void clearWarnings() throws SQLException {
	}

	@Override
	public JDBCStatement createStatement(int resultSetType, int resultSetConcurrency) throws SQLException {
		return new JDBCStatement(this,resultSetType,resultSetConcurrency);
	}

	@Override
	public JDBCPreparedStatement prepareStatement(String sql, int resultSetType, int resultSetConcurrency)
			throws SQLException {
		return new JDBCPreparedStatement(this,sql,resultSetType,resultSetConcurrency);
	}

	@Override
	public JDBCCallableStatement prepareCall(String sql, int resultSetType, int resultSetConcurrency) throws SQLException {
		return new JDBCCallableStatement(this,sql,resultSetType,resultSetConcurrency);
	}

	@Override
	public Map<String, Class<?>> getTypeMap() throws SQLException {
		return null;
	}

	@Override
	public void setTypeMap(Map<String, Class<?>> map) throws SQLException {
	}

	@Override
	public void setHoldability(int holdability) throws SQLException {
	}

	@Override
	public int getHoldability() throws SQLException {
		return 0;
	}

	@Override
	public Savepoint setSavepoint() throws SQLException {
		return null;
	}

	@Override
	public Savepoint setSavepoint(String name) throws SQLException {
		return null;
	}

	@Override
	public void rollback(Savepoint savepoint) throws SQLException {
	}

	@Override
	public void releaseSavepoint(Savepoint savepoint) throws SQLException {
	}

	@Override
	public JDBCStatement createStatement(int resultSetType, int resultSetConcurrency, int resultSetHoldability)
			throws SQLException {
		return new JDBCStatement(this,resultSetType,resultSetConcurrency,resultSetHoldability);
	}

	@Override
	public JDBCPreparedStatement prepareStatement(String sql, int resultSetType, int resultSetConcurrency,
			int resultSetHoldability) throws SQLException {
		return new JDBCPreparedStatement(this,sql,resultSetType,resultSetConcurrency,resultSetHoldability);
	}

	@Override
	public JDBCCallableStatement prepareCall(String sql, int resultSetType, int resultSetConcurrency,
			int resultSetHoldability) throws SQLException {
		return new JDBCCallableStatement(this,sql,resultSetType,resultSetConcurrency,resultSetHoldability);
	}

	@Override
	public JDBCPreparedStatement prepareStatement(String sql, int autoGeneratedKeys) throws SQLException {
		return new JDBCPreparedStatement(this,sql,autoGeneratedKeys);
	}

	@Override
	public JDBCPreparedStatement prepareStatement(String sql, int[] columnIndexes) throws SQLException {
		return new JDBCPreparedStatement(this,sql,columnIndexes);
	}

	@Override
	public JDBCPreparedStatement prepareStatement(String sql, String[] columnNames) throws SQLException {
		return new JDBCPreparedStatement(this,sql,columnNames);
	}

	@Override
	public Clob createClob() throws SQLException {
		return null;
	}

	@Override
	public Blob createBlob() throws SQLException {
		return null;
	}

	@Override
	public NClob createNClob() throws SQLException {
		return null;
	}

	@Override
	public SQLXML createSQLXML() throws SQLException {
		return null;
	}

	@Override
	public boolean isValid(int timeout) throws SQLException {
		return false;
	}

	@Override
	public void setClientInfo(String name, String value) throws SQLClientInfoException {
	}

	@Override
	public void setClientInfo(Properties properties) throws SQLClientInfoException {		
	}

	@Override
	public String getClientInfo(String name) throws SQLException {
		return null;
	}

	@Override
	public Properties getClientInfo() throws SQLException {
		return null;
	}

	@Override
	public Array createArrayOf(String typeName, Object[] elements) throws SQLException {
		return null;
	}

	@Override
	public Struct createStruct(String typeName, Object[] attributes) throws SQLException {
		return null;
	}

	@Override
	public void setSchema(String schema) throws SQLException {
		
	}

	@Override
	public String getSchema() throws SQLException {
		return "";
	}

	@Override
	public void abort(Executor executor) throws SQLException {
		
	}

	@Override
	public void setNetworkTimeout(Executor executor, int milliseconds) throws SQLException {
		
	}

	@Override
	public int getNetworkTimeout() throws SQLException {
		return 0;
	}

	public JDBCAuth getHandler() {
		return handler;
	}

	public void setHandler(JDBCAuth auth) {
		this.handler = auth;
	}	

}
