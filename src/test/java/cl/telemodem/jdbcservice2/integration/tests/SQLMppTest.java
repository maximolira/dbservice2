package cl.telemodem.jdbcservice2.integration.tests;

import java.security.SecureRandom;
import java.sql.ResultSet;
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
	

    // --- Helpers ---
    private void withTable(String createSQL, Runnable testBody,String table) throws Exception {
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
    	String table = "admin.testtable_001_"+randomAlphaString(5);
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
        },table);
    }

    @Test
    @Tag("mpp-tests")
    @DisplayName("Actualizar 3 registros y validar")
    void testUpdateThreeRecords() throws Exception {
    	String table = "admin.testtable_002_"+randomAlphaString(5);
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
        	
        },table);
    }

    @Test
    @Tag("mpp-tests")
    @DisplayName("Eliminar 3 registros uno a uno y validar")
    void testDeleteRecordsIndividually() throws Exception {
    	String table = "admin.testtable_003_"+randomAlphaString(5);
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
        },table);
    }

    @Test
    @Tag("mpp-tests")
    @DisplayName("Actualizar todos los nombres a la vez y validar")
    void testUpdateAllNames() throws Exception {
    	String table = "admin.testtable_004_"+randomAlphaString(5);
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
        },table);
    }

    @Test
    @Tag("mpp-tests")
    @DisplayName("Eliminar todos los registros a la vez y validar")
    void testDeleteAllRecords() throws Exception {
    	String table = "admin.testtable_005_"+randomAlphaString(5);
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
        },table);
    }
    @Test
    @Tag("mpp-tests")
    @DisplayName("ALTER TABLE ADD nueva columna y validar inserción")
    void testAlterTableAddColumn() throws Exception {
    	String table = "admin.testtable_006_"+randomAlphaString(5);
        withTable("CREATE TABLE " + table + "(ID INTEGER, NAME VARCHAR, AGE INTEGER) PI=ID type='BIN'", () -> {
            try {
                executeStatement(new String[]{"ALTER TABLE " + table + " ADD new_col VARCHAR"}, "admin", "admin");
                
                Thread.sleep(1000);
                
                insertRow("INSERT INTO " + table + "(ID, NAME, AGE, new_col) VALUES (1,'name1',30,'extra')");

                try (ResultSet rs = selectFromTable("SELECT new_col FROM " + table + " WHERE ID=1")) {
                    Assertions.assertTrue(rs.next(), "El ResultSet está vacío.");
                    Assertions.assertEquals("extra", rs.getString("NEW_COL"));
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        },table);
    }

    @Test
    @Tag("mpp-tests")
    @DisplayName("ALTER TABLE DROP columna y validar inserción sin columna")
    void testAlterTableDropColumn() throws Exception {
    	String table = "admin.testtable_007_"+randomAlphaString(5);
        withTable("CREATE TABLE " + table + "(ID INTEGER, NAME VARCHAR, AGE INTEGER) PI=ID type='BIN'", () -> {
            try {
                // Primero agregamos columna para luego eliminarla
                executeStatement(new String[]{"ALTER TABLE " + table + " ADD temp_col VARCHAR"}, "admin", "admin");
                executeStatement(new String[]{"ALTER TABLE " + table + " DROP COLUMN temp_col"}, "admin", "admin");

                // Verificación: podemos insertar sin la columna eliminada
                insertRow("INSERT INTO " + table + "(ID, NAME, AGE) VALUES (1,'name1',30)");

                try (ResultSet rs = selectFromTable("SELECT * FROM " + table + " WHERE ID=1")) {
                    Assertions.assertTrue(rs.next(), "El ResultSet está vacío.");
                    Assertions.assertEquals("name1", rs.getString("NAME"));
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        },table);
    }

}
