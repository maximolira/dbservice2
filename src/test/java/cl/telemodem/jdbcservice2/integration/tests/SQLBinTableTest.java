package cl.telemodem.jdbcservice2.integration.tests;

import java.sql.ResultSet;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.annotation.DirtiesContext.ClassMode;
import org.springframework.test.context.TestPropertySource;

import cl.telemodem.jdbcservice2.integration.BaseSQLTest;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT)
@DirtiesContext(classMode = ClassMode.AFTER_CLASS)
@TestPropertySource(properties = "spring.profiles.active=test")
public class SQLBinTableTest extends BaseSQLTest {

    @Test
    @Tag("binary-table-tests")
    @DisplayName("creacion de usuario, se valida GRANT. Se prueba sobre tabla con almacenamiento binario ")
    void validateSQL001() throws Exception {
        String user = "testuser001";
        String table = "testtable001";

        String sql0 = "CREATE USER " + user + " IDENTIFIED BY 'testing'";
        this.executeStatement(new String[] {sql0},"admin","admin");
        String sql1 = "CREATE TABLE " + user + "." + table + "(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='BIN'";
        try {
            this.executeStatement(new String[] {sql1},"admin","admin");    
        } catch (Exception e) {
            String sql02 = "GRANT CREATE ON " + user + " TO ADMIN";
            String sql03 = "GRANT SELECT ON " + user + " TO ADMIN";
            String sql04 = "GRANT INSERT ON " + user + " TO ADMIN";
            String sql05 = "GRANT DROP ON " + user + " TO ADMIN";
            this.executeStatement(new String[] {sql02},"admin","admin");
            this.executeStatement(new String[] {sql03},"admin","admin");
            this.executeStatement(new String[] {sql04},"admin","admin");
            this.executeStatement(new String[] {sql05},"admin","admin");
            this.executeStatement(new String[] {sql1},"admin","admin");    
        }
        String sql2 = "select * from " + user + "." + table;
        ResultSet result = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertFalse(result.next(), "La tabla debería estar vacía.");

        String sql4 = "INSERT INTO " + user + "." + table + "(ID,NAME,AGE) values (1,'test',30);";
        this.executeStatement(new String[] {sql4},"admin","admin");

        ResultSet result2 = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertTrue(result2.next(), "La tabla no debería estar vacía.");

        String sql3 = "drop table " + user + "." + table;
        this.executeStatement(new String[] {sql3},"admin","admin");

        String sql5 = "drop user " + user;
        this.executeStatement(new String[] {sql5},"admin","admin");
    }

    @Test
    @Tag("binary-table-tests")
    @DisplayName("Validación de UPDATE sobre tabla BIN")
    void validateSQL002() throws Exception {
        String table = "testtable002";
        String createTable = "CREATE TABLE admin." + table + "(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='BIN'";
        String selectQuery = "SELECT * FROM admin." + table + " WHERE ID=1";

        this.executeStatement(new String[]{createTable}, "admin", "admin");
        this.executeStatement(new String[]{"INSERT INTO admin." + table + "(ID,NAME,AGE) VALUES (1,'Alice',30)"}, "admin", "admin");
        this.executeStatement(new String[]{"INSERT INTO admin." + table + "(ID,NAME,AGE) VALUES (2,'Bob',25)"}, "admin", "admin");

        ResultSet result1 = this.executeStatement(new String[]{selectQuery}, "admin", "admin");
        Assertions.assertTrue(result1.next(), "Fila con ID=1 no encontrada");
        Assertions.assertEquals("Alice", result1.getString("NAME"));
        Assertions.assertEquals(30, result1.getInt("AGE"));
        result1.close();

        String updateSql = "UPDATE admin." + table + " SET NAME='Charlie', AGE=31 WHERE ID=1";
        this.executeStatement(new String[]{updateSql}, "admin", "admin");

        ResultSet result2 = this.executeStatement(new String[]{selectQuery}, "admin", "admin");
        Assertions.assertTrue(result2.next());
        Assertions.assertEquals("Charlie", result2.getString("NAME"));
        Assertions.assertEquals(31, result2.getInt("AGE"));
        Assertions.assertFalse(result2.next());
        result2.close();

        ResultSet result3 = this.executeStatement(new String[]{"SELECT * FROM admin." + table + " WHERE ID=2"}, "admin", "admin");
        Assertions.assertTrue(result3.next());
        Assertions.assertEquals("Bob", result3.getString("NAME"));
        Assertions.assertEquals(25, result3.getInt("AGE"));
        Assertions.assertFalse(result3.next());
        result3.close();

        this.executeStatement(new String[]{"DROP TABLE admin." + table}, "admin", "admin");
    }

