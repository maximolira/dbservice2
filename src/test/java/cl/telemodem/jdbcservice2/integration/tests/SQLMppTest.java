package cl.telemodem.jdbcservice2.integration.tests;

import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Properties;
import java.util.concurrent.TimeUnit;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import cl.telemodem.jdbcservice2.integration.BaseMPPTest;
import org.junit.jupiter.api.Assertions;


public class SQLMppTest extends BaseMPPTest {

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
	

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    // --- Helpers ---
    private void withTable(String createSQL, ThrowingRunnable testBody, String table) throws Exception {
        try {
            executeStatement(new String[]{createSQL});
            testBody.run();
        } finally {
            // DROP TABLE sin IF EXISTS
            executeStatement(new String[]{"DROP TABLE " + table});
        }
    }

    private void insertRow(String sql) throws Exception {
        executeStatement(new String[]{sql});
    }

    private ResultSet selectFromTable(String sql) throws Exception {
        return executeStatement(new String[]{sql});
    }

    private void assertRowExists(ResultSet rs, String expectedName) throws Exception {
        Assertions.assertTrue(rs.next(), "El ResultSet está vacío.");
        Assertions.assertEquals(expectedName, rs.getString("NAME"));
        Assertions.assertFalse(rs.next());
        rs.close();
    }

    // --- Tests ---

    @Test
    @Tag("mpp-tests")
    @DisplayName("Insertar 3 registros y validar")
    void testInsertThreeRecords() throws Exception {
        String table = "admin.testtable_001_" + randomAlphaString(5);
        withTable("CREATE TABLE " + table + "(ID INTEGER, NAME VARCHAR(255), AGE INTEGER) PI=ID type='BIN'", () -> {
            insertRow("INSERT INTO " + table + "(ID, NAME, AGE) VALUES (1,'name1',30)");
            insertRow("INSERT INTO " + table + "(ID, NAME, AGE) VALUES (2,'name2',25)");
            insertRow("INSERT INTO " + table + "(ID, NAME, AGE) VALUES (3,'name3',40)");

            for (int id = 1; id <= 3; id++) {
                try (ResultSet rs = selectFromTable("SELECT * FROM " + table + " WHERE ID = " + id)) {
                    assertRowExists(rs, "name" + id);
                }
            }
        }, table);
    }

    @Test
    @Tag("mpp-tests")
    @DisplayName("Actualizar 3 registros y validar")
    void testUpdateThreeRecords() throws Exception {
        String table = "admin.testtable_002_" + randomAlphaString(5);
        withTable("CREATE TABLE " + table + "(ID INTEGER, NAME VARCHAR(255), AGE INTEGER) PI=ID type='BIN'", () -> {
            insertRow("INSERT INTO " + table + "(ID, NAME, AGE) VALUES (1,'name1',30)");
            insertRow("INSERT INTO " + table + "(ID, NAME, AGE) VALUES (2,'name2',25)");
            insertRow("INSERT INTO " + table + "(ID, NAME, AGE) VALUES (3,'name3',40)");

            // Actualizar todos
            for (int id = 1; id <= 3; id++) {
                executeStatement(new String[]{"UPDATE " + table + " SET NAME='updated" + id + "' WHERE ID=" + id});
            }

            for (int id = 1; id <= 3; id++) {
                try (ResultSet rs = selectFromTable("SELECT * FROM " + table + " WHERE ID = " + id)) {
                    assertRowExists(rs, "updated" + id);
                }
            }
        }, table);
    }

    @Test
    @Tag("mpp-tests")
    @DisplayName("Eliminar 3 registros uno a uno y validar")
    void testDeleteRecordsIndividually() throws Exception {
        String table = "admin.testtable_003_" + randomAlphaString(5);
        withTable("CREATE TABLE " + table + "(ID INTEGER, NAME VARCHAR(255), AGE INTEGER) PI=ID type='BIN'", () -> {
            insertRow("INSERT INTO " + table + "(ID, NAME, AGE) VALUES (1,'name1',30)");
            insertRow("INSERT INTO " + table + "(ID, NAME, AGE) VALUES (2,'name2',25)");
            insertRow("INSERT INTO " + table + "(ID, NAME, AGE) VALUES (3,'name3',40)");

            for (int id = 1; id <= 3; id++) {
                executeStatement(new String[]{"DELETE FROM " + table + " WHERE ID=" + id});
                int deletedId = id;
                Awaitility.await().atMost(15, TimeUnit.SECONDS).pollInterval(300, TimeUnit.MILLISECONDS)
                        .untilAsserted(() -> {
                            try (ResultSet rs = selectFromTable("SELECT * FROM " + table + " WHERE ID=" + deletedId)) {
                                Assertions.assertFalse(rs.next(), "El registro con ID=" + deletedId + " debería estar eliminado.");
                            }
                        });
            }
        }, table);
    }

