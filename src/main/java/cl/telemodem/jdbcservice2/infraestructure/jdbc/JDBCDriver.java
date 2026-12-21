package cl.telemodem.jdbcservice2.infraestructure.jdbc;

import java.sql.Driver;
import java.sql.DriverManager;
import java.sql.DriverPropertyInfo;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import java.util.logging.Logger;

public class JDBCDriver implements Driver {

	static {
		try {
			DriverManager.registerDriver(new JDBCDriver());
		} catch (SQLException e) {
			throw new ExceptionInInitializerError(e);
		}
	}

	@Override
	public JDBCConnection connect(String url, Properties info) throws SQLException {
		if (!acceptsURL(url)) {
            return null; // Returning null if the URL is not accepted
        }
		String baseUrl = url;
		Properties merged = new Properties();
		if (info != null) {
			merged.putAll(info);
		}
		int qIdx = url.indexOf('?');
		if (qIdx >= 0) {
			baseUrl = url.substring(0, qIdx);
			String query = url.substring(qIdx + 1);
			for (String pair : query.split("&")) {
				String[] kv = pair.split("=", 2);
				if (kv.length == 2) {
					String k = URLDecoder.decode(kv[0], StandardCharsets.UTF_8);
					String v = URLDecoder.decode(kv[1], StandardCharsets.UTF_8);
					merged.putIfAbsent(k, v);
				}
			}
		}
		String username = merged.getProperty("user", merged.getProperty("username"));
		String password = merged.getProperty("password");
		Boolean direct = Boolean.valueOf(merged.getProperty("direct", "false"));
		if (username == null || username.isBlank() || password == null) {
			throw new SQLException("Username and password are required for jdbc:service URL", "08001");
		}

		var handler = new JDBCAuth(baseUrl, username, password, direct);
		return new JDBCConnection(handler);
	}

	@Override
	public boolean acceptsURL(String url) throws SQLException {
		 return url != null && url.startsWith("jdbc:service:");
	}

	@Override
	public DriverPropertyInfo[] getPropertyInfo(String url, Properties info) throws SQLException {
		DriverPropertyInfo userProp = new DriverPropertyInfo("user", info != null ? info.getProperty("user", "") : "");
		userProp.required = true;
		userProp.description = "Database username / schema";
		DriverPropertyInfo pwdProp = new DriverPropertyInfo("password", info != null ? info.getProperty("password", "") : "");
		pwdProp.required = true;
		pwdProp.description = "User password";
		DriverPropertyInfo directProp = new DriverPropertyInfo("direct", info != null ? info.getProperty("direct", "false") : "false");
		directProp.required = false;
		directProp.choices = new String[] { "false", "true" };
		directProp.description = "Connect directly to node without leader redirect";
		return new DriverPropertyInfo[] { userProp, pwdProp, directProp };
	}

	@Override
	public int getMajorVersion() {
		return 1;
	}

	@Override
	public int getMinorVersion() {
		return 0;
	}

	@Override
	public boolean jdbcCompliant() {
		return false;
	}

	@Override
	public Logger getParentLogger() throws SQLFeatureNotSupportedException {
		throw new SQLFeatureNotSupportedException();
	}
	
	
	
}
