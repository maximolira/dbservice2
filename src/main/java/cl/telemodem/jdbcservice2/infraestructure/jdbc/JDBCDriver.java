package cl.telemodem.jdbcservice2.infraestructure.jdbc;

import java.sql.Driver;
import java.sql.DriverPropertyInfo;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.util.Properties;
import java.util.logging.Logger;

public class JDBCDriver implements Driver {

	private String token;
	public JDBCDriver(String token) {
		this.token = token;
	}
	
	@Override
	public JDBCConnection connect(String url, Properties info) throws SQLException {
		if (!acceptsURL(url)) {
            return null; // Returning null if the URL is not accepted
        }
		String username = info.getProperty("user");
		String password = info.getProperty("password");
		Boolean direct = Boolean.valueOf(info.getProperty("direct"));
		var handler = new JDBCAuth(url,username,password,direct,this.token);
		return new JDBCConnection(handler);
	}

	@Override
	public boolean acceptsURL(String url) throws SQLException {
		 return url != null && url.startsWith("jdbc:service:");
	}

	@Override
	public DriverPropertyInfo[] getPropertyInfo(String url, Properties info) throws SQLException {
		var arr = new DriverPropertyInfo[2];
		arr[0]=new DriverPropertyInfo("username", "");
		arr[1]=new DriverPropertyInfo("password", "");
		return arr;
	}

	@Override
	public int getMajorVersion() {
		return 0;
	}

	@Override
	public int getMinorVersion() {
		return 1;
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
