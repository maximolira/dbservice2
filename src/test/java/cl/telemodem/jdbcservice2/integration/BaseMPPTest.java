package cl.telemodem.jdbcservice2.integration;

import java.io.File;
import java.io.IOException;
import java.net.Socket;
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
import lombok.extern.log4j.Log4j2;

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

@Log4j2
public class BaseMPPTest {
    private static Connection connection;

    private static Process node1;
    private static Process node2;
    private static Process node3;

    @BeforeAll
    static void startClusterNodes() throws Exception {
        String jarPath = "target/jdbcservice2-0.0.1-SNAPSHOT.jar";
        if (!Files.exists(Paths.get(jarPath))) {
            throw new IllegalStateException("Missing packaged JAR for MPP test: " + jarPath + ". Run mvn package -DskipTests first.");
        }
        String[] profiles = {"dev1", "dev2", "dev3"};
        Process[] nodes = new Process[3];

        // Limpiar directorios WAL y catálogo
        for (String profile : profiles) {
            Properties props = PropertiesLoaderUtils.loadProperties(
                new ClassPathResource("application-" + profile + ".properties")
            );
            cleanDirectory(props.getProperty("wal.filepath"));
            cleanDirectory(props.getProperty("catalog.persistence.filepath"));
            cleanDirectory(props.getProperty("tables.bin.filepath"));
        }

        // Arrancar nodos externos usando el mismo JDK actual
        String javaBin = Paths.get(System.getProperty("java.home"), "bin", "java").toString();
        for (int i = 0; i < profiles.length; i++) {
            String profile = profiles[i];
            nodes[i] = new ProcessBuilder(
                    javaBin,
                    "-Dspring.profiles.active=" + profile,
                    "-jar", jarPath
            ).inheritIO().start();
        }

        node1 = nodes[0];
        node2 = nodes[1];
        node3 = nodes[2];

        log.info("Esperando que al menos un nodo abra el puerto JDBC (8081)...");
       
        waitForPort("localhost", 8081, node1);
        waitForPort("localhost", 8082, node2);
        waitForPort("localhost", 8083, node3);
        log.info("Puerto JDBC abierto, registrando driver y creando conexión...");
        // Registrar el driver y crear la conexión
        DriverManager.registerDriver(new JDBCDriver());
        connection = DriverManager.getConnection("jdbc:service:localhost:8081", "admin", "admin");
        log.info("Conexión JDBC establecida.");
    }


     static void waitForPort(String host, int port, Process process) throws InterruptedException {
        int retries = 15;
        log.info("esperando a {}:{}.",host,port);
        while (retries-- > 0) {
            if (process != null && !process.isAlive()) {
                throw new IllegalStateException("Cluster node exited prematurely with code " + process.exitValue() + " before opening port " + port);
            }
            try (Socket s = new Socket(host, port)) {
                return;
            } catch (IOException e) {
                Thread.sleep(5000);
            }
        }
        throw new IllegalStateException("Port not ready: " + port);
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

       
        stopProcess(node1);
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
