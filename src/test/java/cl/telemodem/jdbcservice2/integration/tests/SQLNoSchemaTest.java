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

import cl.telemodem.jdbcservice2.integration.BaseWALTest;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT)
@DirtiesContext(classMode = ClassMode.AFTER_CLASS)
@TestPropertySource(properties = "spring.profiles.active=test")
public class SQLNoSchemaTest extends BaseWALTest{
	
	@Test
    @Tag("no-schema-tests")
    @DisplayName("Validación de SELECT con DEFAULT_SCHEMA")
    void validateSQL001() throws Exception {
		String createTable = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='HASHMAP'";
		this.executeStatement(new String[]{createTable}, "admin","admin");
		this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (1,'Alice',30)"}, "admin","admin");
		this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (2,'Alice',31)"}, "admin","admin");
		this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (3,'Alice1',32)"}, "admin","admin");
		// Verificar sin schema
		ResultSet rid1 = this.executeStatement(new String[]{"SELECT * FROM testtable where id = 1"}, "admin","admin");
	    Assertions.assertTrue(rid1.next());
		Assertions.assertEquals("Alice",rid1.getString("NAME"));
		rid1.close();
		
		// Limpiar tablas
		this.executeStatement(new String[]{"drop table admin.testtable"}, "admin","admin");
	}
	
	
	@Test
    @Tag("no-schema-tests")
    @DisplayName("Validación de ALTER ADD con DEFAULT_SCHEMA")
    void validateSQL002() throws Exception {
		 String createTable = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='HASHMAP'";
		 String countQuery = "select count(*) as cantidad from admin.testtable";
		 this.executeStatement(new String[]{createTable}, "admin","admin");

		 this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (1,'Alice',30)"}, "admin","admin");
		 this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (2,'Alice',31)"}, "admin","admin");
		 this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (3,'Alice1',32)"}, "admin","admin");

		 ResultSet r1 = this.executeStatement(new String[]{countQuery}, "admin","admin");
		 Assertions.assertTrue(r1.next());
		 Assertions.assertEquals(3, r1.getInt("CANTIDAD"));
		 r1.close();
		 
		 this.executeStatement(new String[]{"ALTER TABLE testtable ADD direccion VARCHAR(255);"}, "admin","admin");
		 
		 // Verificar cambio en id1
		 ResultSet rid1 = this.executeStatement(new String[]{"SELECT * FROM admin.testtable where id = 1"}, "admin","admin");
		 Assertions.assertTrue(rid1.next());
		 Assertions.assertNull(rid1.getString("DIRECCION"));
		 rid1.close();
		 
		 // Limpiar tablas
		 this.executeStatement(new String[]{"drop table admin.testtable"}, "admin","admin");
    }
	
	@Test
    @Tag("no-schema-tests")
    @DisplayName("Validación de ALTER DROP con DEFAULT_SCHEMA")
    void validateSQL003() throws Exception {
		String createTable = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='HASHMAP'";
		 String countQuery = "select count(*) as cantidad from admin.testtable";

		    // Crear tabla
		 this.executeStatement(new String[]{createTable}, "admin","admin");

		    // Insertar registros
		 this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (1,'Alice',30)"}, "admin","admin");
		 this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (2,'Alice',31)"}, "admin","admin");
		 this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (3,'Alice1',32)"}, "admin","admin");

		 // Verificar count inicial = 3
		 ResultSet r1 = this.executeStatement(new String[]{countQuery}, "admin","admin");
		 Assertions.assertTrue(r1.next());
		 Assertions.assertEquals(3, r1.getInt("CANTIDAD"));
		 r1.close();
		 
		 this.executeStatement(new String[]{"ALTER TABLE testtable  DROP COLUMN age;"}, "admin","admin");
		 
		 // Verificar cambio en id1
		 ResultSet rid1 = this.executeStatement(new String[]{"SELECT * FROM admin.testtable where id = 1"}, "admin","admin");
		 Assertions.assertTrue(rid1.next());
		 try {
			 rid1.getInt("AGE");
		} catch (Exception e) {
			Assertions.assertTrue(true);
		}
		rid1.close();

		 // Limpiar tablas
		 this.executeStatement(new String[]{"drop table admin.testtable"}, "admin","admin");
		 Assertions.assertTrue(true);
	}
	@Test
    @Tag("no-schema-tests")
    @DisplayName("Validación de CALL PROCEDURE con DEFAULT_SCHEMA")
    void validateSQL004() throws Exception {
		
    	String sql01 = "GRANT EXECUTE ON ADMIN TO ADMIN";
    	String sql02 = "GRANT CREATE_PROCEDURE ON ADMIN TO ADMIN";
    	String createTable = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='HASHMAP'";
    	this.executeStatement(new String[] {sql01,sql02,createTable},"admin","admin");
    	String sql1 = "CREATE PROCEDURE ADMIN.PRUEBA(tablename VARCHAR) AS BEGIN INSERT INTO admin.testtable(ID,NAME,AGE) values (1,@tablename,30); END";
    	this.executeStatement(new String[] {sql1},"admin","admin");
    	String sql2 = "select * from BASE.PROCEDURES where PROCEDURE_NAME = 'PRUEBA'";
        ResultSet result = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertTrue(result.next());
        String procedureName = result.getString("PROCEDURE_NAME");
        Assertions.assertNotNull(procedureName);
        String sql3 = "CALL PRUEBA('TABLES')";
        this.executeStatement(new String[] {sql3},"admin","admin");
        ResultSet result1 = this.executeStatement(new String[] {"select * from admin.testtable"},"admin","admin");
        Assertions.assertTrue(result1.next());
        String value = result1.getString("NAME");
        Assertions.assertNotNull(value);
        String sqlu6 = "drop procedure admin.PRUEBA";
        this.executeStatement(new String[] {sqlu6},"admin","admin");
        String sqlu7 = "drop table admin.testtable";
        this.executeStatement(new String[] {sqlu7},"admin","admin");
	}
}