package cl.telemodem.jdbcservice2.integration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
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
    private static Connection connection;

    private static Process node2;
    private static Process node3;
    private static ConfigurableApplicationContext node1;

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

        String jarPath = "target/jdbcservice2-0.0.1-SNAPSHOT.jar";

        node1 =
                new SpringApplicationBuilder(Jdbcservice2Application.class)
                    .properties(
                        "spring.config.location=classpath:/application-dev1.properties",
                        "spring.profiles.active=dev1"
                    )
                    .run();

        node2 = new ProcessBuilder(
                "java",
                "-Dspring.profiles.active=dev2",
                "-jar", jarPath
        ).inheritIO().start();

        node3 = new ProcessBuilder(
                "java",
                "-Dspring.profiles.active=dev3",
                "-jar", jarPath
        ).inheritIO().start();

        Thread.sleep(5000);

        HazelcastInstance hz1 = node1.getBean(HazelcastInstance.class);
        IMap<String, String> clusterMap = hz1.getMap("leader-map");
        final String nodekeyfinal = nodekey;
        Awaitility.await()
            .atMost(120, TimeUnit.SECONDS)
            .pollInterval(1, TimeUnit.SECONDS)
            .until(() -> clusterMap.get(nodekeyfinal+"_entry") != null);

        DriverManager.registerDriver(new JDBCDriver());
        connection = DriverManager.getConnection("jdbc:service:localhost:8081", "admin", "admin");
    }

    protected ResultSet executeStatement(String[] sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            boolean isResultSet = statement.execute(StringUtils.join(sql, ";"));
            return isResultSet ? statement.getResultSet() : null;
        }
    }

    @AfterAll
    static void stopClusterNodes() {
        // Cerrar conexión JDBC
        try {
            if (connection != null && !connection.isClosed()) {
                connection.close();
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }

        // Cerrar node1 (Spring Boot embebido)
        if (node1 != null && node1.isActive()) {
            node1.close();
        }

        // Cerrar node2
        stopProcess(node2);

        // Cerrar node3
        stopProcess(node3);
    }

    private static void stopProcess(Process process) {
        if (process == null) return;
        process.destroy();
        try {
            if (!process.waitFor(10, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                process.waitFor();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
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