    @Test
    @Tag("binary-table-tests")
    @DisplayName("Se prueba sobre tabla con almacenamiento binario, luego se realiza COMPACT ")
    void validateSQL003() throws Exception {
        String user = "testuser003";
        String table = "testtable003";

        String sql0 = "CREATE USER " + user + " IDENTIFIED BY 'testing'";
        this.executeStatement(new String[] {sql0},"admin","admin");
        String sql1 = "CREATE TABLE " + user + "." + table + "(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='BIN'";
        try {
            this.executeStatement(new String[] {sql1},"admin","admin");    
        } catch (Exception e) {
            String sql02 = "GRANT CREATE ON " + user + " TO ADMIN";
            String sql03 = "GRANT SELECT ON " + user + " TO ADMIN";
            String sql04 = "GRANT INSERT ON " + user + " TO ADMIN";
            String sql05 = "GRANT DROP ON " + user + " TO ADMIN";
            this.executeStatement(new String[] {sql02},"admin","admin");
            this.executeStatement(new String[] {sql03},"admin","admin");
            this.executeStatement(new String[] {sql04},"admin","admin");
            this.executeStatement(new String[] {sql05},"admin","admin");
            this.executeStatement(new String[] {sql1},"admin","admin");    
        }

        String sql2 = "select * from " + user + "." + table;
        ResultSet result = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertFalse(result.next(), "La tabla debería estar vacía.");

        this.executeStatement(new String[] {"INSERT INTO " + user + "." + table + "(ID,NAME,AGE) values (1,'test',30)"}, "admin","admin");
        this.executeStatement(new String[] {"INSERT INTO " + user + "." + table + "(ID,NAME,AGE) values (2,'test',30)"}, "admin","admin");
        this.executeStatement(new String[] {"INSERT INTO " + user + "." + table + "(ID,NAME,AGE) values (3,'test',30)"}, "admin","admin");

        ResultSet result2 = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertTrue(result2.next(), "La tabla no debería estar vacía.");

        String sql7 = "CALL BASE.COMPACT('" + user.toUpperCase() + "','" + table.toUpperCase() + "');";
        this.executeStatement(new String[] {sql7},"admin","admin");

        this.executeStatement(new String[] {"drop table " + user + "." + table},"admin","admin");
        this.executeStatement(new String[] {"drop user " + user},"admin","admin");
    }