    @Test
    @Tag("mpp-tests")
    @DisplayName("Actualizar todos los nombres a la vez y validar")
    void testUpdateAllNames() throws Exception {
        String table = "admin.testtable_004_" + randomAlphaString(5);
        withTable("CREATE TABLE " + table + "(ID INTEGER, NAME VARCHAR(255), AGE INTEGER) PI=ID type='BIN'", () -> {
            insertRow("INSERT INTO " + table + "(ID, NAME, AGE) VALUES (1,'name1',30)");
            insertRow("INSERT INTO " + table + "(ID, NAME, AGE) VALUES (2,'name2',25)");
            insertRow("INSERT INTO " + table + "(ID, NAME, AGE) VALUES (3,'name3',40)");

            executeStatement(new String[]{"UPDATE " + table + " SET NAME='updatedAll'"});

            for (int id = 1; id <= 3; id++) {
                try (ResultSet rs = selectFromTable("SELECT * FROM " + table + " WHERE ID = " + id)) {
                    assertRowExists(rs, "updatedAll");
                }
            }
        }, table);
    }

    @Test
    @Tag("mpp-tests")
    @DisplayName("Eliminar todos los registros a la vez y validar")
    void testDeleteAllRecords() throws Exception {
        String table = "admin.testtable_005_" + randomAlphaString(5);
        withTable("CREATE TABLE " + table + "(ID INTEGER, NAME VARCHAR(255), AGE INTEGER) PI=ID type='BIN'", () -> {
            insertRow("INSERT INTO " + table + "(ID, NAME, AGE) VALUES (1,'name1',30)");
            insertRow("INSERT INTO " + table + "(ID, NAME, AGE) VALUES (2,'name2',25)");
            insertRow("INSERT INTO " + table + "(ID, NAME, AGE) VALUES (3,'name3',40)");

            executeStatement(new String[]{"DELETE FROM " + table});

            for (int id = 1; id <= 3; id++) {
                int deletedId = id;
                Awaitility.await().atMost(15, TimeUnit.SECONDS).pollInterval(300, TimeUnit.MILLISECONDS)
                        .untilAsserted(() -> {
                            try (ResultSet rs = selectFromTable("SELECT * FROM " + table + " WHERE ID = " + deletedId)) {
                                Assertions.assertFalse(rs.next(), "El registro con ID=" + deletedId + " debería estar eliminado.");
                            }
                        });
            }
        }, table);
    }

    @Test
    @Tag("mpp-tests")
    @DisplayName("ALTER TABLE ADD nueva columna y validar inserción")
    void testAlterTableAddColumn() throws Exception {
        String table = "admin.testtable_006_" + randomAlphaString(5);
        withTable("CREATE TABLE " + table + "(ID INTEGER, NAME VARCHAR, AGE INTEGER) PI=ID type='BIN'", () -> {
            executeStatement(new String[]{"ALTER TABLE " + table + " ADD new_col VARCHAR"});

            Awaitility.await().atMost(15, TimeUnit.SECONDS).pollInterval(300, TimeUnit.MILLISECONDS)
                    .untilAsserted(() -> {
                        insertRow("INSERT INTO " + table + "(ID, NAME, AGE, new_col) VALUES (1,'name1',30,'extra')");
                        try (ResultSet rs = selectFromTable("SELECT new_col FROM " + table + " WHERE ID=1")) {
                            Assertions.assertTrue(rs.next(), "El ResultSet está vacío.");
                            Assertions.assertEquals("extra", rs.getString("NEW_COL"));
                        }
                    });
        }, table);
    }

    @Test
    @Tag("mpp-tests")
    @DisplayName("ALTER TABLE DROP columna y validar inserción sin columna")
    void testAlterTableDropColumn() throws Exception {
        String table = "admin.testtable_007_" + randomAlphaString(5);
        withTable("CREATE TABLE " + table + "(ID INTEGER, NAME VARCHAR, AGE INTEGER) PI=ID type='BIN'", () -> {
            // Primero agregamos columna para luego eliminarla
            executeStatement(new String[]{"ALTER TABLE " + table + " ADD temp_col VARCHAR"});
            executeStatement(new String[]{"ALTER TABLE " + table + " DROP COLUMN temp_col"});

            // Verificación: podemos insertar sin la columna eliminada
            Awaitility.await().atMost(15, TimeUnit.SECONDS).pollInterval(300, TimeUnit.MILLISECONDS)
                    .untilAsserted(() -> {
                        insertRow("INSERT INTO " + table + "(ID, NAME, AGE) VALUES (1,'name1',30)");
                        try (ResultSet rs = selectFromTable("SELECT * FROM " + table + " WHERE ID=1")) {
                            Assertions.assertTrue(rs.next(), "El ResultSet está vacío.");
                            Assertions.assertEquals("name1", rs.getString("NAME"));
                        }
                    });
        }, table);
    }

