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
import java.util.Properties;
import java.util.concurrent.TimeUnit;

import cl.telemodem.jdbcservice2.Jdbcservice2Application;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCDriver;
import org.apache.commons.lang.StringUtils;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;

import com.hazelcast.core.HazelcastInstance;
import com.hazelcast.map.IMap;

public class BaseMPPTest {
	private String jdbcUrl = "jdbc:service:localhost:8081";
	
	 private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
	    private static final SecureRandom RANDOM = new SecureRandom();

	    public static String randomAlphaString(int length) {
	        StringBuilder sb = new StringBuilder(length);
	        for (int i = 0; i < length; i++) {
	            int index = RANDOM.nextInt(ALPHABET.length());
	            sb.append(ALPHABET.charAt(index));
	        }
	        return sb.toString();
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
	    } catch (Exception e) {
			throw new SQLException(e);
		}
	}
	
	private static Process node2;
    private static Process node3;
    

    @BeforeAll
    static void startClusterNodes() throws Exception {
        String[] profiles = {"dev1", "dev2", "dev3"};
        String nodekey = "";
        for (String profile : profiles) {
            String resourcePath = "application-" + profile + ".properties";
            ClassPathResource resource = new ClassPathResource(resourcePath);
            Properties props = PropertiesLoaderUtils.loadProperties(resource);

            cleanDirectory(props.getProperty("wal.filepath"));
            cleanDirectory(props.getProperty("catalog.persistence.filepath"));
            cleanDirectory(props.getProperty("tables.bin.filepath"));
            nodekey = props.getProperty("cluster.clusterID");
        }

        // Ruta del jar ya compilado
        String jarPath = "target/jdbcservice2-0.0.1-SNAPSHOT.jar";

        ConfigurableApplicationContext node1 =
                new SpringApplicationBuilder(Jdbcservice2Application.class)
                    .properties(
                        "spring.config.location=classpath:/application-dev1.properties",
                        "spring.profiles.active=dev1"
                    )
                    .run();

        // Levantar nodo2
        node2 = new ProcessBuilder(
                "java",
                "-Dspring.profiles.active=dev2",
                "-jar", jarPath
        ).inheritIO().start();

        // Levantar nodo3
        node3 = new ProcessBuilder(
                "java",
                "-Dspring.profiles.active=dev3",
                "-jar", jarPath
        ).inheritIO().start();

        // 👇 darle tiempo para que arranquen antes de correr tests
        Thread.sleep(5000);
        
        HazelcastInstance hz1 = node1.getBean(HazelcastInstance.class);
        IMap<String, String> clusterMap = hz1.getMap("leader-map");
        final String nodekeyfinal = nodekey;
        Awaitility.await()
            .atMost(120, TimeUnit.SECONDS)
            .pollInterval(1, TimeUnit.SECONDS)
            .until(() -> clusterMap.get(nodekeyfinal+"_entry") != null);
    }

    
    
    @AfterAll
    static void stopClusterNodes() {
        if (node2 != null) {
            node2.destroy();
            try {
                if (!node2.waitFor(10, TimeUnit.SECONDS)) {
                    // Si no terminó en 10s, forzar la terminación
                    node2.destroyForcibly();
                    node2.waitFor();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        if (node3 != null) {
            node3.destroy();
            try {
                if (!node3.waitFor(10, TimeUnit.SECONDS)) {
                    node3.destroyForcibly();
                    node3.waitFor();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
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

}
