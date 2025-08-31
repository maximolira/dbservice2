package cl.telemodem.jdbcservice2.infraestructure.confs;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.context.ApplicationContext;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import cl.telemodem.jdbcservice2.domain.services.ExternalService;

public class DatasourceExternalConfig {
	
	private static final Map<String, HikariDataSource> dataSourceMap = new ConcurrentHashMap<>();

	public static Connection getConnection(String jdbcUrl, Properties props) throws SQLException {
		if(jdbcUrl.startsWith("hikari:")) {
			String rjdbc = jdbcUrl.replace("hikari:", "");
			return fromHikaru(rjdbc, props);
		} else {
			return fromDriverManager(jdbcUrl, props);
		}
	}
	
	
	public static Connection fromHikaru(String jdbcUrl, Properties props) throws SQLException {
        if (dataSourceMap.containsKey(jdbcUrl)) {
            return dataSourceMap.get(jdbcUrl).getConnection();
        }
        synchronized (dataSourceMap) {
            if (!dataSourceMap.containsKey(jdbcUrl)) { 
            	
            	ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
            	var service = appCtx.getBean("externalService", ExternalService.class);
        	    var map = service.connectionProperties();
            	HikariConfig config = new HikariConfig();
                config.setJdbcUrl(jdbcUrl);
                config.setUsername(props.getProperty("user"));
                config.setPassword(props.getProperty("password"));
                config.setMaximumPoolSize(map.get("maximumPoolsize"));
                config.setIdleTimeout(map.get("idleTimeout"));
                config.setMaxLifetime(map.get("maxLifetime"));
                config.setConnectionTimeout(map.get("connTimeout"));

                HikariDataSource dataSource = new HikariDataSource(config);
                dataSourceMap.put(jdbcUrl, dataSource);
            }
        }
        return dataSourceMap.get(jdbcUrl).getConnection();
    }

	public static Connection fromDriverManager(String jdbcUrl, Properties props) throws SQLException {
		return DriverManager.getConnection(jdbcUrl, props);
	}
	
    public static void closeAll() {
        dataSourceMap.values().forEach(HikariDataSource::close);
        dataSourceMap.clear();
    }
}
