package cl.telemodem.jdbcservice2.integration.tests;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.ResultSet;
import java.util.Comparator;
import java.util.Properties;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.core.io.ClassPathResource;
import cl.telemodem.jdbcservice2.Jdbcservice2Application;
import cl.telemodem.jdbcservice2.integration.BaseMPPTest;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT)
@TestPropertySource(properties = "spring.profiles.active=dev1")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
public class SQLMppTest extends BaseMPPTest {

    private static ConfigurableApplicationContext node2;
    private static ConfigurableApplicationContext node3;

    @BeforeAll
    static void startClusterNodes() throws IOException {
    	 String[] profiles = {"dev1", "dev2", "dev3"};

    	    for (String profile : profiles) {
    	        // Cargar las properties del perfil correspondiente
    	        String resourcePath = "application-" + profile + ".properties";
    	        ClassPathResource resource = new ClassPathResource(resourcePath);
    	        Properties props = PropertiesLoaderUtils.loadProperties(resource);

    	        // Limpiar cada ruta configurada
    	        cleanDirectory(props.getProperty("wal.filepath"));
    	        cleanDirectory(props.getProperty("catalog.persistence.filepath"));
    	        cleanDirectory(props.getProperty("tables.bin.filepath"));
    	    }
    	
    	
    	    node2 = new SpringApplicationBuilder(Jdbcservice2Application.class)
    	            .properties(
    	                "spring.config.location=classpath:/application-dev2.properties",
    	                "spring.profiles.active=dev2",
    	                "server.port=8082"
    	            )
    	            .run();

    	    node3 = new SpringApplicationBuilder(Jdbcservice2Application.class)
    	            .properties(
    	                "spring.config.location=classpath:/application-dev3.properties",
    	                "spring.profiles.active=dev3",
    	                "server.port=8083"
    	            )
    	            .run();

        
    }

    @AfterAll
    static void stopClusterNodes() {
        if (node2 != null) node2.close();
        if (node3 != null) node3.close();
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
        Files.createDirectories(path); // recrear limpio
    }
    
    @Test
    @Tag("mpp-tests")
    @DisplayName("Validación de creacion de TABLA e INSERT. se comprueba con SELECT directo al nodo")
    void validateSQL001() throws Exception {
        String sql0 = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) PI=ID type='BIN'";
        this.executeStatement(new String[]{sql0}, "admin", "admin");

        this.executeStatement(new String[]{
                "INSERT INTO admin.testtable(ID,NAME,AGE) VALUES (1,'names1',30)"
        }, "admin", "admin");

        String sql = "select * from admin.testtable where ID = 1";
        ResultSet result = this.executeStatement(new String[]{sql}, "admin", "admin");
        Assertions.assertTrue(result.next(), "El ResultSet está vacío.");
        Assertions.assertEquals("names1", result.getString("NAME"));
        String destino = result.getString("MPP_PARTITION");

        Assertions.assertFalse(result.next());
        result.close();

        // ---- calcular los otros dos nodos ----
        String[] allNodes = {"dev1-", "dev2-", "dev3-"};
        String serverno1 = null;
        String serverno2 = null;
        for (String node : allNodes) {
            if (!node.startsWith(destino)) {
                if (serverno1 == null) {
                    serverno1 = node;
                } else {
                    serverno2 = node;
                }
            }
        }

        // Validar directamente contra el nodo de destino
        String sqldestino = "select * from admin.testtable where ID = 1 with(NODE " + destino + ")";
        ResultSet resultD = this.executeStatement(new String[]{sqldestino}, "admin", "admin");
        Assertions.assertTrue(resultD.next(), "El ResultSet del nodo destino está vacío.");
        Assertions.assertEquals("names1", resultD.getString("NAME"));
        resultD.close();

        // Opcional: validar que en los otros nodos no está
        for (String server : new String[]{serverno1, serverno2}) {
            String sqlOther = "select * from admin.testtable where ID = 1 with(NODE " + server + ")";
            ResultSet resultOther = this.executeStatement(new String[]{sqlOther}, "admin", "admin");
            Assertions.assertFalse(resultOther.next(), "El registro no debería estar en " + server);
            resultOther.close();
        }
    }

}
