package cl.telemodem.jdbcservice2.infraestructure.jdbc;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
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
import java.util.concurrent.TimeUnit;

import lombok.extern.log4j.Log4j2;

@Log4j2
public class JDBCConnection implements Connection {

	private Boolean active;
	private JDBCAuth handler;
	
	private String lastQuery = "";
	private JDBCSocketClient socketClient;
	
	public JDBCConnection(JDBCAuth handler) throws SQLException {
	    this.handler = handler;
	    this.active = true;
	    String initialUrl = "";
	    try {
	    	initialUrl = handler.getNurl() + "?token=" + URLEncoder.encode(handler.createToken(), "UTF-8") + "&direct=" +handler.getDirect().toString();
		} catch (Exception e) {
				throw new SQLException(e);
		}
	    int maxRedirects = 3;
	    int redirects = 0;
	    String connectUrl = initialUrl;

	    while (true) {
	        this.socketClient = new JDBCSocketClient(connectUrl);
	        try {
	            this.socketClient.connect();
	            this.socketClient.awaitConnection(60, TimeUnit.SECONDS);
	            break;
	        } catch (JDBCRedirectException lre) {
	            // 🚫 si es conexión directa, no permitimos redirecciones
	            if (handler.getDirect()) {
	                try { this.socketClient.close(); } catch (Exception ignore) {}
	                throw new SQLException("Direct connection requested, but server redirected to leader: " + lre.getLeaderUrl());
	            }

	            String newUrl = lre.getLeaderUrl();
	            try { this.socketClient.close(); } catch (Exception ignore) {}
	            redirects++;
	            if (redirects > maxRedirects) {
	                throw new SQLException("Too many leader redirects (> " + maxRedirects + ")");
	            }
	            try {
	                connectUrl = newUrl + "?token=" + URLEncoder.encode(handler.createToken(), "UTF-8")
	                        + "&direct=" + handler.getDirect().toString();
	            } catch (UnsupportedEncodingException e) {
	                throw new SQLException(e);
	            }
	        } catch (java.util.concurrent.TimeoutException te) {
	            try { this.socketClient.close(); } catch (Exception ignore) {}
	            throw new SQLException("Timeout waiting for handshake from server", "08001", te);
	        } catch (Exception e) {
	            try { this.socketClient.close(); } catch (Exception ignore) {}
	            throw new SQLException("Error al conectar: " + e.getMessage(), "08001", e);
	        }
	    }

	}
	public JDBCConnection(JDBCAuth handler, JDBCSocketClient clientMock) throws SQLException {
	    this.handler = handler;
	    this.active = true;
	    this.socketClient = clientMock; // inyectado, no se conecta
	}
	public String sendQuery(String sql) throws SQLException {
	    try {
	    	this.lastQuery = sql;
	    	String response = this.socketClient.sendQuery(sql);
	    	return response;
	    } catch (SQLException e) {
	        throw e;
	    } catch (Exception e) {
	        throw new SQLException("Failed to execute query via WebSocket: " + e.getMessage(), "08000", e);
	    }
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
		//log.info("auto commit disable not supported. autocommit always enabled");
		
	}

	@Override
	public boolean getAutoCommit() throws SQLException {
		return true;
	}

	@Override
	public void commit() throws SQLException {
		//log.info("autocommit enable, disabled is not supported");
		
	}

	@Override
	public void rollback() throws SQLException {
		//log.error("error y base de datos trato rollback de esta query {}",this.lastQuery);
		throw new SQLFeatureNotSupportedException(this.lastQuery);
	}

	@Override
	public void close() throws SQLException {
	    this.active = false;
	    try {
	    	if (this.socketClient != null) {
		        this.socketClient.close();
		    }	
		} catch (Exception e) {
			throw new SQLException(e);
		}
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
		if (timeout < 0) {
			throw new SQLException("Timeout must be >= 0");
		}
		if (isClosed() || this.socketClient == null || !this.socketClient.isOpen()) {
			return false;
		}
		try {
			this.socketClient.sendQuery("SELECT 1");
			return true;
		} catch (Exception e) {
			return false;
		}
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
		close();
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
