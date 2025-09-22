package cl.telemodem.jdbcservice2.integration.tests;

import java.sql.ResultSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import cl.telemodem.jdbcservice2.integration.BaseMPPTest;
import org.junit.jupiter.api.Assertions;

public class SQLMppTest extends BaseMPPTest {

    private final String table = "admin.testtable";

    // --- Helpers ---
    private void withTable(String createSQL, Runnable testBody) throws Exception {
        try {
            executeStatement(new String[]{createSQL}, "admin", "admin");
            testBody.run();
        } finally {
            // DROP TABLE sin IF EXISTS
            executeStatement(new String[]{"DROP TABLE " + table}, "admin", "admin");
        }
    }

    private void insertRow(String sql) throws Exception {
        executeStatement(new String[]{sql}, "admin", "admin");
    }

    private ResultSet selectFromTable(String sql) throws Exception {
        return executeStatement(new String[]{sql}, "admin", "admin");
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
        withTable("CREATE TABLE " + table + "(ID INTEGER, NAME VARCHAR(255), AGE INTEGER) PI=ID type='BIN'", () -> {
            try {
            	insertRow("INSERT INTO " + table + "(ID, NAME, AGE) VALUES (1,'name1',30)");
                insertRow("INSERT INTO " + table + "(ID, NAME, AGE) VALUES (2,'name2',25)");
                insertRow("INSERT INTO " + table + "(ID, NAME, AGE) VALUES (3,'name3',40)");

                for (int id = 1; id <= 3; id++) {
                    try (ResultSet rs = selectFromTable("SELECT * FROM " + table + " WHERE ID = " + id)) {
                        assertRowExists(rs, "name" + id);
                    }
                }
	
			} catch (Exception e) {
				e.printStackTrace();
			}
        });
    }

    @Test
    @Tag("mpp-tests")
    @DisplayName("Actualizar 3 registros y validar")
    void testUpdateThreeRecords() throws Exception {
        withTable("CREATE TABLE " + table + "(ID INTEGER, NAME VARCHAR(255), AGE INTEGER) PI=ID type='BIN'", () -> {
            try {
            	insertRow("INSERT INTO " + table + "(ID, NAME, AGE) VALUES (1,'name1',30)");
                insertRow("INSERT INTO " + table + "(ID, NAME, AGE) VALUES (2,'name2',25)");
                insertRow("INSERT INTO " + table + "(ID, NAME, AGE) VALUES (3,'name3',40)");

                // Actualizar todos
                for (int id = 1; id <= 3; id++) {
                    executeStatement(new String[]{"UPDATE " + table + " SET NAME='updated" + id + "' WHERE ID=" + id}, "admin", "admin");
                }

                for (int id = 1; id <= 3; id++) {
                    try (ResultSet rs = selectFromTable("SELECT * FROM " + table + " WHERE ID = " + id)) {
                        assertRowExists(rs, "updated" + id);
                    }
                }	
			} catch (Exception e) {
				e.printStackTrace();
			}
        	
        });
    }

    @Test
    @Tag("mpp-tests")
    @DisplayName("Eliminar 3 registros uno a uno y validar")
    void testDeleteRecordsIndividually() throws Exception {
        withTable("CREATE TABLE " + table + "(ID INTEGER, NAME VARCHAR(255), AGE INTEGER) PI=ID type='BIN'", () -> {
            try {
            	insertRow("INSERT INTO " + table + "(ID, NAME, AGE) VALUES (1,'name1',30)");
                insertRow("INSERT INTO " + table + "(ID, NAME, AGE) VALUES (2,'name2',25)");
                insertRow("INSERT INTO " + table + "(ID, NAME, AGE) VALUES (3,'name3',40)");

                for (int id = 1; id <= 3; id++) {
                    executeStatement(new String[]{"DELETE FROM " + table + " WHERE ID=" + id}, "admin", "admin");
                    try (ResultSet rs = selectFromTable("SELECT * FROM " + table + " WHERE ID=" + id)) {
                        Assertions.assertFalse(rs.next(), "El registro con ID=" + id + " debería estar eliminado.");
                    }
                }	
			} catch (Exception e) {
				e.printStackTrace();
			}
        	
        });
    }

    @Test
    @Tag("mpp-tests")
    @DisplayName("Actualizar todos los nombres a la vez y validar")
    void testUpdateAllNames() throws Exception {
        withTable("CREATE TABLE " + table + "(ID INTEGER, NAME VARCHAR(255), AGE INTEGER) PI=ID type='BIN'", () -> {
            try {
            	insertRow("INSERT INTO " + table + "(ID, NAME, AGE) VALUES (1,'name1',30)");
                insertRow("INSERT INTO " + table + "(ID, NAME, AGE) VALUES (2,'name2',25)");
                insertRow("INSERT INTO " + table + "(ID, NAME, AGE) VALUES (3,'name3',40)");

                executeStatement(new String[]{"UPDATE " + table + " SET NAME='updatedAll'"}, "admin", "admin");

                for (int id = 1; id <= 3; id++) {
                    try (ResultSet rs = selectFromTable("SELECT * FROM " + table + " WHERE ID=" + id)) {
                        assertRowExists(rs, "updatedAll");
                    }
                }	
			} catch (Exception e) {
				e.printStackTrace();
			}
        });
    }

    @Test
    @Tag("mpp-tests")
    @DisplayName("Eliminar todos los registros a la vez y validar")
    void testDeleteAllRecords() throws Exception {
        withTable("CREATE TABLE " + table + "(ID INTEGER, NAME VARCHAR(255), AGE INTEGER) PI=ID type='BIN'", () -> {
            try {
            	insertRow("INSERT INTO " + table + "(ID, NAME, AGE) VALUES (1,'name1',30)");
                insertRow("INSERT INTO " + table + "(ID, NAME, AGE) VALUES (2,'name2',25)");
                insertRow("INSERT INTO " + table + "(ID, NAME, AGE) VALUES (3,'name3',40)");

                executeStatement(new String[]{"DELETE FROM " + table}, "admin", "admin");

                for (int id = 1; id <= 3; id++) {
                    try (ResultSet rs = selectFromTable("SELECT * FROM " + table + " WHERE ID=" + id)) {
                        Assertions.assertFalse(rs.next(), "El registro con ID=" + id + " debería estar eliminado.");
                    }
                }
	
			} catch (Exception e) {
				e.printStackTrace();
			}
        });
    }
}
