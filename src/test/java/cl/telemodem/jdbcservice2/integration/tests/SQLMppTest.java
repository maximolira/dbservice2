package cl.telemodem.jdbcservice2.integration.tests;

import java.sql.ResultSet;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;

import cl.telemodem.jdbcservice2.Jdbcservice2Application;
import cl.telemodem.jdbcservice2.integration.BaseWALTest;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT)
@TestPropertySource(properties = "spring.profiles.active=test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
public class SQLMppTest extends BaseWALTest {

    private static ConfigurableApplicationContext node2;
    private static ConfigurableApplicationContext node3;

    @BeforeAll
    static void startClusterNodes() {
        // Nodo 2
        node2 = new SpringApplicationBuilder(Jdbcservice2Application.class)
                .profiles("dev2")
                .properties("server.port=8082")
                .run();

        // Nodo 3
        node3 = new SpringApplicationBuilder(Jdbcservice2Application.class)
                .profiles("dev3")
                .properties("server.port=8083")
                .run();
    }

    @AfterAll
    static void stopClusterNodes() {
        if (node2 != null) node2.close();
        if (node3 != null) node3.close();
    }

    @Test
    @Tag("mpp-tests")
    @DisplayName("Validación de creación y eliminación de usuario en cluster")
    void validateSQL001() throws Exception {
        String sql0 = "CREATE USER testuser IDENTIFIED BY 'testing'";
        this.executeStatement(new String[] {sql0},"admin","admin");

        String sql = "SELECT * FROM BASE.SCHEMAS WHERE TABLE_SCHEM = 'TESTUSER'";
        ResultSet result = this.executeStatement(new String[] {sql},"admin","admin");
        Assertions.assertTrue(result.next(), "El ResultSet está vacío.");
        Assertions.assertEquals("BASE", result.getString("TABLE_CAT"));
        Assertions.assertFalse(result.next());
        result.close();

        String sql1 = "DROP USER testuser";
        this.executeStatement(new String[] {sql1},"admin","admin");

        String sql2 = "SELECT * FROM BASE.SCHEMAS WHERE TABLE_SCHEM = 'TESTUSER'";
        ResultSet result2 = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertFalse(result2.next(), "El usuario no se eliminó?.");
    }
}
