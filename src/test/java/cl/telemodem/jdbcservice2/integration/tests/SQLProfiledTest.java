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
public class SQLProfiledTest extends BaseSQLTest {
	

	@Test
    @Tag("profiled-tests")
    @DisplayName("creacion de usuario, se valida GRANT ")
    void validateSQL001() throws Exception {
		String sql0 = "CREATE USER testuser IDENTIFIED BY 'testing'";
    	this.executeStatement(new String[] {sql0},"admin","admin");
    	String sql1 = "CREATE TABLE testuser.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='HASHMAP'";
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
    @Tag("profiled-tests")
    @DisplayName("creacion de usuario, se valida GRANT y REVOKE ")
    void validateSQL002() throws Exception {
		String sql0 = "CREATE USER testuser IDENTIFIED BY 'testing'";
    	this.executeStatement(new String[] {sql0},"admin","admin");
    	String sql1 = "CREATE TABLE testuser.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='HASHMAP'";
    	try {
    		this.executeStatement(new String[] {sql1},"admin","admin");	
		} catch (Exception e) {
			String sql02 = "GRANT CREATE ON TESTUSER TO ADMIN";
			String sql03 = "GRANT SELECT ON TESTUSER TO ADMIN";
			String sql04 = "GRANT INSERT ON TESTUSER TO ADMIN";
			String sql05 = "GRANT DROP ON TESTUSER TO ADMIN";
			String sql06 = "GRANT REVOKE ON TESTUSER TO ADMIN";
			this.executeStatement(new String[] {sql02},"admin","admin");
			this.executeStatement(new String[] {sql03},"admin","admin");
			this.executeStatement(new String[] {sql04},"admin","admin");
			this.executeStatement(new String[] {sql05},"admin","admin");
			this.executeStatement(new String[] {sql06},"admin","admin");
			this.executeStatement(new String[] {sql1},"admin","admin");	
		}
    	String sql2 = "select * from testuser.testtable";
        ResultSet result = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertFalse(result.next(), "La tabla debería estar vacía.");
        
        String sql4 = "INSERT INTO testuser.testtable(ID,NAME,AGE) values (1,'test',30);";
        this.executeStatement(new String[] {sql4},"admin","admin");
        
        ResultSet result2 = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertTrue(result2.next(), "La tabla no debería estar vacía.");
        
        String sqlrv = "REVOKE SELECT ON TESTUSER FROM ADMIN";
        this.executeStatement(new String[] {sqlrv},"admin","admin");
        
        try {
        	ResultSet result3 = this.executeStatement(new String[] {sql2},"admin","admin");
            Assertions.assertFalse(result3.next(), "La tabla no debería estar vacía.");	
		} catch (RuntimeException e) {

		}
        
        
        String sql3 = "drop table testuser.testtable";
        this.executeStatement(new String[] {sql3},"admin","admin");
        
        String sql5 = "drop user testuser";
        this.executeStatement(new String[] {sql5},"admin","admin");
	}
	
	@Test
	@Tag("profiled-tests")
	@DisplayName("Validación de tipos de datos en insert")
	void validateSQL003() throws Exception {
	    // Crear usuario y tabla
	    String sql0 = "CREATE USER testuser IDENTIFIED BY 'testing'";
	    this.executeStatement(new String[]{sql0}, "admin", "admin");

	    String sql02 = "GRANT CREATE ON TESTUSER TO ADMIN";
		String sql03 = "GRANT SELECT ON TESTUSER TO ADMIN";
		String sql04 = "GRANT INSERT ON TESTUSER TO ADMIN";
		String sql05 = "GRANT DROP ON TESTUSER TO ADMIN";
		String sql06 = "GRANT REVOKE ON TESTUSER TO ADMIN";
		this.executeStatement(new String[] {sql02},"admin","admin");
		this.executeStatement(new String[] {sql03},"admin","admin");
		this.executeStatement(new String[] {sql04},"admin","admin");
		this.executeStatement(new String[] {sql05},"admin","admin");
		this.executeStatement(new String[] {sql06},"admin","admin");
	    
	    
	    String sql1 = "CREATE TABLE testuser.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='HASHMAP'";
	    this.executeStatement(new String[]{sql1}, "admin", "admin");

	    // Insert válido: debe funcionar
	    String sql2 = "INSERT INTO testuser.testtable(ID,NAME,AGE) values (1,'test',30)";
	    this.executeStatement(new String[]{sql2}, "admin", "admin");

	    String sql3 = "SELECT * FROM testuser.testtable";
	    var result1 = this.executeStatement(new String[]{sql3}, "admin", "admin");
	    Assertions.assertTrue(result1.next(), "La tabla no debería estar vacía después de insertar valores correctos.");

	    // Insert con tipo inválido: debería lanzar excepción
	    String sql4 = "INSERT INTO testuser.testtable(ID,NAME,AGE) values ('uno','test',30)";
	    try {
	        this.executeStatement(new String[]{sql4}, "admin", "admin");
	        Assertions.fail("Se esperaba una excepción por tipo inválido en la columna ID");
	    } catch (Exception e) {
	        // Esperado
	    }

	    String sql5 = "INSERT INTO testuser.testtable(ID,NAME,AGE) values (2,'test', 'treinta')";
	    try {
	        this.executeStatement(new String[]{sql5}, "admin", "admin");
	        Assertions.fail("Se esperaba una excepción por tipo inválido en la columna AGE");
	    } catch (Exception e) {
	        // Esperado
	    }

	    // Limpieza
	    String sql6 = "DROP TABLE testuser.testtable";
	    this.executeStatement(new String[]{sql6}, "admin", "admin");

	    String sql7 = "DROP USER testuser";
	    this.executeStatement(new String[]{sql7}, "admin", "admin");
	}

	
	
	@Test
	@Tag("profiled-tests")
	@DisplayName("Insert masivo con conteo incremental en tabla HASHMAP")
	void validateSQL004() throws Exception {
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
	    String sql1 = "CREATE TABLE testuser.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='HASHMAP'";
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
	@Tag("profiled-tests")
	@DisplayName("Insert masivo con conteo incremental en tabla COLUMNAR")
	void validateSQL005() throws Exception {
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
	    String sql1 = "CREATE TABLE testuser.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='COLUMNS'";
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
	@Tag("profiled-tests")
	@DisplayName("Insert masivo con conteo incremental en tabla HASH, con columna como AUTO_INCREMENT")
	void validateSQL006() throws Exception {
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
	    String sql1 = "CREATE TABLE testuser.testtable(ID INTEGER AUTO_INCREMENT,NAME VARCHAR(255),AGE INTEGER) type='HASHMAP'";
	    this.executeStatement(new String[]{sql1}, "admin", "admin");

	    // Insertar 100 registros y validar el conteo después de cada insert
	    for (int i = 1; i <= 100; i++) {
	        String insert = String.format(
	            "INSERT INTO testuser.testtable(NAME,AGE) VALUES ('name%d',%d)", 
	             i, 20 + (i % 50)
	        );
	        this.executeStatement(new String[]{insert}, "admin", "admin");

	        String countSql = "SELECT COUNT(*) AS total FROM testuser.testtable";
	        var rs = this.executeStatement(new String[]{countSql}, "admin", "admin");
	        Assertions.assertTrue(rs.next(), "COUNT(*) debe retornar una fila.");
	        int total = rs.getInt("TOTAL");
	        Assertions.assertEquals(i, total, "El conteo de filas no coincide después de insertar el registro " + i);
	    }

	    String scountSql = "SELECT SUM(ID) as Idtotal FROM testuser.testtable";
        var rss = this.executeStatement(new String[]{scountSql}, "admin", "admin");
        Assertions.assertTrue(rss.next(), "COUNT(*) debe retornar una fila.");
        int total = rss.getInt("IDTOTAL");
        Assertions.assertEquals(5050, total, "El autogenerado no coincide después de insertar el registro ");
	    // Limpieza
	    String sql6 = "DROP TABLE testuser.testtable";
	    this.executeStatement(new String[]{sql6}, "admin", "admin");

	    String sql7 = "DROP USER testuser";
	    this.executeStatement(new String[]{sql7}, "admin", "admin");
	}
	@Test
	@Tag("profiled-tests")
	@DisplayName("Insert masivo con conteo incremental en tabla COLUMNS, con columna como AUTO_INCREMENT")
	void validateSQL007() throws Exception {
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
	    String sql1 = "CREATE TABLE testuser.testtable(ID INTEGER AUTO_INCREMENT,NAME VARCHAR(255),AGE INTEGER) type='COLUMNS'";
	    this.executeStatement(new String[]{sql1}, "admin", "admin");

	    // Insertar 100 registros y validar el conteo después de cada insert
	    for (int i = 1; i <= 100; i++) {
	        String insert = String.format(
	            "INSERT INTO testuser.testtable(NAME,AGE) VALUES ('name%d',%d)", 
	             i, 20 + (i % 50)
	        );
	        this.executeStatement(new String[]{insert}, "admin", "admin");

	        String countSql = "SELECT COUNT(*) AS total FROM testuser.testtable";
	        var rs = this.executeStatement(new String[]{countSql}, "admin", "admin");
	        Assertions.assertTrue(rs.next(), "COUNT(*) debe retornar una fila.");
	        int total = rs.getInt("TOTAL");
	        Assertions.assertEquals(i, total, "El conteo de filas no coincide después de insertar el registro " + i);
	    }

	    String scountSql = "SELECT SUM(ID) as Idtotal FROM testuser.testtable";
        var rss = this.executeStatement(new String[]{scountSql}, "admin", "admin");
        Assertions.assertTrue(rss.next(), "COUNT(*) debe retornar una fila.");
        int total = rss.getInt("IDTOTAL");
        Assertions.assertEquals(5050, total, "El autogenerado no coincide después de insertar el registro ");
	    // Limpieza
	    String sql6 = "DROP TABLE testuser.testtable";
	    this.executeStatement(new String[]{sql6}, "admin", "admin");

	    String sql7 = "DROP USER testuser";
	    this.executeStatement(new String[]{sql7}, "admin", "admin");
	}
	@Test
	@Tag("profiled-tests")
	@DisplayName("Insert masivo con conteo incremental en tabla BIN, con columna como AUTO_INCREMENT")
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
	    String sql1 = "CREATE TABLE testuser.testtable(ID INTEGER AUTO_INCREMENT,NAME VARCHAR(255),AGE INTEGER) type='BIN'";
	    this.executeStatement(new String[]{sql1}, "admin", "admin");

	    // Insertar 100 registros y validar el conteo después de cada insert
	    for (int i = 1; i <= 100; i++) {
	        String insert = String.format(
	            "INSERT INTO testuser.testtable(NAME,AGE) VALUES ('name%d',%d)", 
	             i, 20 + (i % 50)
	        );
	        this.executeStatement(new String[]{insert}, "admin", "admin");

	        String countSql = "SELECT COUNT(*) AS total FROM testuser.testtable";
	        var rs = this.executeStatement(new String[]{countSql}, "admin", "admin");
	        Assertions.assertTrue(rs.next(), "COUNT(*) debe retornar una fila.");
	        int total = rs.getInt("TOTAL");
	        Assertions.assertEquals(i, total, "El conteo de filas no coincide después de insertar el registro " + i);
	    }

	    String scountSql = "SELECT SUM(ID) as Idtotal FROM testuser.testtable";
        var rss = this.executeStatement(new String[]{scountSql}, "admin", "admin");
        Assertions.assertTrue(rss.next(), "COUNT(*) debe retornar una fila.");
        int total = rss.getInt("IDTOTAL");
        Assertions.assertEquals(5050, total, "El autogenerado no coincide después de insertar el registro ");
	    // Limpieza
	    String sql6 = "DROP TABLE testuser.testtable";
	    this.executeStatement(new String[]{sql6}, "admin", "admin");

	    String sql7 = "DROP USER testuser";
	    this.executeStatement(new String[]{sql7}, "admin", "admin");
	}
}