    @Test
    @Tag("mpp-tests")
    @DisplayName("Redirección transparente desde nodo follower (8082) hacia el líder (8081)")
    void testFollowerRedirectsClientToLeader() throws Exception {
        try (Connection followerConn = DriverManager.getConnection("jdbc:service:localhost:8082", "admin", "admin");
             Statement stmt = followerConn.createStatement()) {
            Assertions.assertTrue(stmt.execute("SELECT * FROM BASE.SCHEMAS"));
            try (ResultSet rs = stmt.getResultSet()) {
                Assertions.assertTrue(rs.next(), "El follower debería redirigir al líder y retornar esquemas");
            }
        }
    }

    @Test
    @Tag("mpp-tests")
    @DisplayName("Conexión directa (direct=true) a nodo follower ejecuta localmente sin redirigir")
    void testDirectConnectionToFollowerExecutesLocally() throws Exception {
        Properties props = new Properties();
        props.setProperty("user", "admin");
        props.setProperty("password", "admin");
        props.setProperty("direct", "true");
        try (Connection directConn = DriverManager.getConnection("jdbc:service:localhost:8082", props);
             Statement stmt = directConn.createStatement()) {
            Assertions.assertTrue(stmt.execute("SELECT * FROM BASE.DATATYPES"));
            try (ResultSet rs = stmt.getResultSet()) {
                Assertions.assertNotNull(rs, "Conexión directa debe responder localmente sin redirección");
            }
        }
    }

    @Test
    @Tag("mpp-tests")
    @DisplayName("Consulta distribuida COUNT(*) y WITH(NO_MVCC) entre particiones")
    void testDistributedCountAndNoMvccAcrossPartitions() throws Exception {
        String table = "admin.testtable_mpp_dist_" + randomAlphaString(5);
        executeStatement(new String[]{"CREATE TABLE " + table + "(ID INTEGER, NAME VARCHAR, AGE INTEGER) PI=ID type='BIN'"});
        try {
            for (int i = 1; i <= 5; i++) {
                insertRow("INSERT INTO " + table + "(ID, NAME, AGE) VALUES (" + i + ",'n" + i + "'," + (20 + i) + ")");
            }
            try (ResultSet rs = selectFromTable("SELECT COUNT(*) AS CANTIDAD FROM " + table)) {
                Assertions.assertTrue(rs.next());
                Assertions.assertEquals(5, rs.getInt("CANTIDAD"));
                Assertions.assertFalse(rs.next(), "COUNT(*) distribuido debe retornar exactamente 1 fila");
            }

            try (ResultSet rsAgg = selectFromTable(
                    "SELECT SUM(AGE) AS TOTAL, MIN(AGE) AS MIN_AGE, MAX(AGE) AS MAX_AGE FROM " + table)) {
                Assertions.assertTrue(rsAgg.next());
                Assertions.assertEquals(115, rsAgg.getInt("TOTAL"));
                Assertions.assertEquals(21, rsAgg.getInt("MIN_AGE"));
                Assertions.assertEquals(25, rsAgg.getInt("MAX_AGE"));
            }

            try (ResultSet rsOrder = selectFromTable("SELECT ID FROM " + table + " ORDER BY ID DESC LIMIT 2")) {
                Assertions.assertTrue(rsOrder.next());
                Assertions.assertEquals(5, rsOrder.getInt("ID"));
                Assertions.assertTrue(rsOrder.next());
                Assertions.assertEquals(4, rsOrder.getInt("ID"));
                Assertions.assertFalse(rsOrder.next());
            }

            try (ResultSet rsNoMvcc = selectFromTable("SELECT COUNT(*) AS CANTIDAD FROM " + table + " WITH(NO_MVCC)")) {
                Assertions.assertTrue(rsNoMvcc.next());
                Assertions.assertEquals(5, rsNoMvcc.getInt("CANTIDAD"));
                Assertions.assertFalse(rsNoMvcc.next());
            }
        } finally {
            executeStatement(new String[]{"DROP TABLE " + table});
        }
    }

}