    @Test
    @Tag("binary-table-tests")
    @DisplayName("creacion de usuario, se valida GRANT. Se prueba sobre tabla con almacenamiento binario con INDICE")
    void validateSQL004() throws Exception {
        String user = "testuser004";
        String table = "testtable004";

        this.executeStatement(new String[] {"CREATE USER " + user + " IDENTIFIED BY 'testing'"},"admin","admin");
        String sql1 = "CREATE TABLE " + user + "." + table + "(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='BIN' PI='ID'";
        try {
            this.executeStatement(new String[] {sql1},"admin","admin");    
        } catch (Exception e) {
            this.executeStatement(new String[] {"GRANT CREATE ON " + user + " TO ADMIN"},"admin","admin");
            this.executeStatement(new String[] {"GRANT SELECT ON " + user + " TO ADMIN"},"admin","admin");
            this.executeStatement(new String[] {"GRANT INSERT ON " + user + " TO ADMIN"},"admin","admin");
            this.executeStatement(new String[] {"GRANT DROP ON " + user + " TO ADMIN"},"admin","admin");
            this.executeStatement(new String[] {sql1},"admin","admin");    
        }

        String sql2 = "select * from " + user + "." + table;
        ResultSet result = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertFalse(result.next(), "La tabla debería estar vacía.");

        this.executeStatement(new String[] {"INSERT INTO " + user + "." + table + "(ID,NAME,AGE) values (1,'test',30)"},"admin","admin");

        ResultSet result2 = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertTrue(result2.next(), "La tabla no debería estar vacía.");

        ResultSet result3 = this.executeStatement(new String[] {"select * from " + user + "." + table + " where ID = 1"},"admin","admin");
        Assertions.assertTrue(result3.next(), "La tabla no debería estar vacía.");

        this.executeStatement(new String[] {"drop table " + user + "." + table},"admin","admin");
        this.executeStatement(new String[] {"drop user " + user},"admin","admin");
    }

    @Test
    @Tag("binary-table-tests")
    @DisplayName("Prueba de INSERT sobre tabla BIN")
    void validateSQL005() throws Exception {
        String table = "testtable005";
        String createTable = "CREATE TABLE admin." + table + "(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='BIN'";
        this.executeStatement(new String[]{createTable}, "admin", "admin");

        this.executeStatement(new String[]{"INSERT INTO admin." + table + "(ID,NAME,AGE) VALUES (1,'Alice',30)"}, "admin", "admin");

        ResultSet result = this.executeStatement(new String[]{"SELECT * FROM admin." + table + " WHERE ID=1"}, "admin", "admin");
        Assertions.assertTrue(result.next());
        Assertions.assertEquals("Alice", result.getString("NAME"));
        Assertions.assertEquals(30, result.getInt("AGE"));
        Assertions.assertFalse(result.next());
        result.close();

        this.executeStatement(new String[]{"DROP TABLE admin." + table}, "admin", "admin");
    }

    @Test
    @Tag("binary-table-tests")
    @DisplayName("Prueba de UPDATE sobre tabla BIN")
    void validateSQL006() throws Exception {
        String table = "testtable006";
        String createTable = "CREATE TABLE admin." + table + "(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='BIN'";
        this.executeStatement(new String[]{createTable}, "admin", "admin");

        this.executeStatement(new String[]{"INSERT INTO admin." + table + "(ID,NAME,AGE) VALUES (1,'Alice',30)"}, "admin", "admin");

        this.executeStatement(new String[]{"UPDATE admin." + table + " SET NAME='Bob', AGE=31 WHERE ID=1"}, "admin", "admin");

        ResultSet result = this.executeStatement(new String[]{"SELECT * FROM admin." + table + " WHERE ID=1"}, "admin", "admin");
        Assertions.assertTrue(result.next());
        Assertions.assertEquals("Bob", result.getString("NAME"));
        Assertions.assertEquals(31, result.getInt("AGE"));
        Assertions.assertFalse(result.next());
        result.close();

        this.executeStatement(new String[]{"DROP TABLE admin." + table}, "admin", "admin");
    }

