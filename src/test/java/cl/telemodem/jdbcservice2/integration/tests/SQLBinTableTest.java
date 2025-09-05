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
		String sql0 = "CREATE USER testuser IDENTIFIED BY 'testing'";
    	this.executeStatement(new String[] {sql0},"admin","admin");
    	String sql1 = "CREATE TABLE testuser.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='BIN'";
    	try {
    		this.executeStatement(new String[] {sql1},"admin","admin");	
		} catch (Exception e) {
			String sql02 = "GRANT CREATE ON TESTUSER TO ADMIN";
			String sql03 = "GRANT SELECT ON TESTUSER TO ADMIN";
			String sql04 = "GRANT INSERT ON TESTUSER TO ADMIN";
			String sql05 = "GRANT DROP ON TESTUSER TO ADMIN";
			this.executeStatement(new String[] {sql02},"admin","admin");
			this.executeStatement(new String[] {sql03},"admin","admin");
			this.executeStatement(new String[] {sql04},"admin","admin");
			this.executeStatement(new String[] {sql05},"admin","admin");
			this.executeStatement(new String[] {sql1},"admin","admin");	
		}
    	String sql2 = "select * from testuser.testtable";
        ResultSet result = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertFalse(result.next(), "La tabla debería estar vacía.");
        
        String sql4 = "INSERT INTO testuser.testtable(ID,NAME,AGE) values (1,'test',30);";
        this.executeStatement(new String[] {sql4},"admin","admin");
        
        ResultSet result2 = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertTrue(result2.next(), "La tabla no debería estar vacía.");
        
        String sql3 = "drop table testuser.testtable";
        this.executeStatement(new String[] {sql3},"admin","admin");
        
        String sql5 = "drop user testuser";
        this.executeStatement(new String[] {sql5},"admin","admin");
	}

	@Test
	@Tag("binary-table-tests")
    @DisplayName("Validación de UPDATE sobre tabla BIN")
    void validateSQL002() throws Exception {
        String createTable = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='BIN'";
        String selectQuery = "SELECT * FROM admin.testtable WHERE ID=1";

        // Crear tabla
        this.executeStatement(new String[]{createTable}, "admin", "admin");

        // Insertar filas
        this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) VALUES (1,'Alice',30)"}, "admin", "admin");
        this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) VALUES (2,'Bob',25)"}, "admin", "admin");
        
        // Verificar valores iniciales
        ResultSet result1 = this.executeStatement(new String[]{selectQuery}, "admin", "admin");
        Assertions.assertTrue(result1.next(), "Fila con ID=1 no encontrada");
        Assertions.assertEquals("Alice", result1.getString("NAME"));
        Assertions.assertEquals(30, result1.getInt("AGE"));
        result1.close();

        // Ejecutar UPDATE
        String updateSql = "UPDATE admin.testtable SET NAME='Charlie', AGE=31 WHERE ID=1";
        this.executeStatement(new String[]{updateSql}, "admin", "admin");

        // Verificar que solo la fila con ID=1 se actualizó
        ResultSet result2 = this.executeStatement(new String[]{selectQuery}, "admin", "admin");
        Assertions.assertTrue(result2.next(), "Fila con ID=1 no encontrada después del UPDATE");
        Assertions.assertEquals("Charlie", result2.getString("NAME"), "El NAME no fue actualizado correctamente");
        Assertions.assertEquals(31, result2.getInt("AGE"), "El AGE no fue actualizado correctamente");
        Assertions.assertFalse(result2.next(), "No debería haber más de una fila con ID=1");
        result2.close();

        // Verificar que la fila con ID=2 no cambió
        ResultSet result3 = this.executeStatement(new String[]{"SELECT * FROM admin.testtable WHERE ID=2"}, "admin", "admin");
        Assertions.assertTrue(result3.next(), "Fila con ID=2 no encontrada");
        Assertions.assertEquals("Bob", result3.getString("NAME"), "Fila ID=2 NAME no debería haber cambiado");
        Assertions.assertEquals(25, result3.getInt("AGE"), "Fila ID=2 AGE no debería haber cambiado");
        Assertions.assertFalse(result3.next());
        result3.close();

        // Limpiar
        this.executeStatement(new String[]{"DROP TABLE admin.testtable"}, "admin", "admin");
    }

	@Test
    @Tag("binary-table-tests")
    @DisplayName("Se prueba sobre tabla con almacenamiento binario, luego se realiza COMPACT ")
    void validateSQL003() throws Exception {
		String sql0 = "CREATE USER testuser IDENTIFIED BY 'testing'";
    	this.executeStatement(new String[] {sql0},"admin","admin");
    	String sql1 = "CREATE TABLE testuser.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='BIN'";
    	try {
    		this.executeStatement(new String[] {sql1},"admin","admin");	
		} catch (Exception e) {
			String sql02 = "GRANT CREATE ON TESTUSER TO ADMIN";
			String sql03 = "GRANT SELECT ON TESTUSER TO ADMIN";
			String sql04 = "GRANT INSERT ON TESTUSER TO ADMIN";
			String sql05 = "GRANT DROP ON TESTUSER TO ADMIN";
			this.executeStatement(new String[] {sql02},"admin","admin");
			this.executeStatement(new String[] {sql03},"admin","admin");
			this.executeStatement(new String[] {sql04},"admin","admin");
			this.executeStatement(new String[] {sql05},"admin","admin");
			this.executeStatement(new String[] {sql1},"admin","admin");	
		}
    	String sql2 = "select * from testuser.testtable";
        ResultSet result = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertFalse(result.next(), "La tabla debería estar vacía.");
        
        String sql4 = "INSERT INTO testuser.testtable(ID,NAME,AGE) values (1,'test',30);";
        this.executeStatement(new String[] {sql4},"admin","admin");
        
        String sql5 = "INSERT INTO testuser.testtable(ID,NAME,AGE) values (2,'test',30);";
        this.executeStatement(new String[] {sql5},"admin","admin");
        
        String sql6 = "INSERT INTO testuser.testtable(ID,NAME,AGE) values (3,'test',30);";
        this.executeStatement(new String[] {sql6},"admin","admin");
        
        ResultSet result2 = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertTrue(result2.next(), "La tabla no debería estar vacía.");
        
        String sql7 = "CALL BASE.COMPACT('TESTUSER','TESTTABLE');";
        this.executeStatement(new String[] {sql7},"admin","admin");
        
        String sql3 = "drop table testuser.testtable";
        this.executeStatement(new String[] {sql3},"admin","admin");
        
        String sqlf = "drop user testuser";
        this.executeStatement(new String[] {sqlf},"admin","admin");
	}

	@Test
	@Tag("binary-table-tests")
    @DisplayName("creacion de usuario, se valida GRANT. Se prueba sobre tabla con almacenamiento binario con INDICE")
    void validateSQL004() throws Exception {
		String sql0 = "CREATE USER testuser IDENTIFIED BY 'testing'";
    	this.executeStatement(new String[] {sql0},"admin","admin");
    	String sql1 = "CREATE TABLE testuser.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='BIN' PI='ID'";
    	try {
    		this.executeStatement(new String[] {sql1},"admin","admin");	
		} catch (Exception e) {
			String sql02 = "GRANT CREATE ON TESTUSER TO ADMIN";
			String sql03 = "GRANT SELECT ON TESTUSER TO ADMIN";
			String sql04 = "GRANT INSERT ON TESTUSER TO ADMIN";
			String sql05 = "GRANT DROP ON TESTUSER TO ADMIN";
			this.executeStatement(new String[] {sql02},"admin","admin");
			this.executeStatement(new String[] {sql03},"admin","admin");
			this.executeStatement(new String[] {sql04},"admin","admin");
			this.executeStatement(new String[] {sql05},"admin","admin");
			this.executeStatement(new String[] {sql1},"admin","admin");	
		}
    	String sql2 = "select * from testuser.testtable";
        ResultSet result = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertFalse(result.next(), "La tabla debería estar vacía.");
        
        String sql4 = "INSERT INTO testuser.testtable(ID,NAME,AGE) values (1,'test',30);";
        this.executeStatement(new String[] {sql4},"admin","admin");
        
        ResultSet result2 = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertTrue(result2.next(), "La tabla no debería estar vacía.");
        
        ResultSet result3 = this.executeStatement(new String[] {"select * from testuser.testtable where ID = 1"},"admin","admin");
        Assertions.assertTrue(result3.next(), "La tabla no debería estar vacía.");
        
        String sql3 = "drop table testuser.testtable";
        this.executeStatement(new String[] {sql3},"admin","admin");
        
        String sql5 = "drop user testuser";
        this.executeStatement(new String[] {sql5},"admin","admin");
	}

	
	@Test
	@Tag("binary-table-tests")
	@DisplayName("Prueba de INSERT sobre tabla BIN")
	void validateSQL005() throws Exception {
	    String createTable = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='BIN'";
	    this.executeStatement(new String[]{createTable}, "admin", "admin");

	    String insertSql = "INSERT INTO admin.testtable(ID,NAME,AGE) VALUES (1,'Alice',30)";
	    this.executeStatement(new String[]{insertSql}, "admin", "admin");

	    ResultSet result = this.executeStatement(new String[]{"SELECT * FROM admin.testtable WHERE ID=1"}, "admin", "admin");
	    Assertions.assertTrue(result.next(), "Fila con ID=1 no encontrada");
	    Assertions.assertEquals("Alice", result.getString("NAME"));
	    Assertions.assertEquals(30, result.getInt("AGE"));
	    Assertions.assertFalse(result.next(), "No debería haber más de una fila con ID=1");
	    result.close();

	    this.executeStatement(new String[]{"DROP TABLE admin.testtable"}, "admin", "admin");
	}

	@Test
	@Tag("binary-table-tests")
	@DisplayName("Prueba de UPDATE sobre tabla BIN")
	void validateSQL006() throws Exception {
	    String createTable = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='BIN'";
	    this.executeStatement(new String[]{createTable}, "admin", "admin");

	    this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) VALUES (1,'Alice',30)"}, "admin", "admin");

	    String updateSql = "UPDATE admin.testtable SET NAME='Bob', AGE=31 WHERE ID=1";
	    this.executeStatement(new String[]{updateSql}, "admin", "admin");

	    ResultSet result = this.executeStatement(new String[]{"SELECT * FROM admin.testtable WHERE ID=1"}, "admin", "admin");
	    Assertions.assertTrue(result.next(), "Fila con ID=1 no encontrada después del UPDATE");
	    Assertions.assertEquals("Bob", result.getString("NAME"));
	    Assertions.assertEquals(31, result.getInt("AGE"));
	    Assertions.assertFalse(result.next(), "No debería haber más de una fila con ID=1");
	    result.close();

	    this.executeStatement(new String[]{"DROP TABLE admin.testtable"}, "admin", "admin");
	}

	@Test
	@Tag("binary-table-tests")
	@DisplayName("Prueba de DELETE sobre tabla BIN")
	void validateSQL007() throws Exception {
	    String createTable = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='BIN'";
	    this.executeStatement(new String[]{createTable}, "admin", "admin");

	    this.executeStatement(new String[]{
	        "INSERT INTO admin.testtable(ID,NAME,AGE) VALUES (1,'Alice',30)",
	        "INSERT INTO admin.testtable(ID,NAME,AGE) VALUES (2,'Bob',25)"
	    }, "admin", "admin");

	    String deleteSql = "DELETE FROM admin.testtable WHERE ID=1";
	    this.executeStatement(new String[]{deleteSql}, "admin", "admin");

	    ResultSet result1 = this.executeStatement(new String[]{"SELECT * FROM admin.testtable WHERE ID=1"}, "admin", "admin");
	    Assertions.assertFalse(result1.next(), "Fila con ID=1 debería haber sido eliminada");
	    result1.close();

	    ResultSet result2 = this.executeStatement(new String[]{"SELECT * FROM admin.testtable WHERE ID=2"}, "admin", "admin");
	    Assertions.assertTrue(result2.next(), "Fila con ID=2 no debería haber sido eliminada");
	    Assertions.assertEquals("Bob", result2.getString("NAME"));
	    Assertions.assertEquals(25, result2.getInt("AGE"));
	    result2.close();

	    this.executeStatement(new String[]{"DROP TABLE admin.testtable"}, "admin", "admin");
	}

	@Test
	@Tag("profiled-tests")
	@DisplayName("Insert masivo con conteo incremental en tabla BIN")
	void validateSQL008() throws Exception {
	    // Crear usuario
	    String sql0 = "CREATE USER testuser IDENTIFIED BY 'testing'";
	    this.executeStatement(new String[]{sql0}, "admin", "admin");

	    // Conceder permisos
	    String sql02 = "GRANT CREATE ON TESTUSER TO ADMIN";
	    String sql03 = "GRANT SELECT ON TESTUSER TO ADMIN";
	    String sql04 = "GRANT INSERT ON TESTUSER TO ADMIN";
	    String sql05 = "GRANT DROP ON TESTUSER TO ADMIN";
	    this.executeStatement(new String[]{sql02}, "admin", "admin");
	    this.executeStatement(new String[]{sql03}, "admin", "admin");
	    this.executeStatement(new String[]{sql04}, "admin", "admin");
	    this.executeStatement(new String[]{sql05}, "admin", "admin");

	    // Crear tabla HASHMAP
	    String sql1 = "CREATE TABLE testuser.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='BIN'";
	    this.executeStatement(new String[]{sql1}, "admin", "admin");

	    // Insertar 100 registros y validar el conteo después de cada insert
	    for (int i = 1; i <= 100; i++) {
	        String insert = String.format(
	            "INSERT INTO testuser.testtable(ID,NAME,AGE) VALUES (%d,'name%d',%d)", 
	            i, i, 20 + (i % 50)
	        );
	        this.executeStatement(new String[]{insert}, "admin", "admin");

	        String countSql = "SELECT COUNT(*) AS total FROM testuser.testtable";
	        var rs = this.executeStatement(new String[]{countSql}, "admin", "admin");
	        Assertions.assertTrue(rs.next(), "COUNT(*) debe retornar una fila.");
	        int total = rs.getInt("TOTAL");
	        Assertions.assertEquals(i, total, "El conteo de filas no coincide después de insertar el registro " + i);
	    }

	    // Limpieza
	    String sql6 = "DROP TABLE testuser.testtable";
	    this.executeStatement(new String[]{sql6}, "admin", "admin");

	    String sql7 = "DROP USER testuser";
	    this.executeStatement(new String[]{sql7}, "admin", "admin");
	}

	@Test
    @Tag("collection-tests")
    @DisplayName("CREATE INDEX con tabla BIN")
    void validateSQL009() throws Exception {
        String sql1 = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) PI=ID type='BIN'";
        String sql2 = "select * from admin.testtable";
        this.executeStatement(new String[] {sql1},"admin","admin");
        ResultSet result = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertFalse(result.next(), "La tabla debería estar vacía.");
        
        this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (1,'test',31)"},"admin","admin");
        this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (2,'test1',32)"},"admin","admin");
        this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (3,'test',33)"},"admin","admin");
        
        
        this.executeStatement(new String[] {"CREATE INDEX idx_name ON admin.testtable(NAME)"},"admin","admin");
        
        ResultSet result1 = this.executeStatement(new String[] {"select * from admin.testtable where NAME = 'test'"},"admin","admin");
        Assertions.assertTrue(result1.next(), "La tabla no debería estar vacía.");
        String valuen = result1.getString("NAME");
        Assertions.assertEquals("test",valuen);   
        
        
        String sql3 = "drop table admin.testtable";
        this.executeStatement(new String[] {sql3},"admin","admin");
        
        Assertions.assertTrue(true);
    }

}
