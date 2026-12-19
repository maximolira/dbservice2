package cl.telemodem.jdbcservice2.integration.tests;

import static org.junit.jupiter.api.Assertions.*;

import java.sql.DriverManager;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.BeanPropertyRowMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.annotation.DirtiesContext.ClassMode;
import org.springframework.test.context.TestPropertySource;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import cl.telemodem.jdbcservice2.integration.BaseSQLTest;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT)
@DirtiesContext(classMode = ClassMode.AFTER_CLASS)
@TestPropertySource(properties = "spring.profiles.active=test")
public class SpringJdbcIntegrationTest extends BaseSQLTest {

    public static class UserRow {
        private Integer id;
        private String nombre;
        private Integer edad;

        public Integer getId() { return id; }
        public void setId(Integer id) { this.id = id; }
        public String getNombre() { return nombre; }
        public void setNombre(String nombre) { this.nombre = nombre; }
        public Integer getEdad() { return edad; }
        public void setEdad(Integer edad) { this.edad = edad; }
    }

    @Test
    void hikariAndJdbcTemplateAndNamedParameterAndDuplicateKeyWorkEndToEnd() throws Exception {
        // Verify ServiceLoader / static registration works via DriverManager
        assertNotNull(DriverManager.getDriver("jdbc:service:localhost:8080"));

        HikariConfig config = new HikariConfig();
        config.setJdbcUrl("jdbc:service:localhost:8080");
        config.setUsername("admin");
        config.setPassword("admin");
        config.setMaximumPoolSize(2);
        config.setMinimumIdle(1);

        String table = "admin.spring_jdbc_" + randomAlphaString(5);

        try (HikariDataSource ds = new HikariDataSource(config)) {
            JdbcTemplate jdbc = new JdbcTemplate(ds);
            NamedParameterJdbcTemplate named = new NamedParameterJdbcTemplate(ds);

            jdbc.execute("CREATE TABLE " + table + " (ID INTEGER, NOMBRE VARCHAR(100), EDAD INTEGER) UPI=ID type='BIN'");
            try {
                // Single update with null parameter
                int inserted = jdbc.update("INSERT INTO " + table + " (ID, NOMBRE, EDAD) VALUES (?, ?, ?)",
                        1, "Ana", null);
                assertEquals(1, inserted);

                // Batch update
                int[] batchCounts = jdbc.batchUpdate(
                        "INSERT INTO " + table + " (ID, NOMBRE, EDAD) VALUES (?, ?, ?)",
                        List.of(
                                new Object[]{2, "Luis", 28},
                                new Object[]{3, "Sofia", 35}
                        )
                );
                assertArrayEquals(new int[]{1, 1}, batchCounts);

                // queryForList (ColumnMapRowMapper)
                List<Map<String, Object>> rows = jdbc.queryForList("SELECT ID, NOMBRE, EDAD FROM " + table + " ORDER BY ID");
                assertEquals(3, rows.size());

                // NamedParameterJdbcTemplate + BeanPropertyRowMapper (uses ResultSetMetaData)
                UserRow luis = named.queryForObject(
                        "SELECT ID, NOMBRE, EDAD FROM " + table + " WHERE ID = :id",
                        new MapSqlParameterSource("id", 2),
                        new BeanPropertyRowMapper<>(UserRow.class)
                );
                assertNotNull(luis);
                assertEquals(2, luis.getId());
                assertEquals("Luis", luis.getNombre());
                assertEquals(28, luis.getEdad());

                // Duplicate UPI translates to Spring DuplicateKeyException via SQLState 23505
                assertThrows(DuplicateKeyException.class, () ->
                        jdbc.update("INSERT INTO " + table + " (ID, NOMBRE, EDAD) VALUES (?, ?, ?)",
                                1, "AnaDup", 40));
            } finally {
                jdbc.execute("DROP TABLE " + table);
            }
        }
    }
}