    @Test
    @Tag("binary-table-tests")
    @DisplayName("Prueba de DELETE sobre tabla BIN")
    void validateSQL007() throws Exception {
        String table = "testtable007";
        String createTable = "CREATE TABLE admin." + table + "(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='BIN'";
        this.executeStatement(new String[]{createTable}, "admin", "admin");

        this.executeStatement(new String[]{
            "INSERT INTO admin." + table + "(ID,NAME,AGE) VALUES (1,'Alice',30)",
            "INSERT INTO admin." + table + "(ID,NAME,AGE) VALUES (2,'Bob',25)"
        }, "admin", "admin");

        this.executeStatement(new String[]{"DELETE FROM admin." + table + " WHERE ID=1"}, "admin", "admin");

        ResultSet result1 = this.executeStatement(new String[]{"SELECT * FROM admin." + table + " WHERE ID=1"}, "admin", "admin");
        Assertions.assertFalse(result1.next());
        result1.close();

        ResultSet result2 = this.executeStatement(new String[]{"SELECT * FROM admin." + table + " WHERE ID=2"}, "admin", "admin");
        Assertions.assertTrue(result2.next());
        Assertions.assertEquals("Bob", result2.getString("NAME"));
        Assertions.assertEquals(25, result2.getInt("AGE"));
        Assertions.assertFalse(result2.next());
        result2.close();

        this.executeStatement(new String[]{"DROP TABLE admin." + table}, "admin", "admin");
    }

    @Test
    @Tag("profiled-tests")
    @DisplayName("Insert masivo con conteo incremental en tabla BIN")
    void validateSQL008() throws Exception {
        String user = "testuser008";
        String table = "testtable008";

        this.executeStatement(new String[]{"CREATE USER " + user + " IDENTIFIED BY 'testing'"},"admin","admin");
        this.executeStatement(new String[]{"GRANT CREATE ON " + user + " TO ADMIN"},"admin","admin");
        this.executeStatement(new String[]{"GRANT SELECT ON " + user + " TO ADMIN"},"admin","admin");
        this.executeStatement(new String[]{"GRANT INSERT ON " + user + " TO ADMIN"},"admin","admin");
        this.executeStatement(new String[]{"GRANT DROP ON " + user + " TO ADMIN"},"admin","admin");

        this.executeStatement(new String[]{"CREATE TABLE " + user + "." + table + "(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='BIN'"},"admin","admin");

        for (int i = 1; i <= 100; i++) {
            this.executeStatement(new String[]{"INSERT INTO " + user + "." + table + "(ID,NAME,AGE) VALUES (" + i + ",'name" + i + "'," + (20 + (i%50)) + ")"},"admin","admin");
            ResultSet rs = this.executeStatement(new String[]{"SELECT COUNT(*) AS total FROM " + user + "." + table},"admin","admin");
            Assertions.assertTrue(rs.next());
            Assertions.assertEquals(i, rs.getInt("TOTAL"));
        }

        this.executeStatement(new String[]{"DROP TABLE " + user + "." + table},"admin","admin");
        this.executeStatement(new String[]{"DROP USER " + user},"admin","admin");
    }

    @Test
    @Tag("collection-tests")
    @DisplayName("CREATE INDEX con tabla BIN")
    void validateSQL009() throws Exception {
        String table = "testtable009";

        this.executeStatement(new String[]{"CREATE TABLE admin." + table + "(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) PI=ID type='BIN'"},"admin","admin");

        ResultSet result = this.executeStatement(new String[]{"select * from admin." + table},"admin","admin");
        Assertions.assertFalse(result.next());

        this.executeStatement(new String[]{"INSERT INTO admin." + table + "(ID,NAME,AGE) values (1,'test',31)"},"admin","admin");
        this.executeStatement(new String[]{"INSERT INTO admin." + table + "(ID,NAME,AGE) values (2,'test1',32)"},"admin","admin");
        this.executeStatement(new String[]{"INSERT INTO admin." + table + "(ID,NAME,AGE) values (3,'test',33)"},"admin","admin");

        this.executeStatement(new String[]{"CREATE INDEX idx_name ON admin." + table + "(NAME)"},"admin","admin");

        ResultSet result1 = this.executeStatement(new String[]{"select * from admin." + table + " where NAME = 'test'"},"admin","admin");
        Assertions.assertTrue(result1.next());
        Assertions.assertEquals("test", result1.getString("NAME"));

        this.executeStatement(new String[]{"drop table admin." + table},"admin","admin");
    }
}
