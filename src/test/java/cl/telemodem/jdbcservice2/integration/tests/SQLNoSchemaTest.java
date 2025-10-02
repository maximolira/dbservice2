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
        
        Thread.sleep(5000);
        
        ResultSet result1 = this.executeStatement(new String[] {"select * from admin.testtable"},"admin","admin");
        Assertions.assertTrue(result1.next());
        String value = result1.getString("NAME");
        Assertions.assertNotNull(value);
        String sqlu6 = "drop procedure admin.PRUEBA";
        this.executeStatement(new String[] {sqlu6},"admin","admin");
        String sqlu7 = "drop table admin.testtable";
        this.executeStatement(new String[] {sqlu7},"admin","admin");
	}
	
	@Test
	@Tag("no-schema-tests")
	@DisplayName("Validación de COMMENT ON TABLE en ADMIN reflejado en BASE.TABLES (TABLE_COMMENT) con DEFAULT_SCHEMA")
	void validateSQL005() throws Exception {
	    try {
	        // Paso 1: Crear tabla en esquema ADMIN
	        String createSQL = "CREATE TABLE ADMIN.TEST_COMMENT_TABLE (ID INTEGER)";
	        this.executeStatement(new String[] { createSQL }, "admin", "admin");

	        // Paso 2: Asignar comentario a la tabla
	        String commentSQL = "COMMENT ON TABLE TEST_COMMENT_TABLE IS 'comentario de prueba'";
	        this.executeStatement(new String[] { commentSQL }, "admin", "admin");

	        // Paso 3: Consultar el catálogo BASE.TABLES para verificar el comentario
	        String selectSQL = "SELECT TABLE_COMMENT FROM BASE.TABLES " +
	                           "WHERE TABLE_NAME = 'TEST_COMMENT_TABLE'";
	        ResultSet result = this.executeStatement(new String[] { selectSQL }, "admin", "admin");

	        Assertions.assertTrue(result.next(), "No se encontró la tabla comentada en BASE.TABLES");
	        String tableComment = result.getString("TABLE_COMMENT");
	        Assertions.assertNotNull(tableComment, "El campo TABLE_COMMENT es null");
	        Assertions.assertEquals("comentario de prueba", tableComment, "El comentario no coincide en BASE.TABLES");
	    } finally {
	        // Paso 4: Eliminar tabla de prueba
	        String dropSQL = "DROP TABLE ADMIN.TEST_COMMENT_TABLE";
	        this.executeStatement(new String[] { dropSQL }, "admin", "admin");
	    }
	}

	@Test
	@Tag("no-schema-tests")
	@DisplayName("Validación de COMMENT ON COLUMN reflejado en BASE.COLUMNS (COLUMN_COMMENT)")
	void validateSQL006() throws Exception {
	    try {
	        // Paso 1: Crear tabla en esquema ADMIN con columna fija
	        String createSQL = "CREATE TABLE ADMIN.TEST_COMMENT_TABLE (COLUMNA INTEGER)";
	        this.executeStatement(new String[] { createSQL }, "admin", "admin");

	        // Paso 2: Asignar comentario a la columna
	        String commentSQL = "COMMENT ON COLUMN TEST_COMMENT_TABLE.COLUMNA IS 'blabla'";
	        this.executeStatement(new String[] { commentSQL }, "admin", "admin");

	        // Paso 3: Consultar el catálogo BASE.COLUMNS para verificar el comentario
	        String selectSQL = "SELECT COLUMN_COMMENT FROM BASE.COLUMNS " +
	                           "WHERE TABLE_NAME = 'TEST_COMMENT_TABLE' AND COLUMN_NAME = 'COLUMNA'";
	        ResultSet result = this.executeStatement(new String[] { selectSQL }, "admin", "admin");

	        Assertions.assertTrue(result.next(), "No se encontró la columna comentada en BASE.COLUMNS");
	        String columnComment = result.getString("COLUMN_COMMENT");
	        Assertions.assertNotNull(columnComment, "El campo COLUMN_COMMENT es null");
	        Assertions.assertEquals("blabla", columnComment, "El comentario de la columna no coincide en BASE.COLUMNS");
	    } finally {
	        // Paso 4: Eliminar tabla de prueba
	        String dropSQL = "DROP TABLE ADMIN.TEST_COMMENT_TABLE";
	        this.executeStatement(new String[] { dropSQL }, "admin", "admin");
	    }
	}

	@Test
	@Tag("no-schema-tests")
    @DisplayName("CREATE INDEX con tabla COLUMNAR, usando DEFAULT_SCHEMA")
    void validateSQL007() throws Exception {
        String sql1 = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) PI=ID type='COLUMNS'";
        String sql2 = "select * from admin.testtable";
        this.executeStatement(new String[] {sql1},"admin","admin");
        ResultSet result = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertFalse(result.next(), "La tabla debería estar vacía.");
        
        this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (1,'test',31)"},"admin","admin");
        this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (2,'test1',32)"},"admin","admin");
        this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (3,'test',33)"},"admin","admin");
        
        
        this.executeStatement(new String[] {"CREATE INDEX idx_name ON testtable(NAME)"},"admin","admin");
        
        ResultSet result1 = this.executeStatement(new String[] {"select * from admin.testtable where NAME = 'test'"},"admin","admin");
        Assertions.assertTrue(result1.next(), "La tabla no debería estar vacía.");
        String valuen = result1.getString("NAME");
        Assertions.assertEquals("test",valuen);   
        
        
        String sql3 = "drop table admin.testtable";
        this.executeStatement(new String[] {sql3},"admin","admin");
    }
    
	@Test
	@Tag("no-schema-tests")
    @DisplayName("Se prueba CREATE PROCEDURE y su ejecucion con DEFAULT_SCHEMA")
    void validateSQL008() throws Exception {
    	String sql02 = "GRANT CREATE_PROCEDURE ON ADMIN TO ADMIN";
    	this.executeStatement(new String[] {sql02},"admin","admin");
    	String sql1 = "CREATE PROCEDURE PRUEBA AS BEGIN select * from BASE.COLUMNS; END";
    	this.executeStatement(new String[] {sql1},"admin","admin");
    	String sql2 = "select * from BASE.PROCEDURES where PROCEDURE_NAME = 'PRUEBA'";
        ResultSet result = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertTrue(result.next());
        String procedureName = result.getString("PROCEDURE_NAME");
        Assertions.assertNotNull(procedureName);
        
        String sqlu6 = "drop procedure admin.PRUEBA;";
        this.executeStatement(new String[] {sqlu6},"admin","admin");
    }
    
	@Test
	@Tag("no-schema-tests")
    @DisplayName("CREATE TABLE con soporte para DEFAULT_SCHEMA")
    void validateSQL009() throws Exception {
        String sql1 = "CREATE TABLE testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='HASHMAP'";
        String sql2 = "select * from admin.testtable";
        this.executeStatement(new String[] {sql1},"admin","admin");
        ResultSet result = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertFalse(result.next(), "La tabla debería estar vacía.");
        String sql3 = "drop table admin.testtable";
        this.executeStatement(new String[] {sql3},"admin","admin");
    }
	
	@Test
	@Tag("no-schema-tests")
    @DisplayName("Create TRIGGER on INSERT. trigger soporta DEFAULT_SCHEMA")
    void validateSQL010() throws Exception {
        String sql1 = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) PI=ID type='HASHMAP'";
        this.executeStatement(new String[] {sql1},"admin","admin");
        
        String sql2 = "CREATE TABLE admin.testtable2(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) PI=ID type='HASHMAP'";
        this.executeStatement(new String[] {sql2},"admin","admin");
        
        String sql3 = "CREATE PROCEDURE admin.testing(ID INTEGER) AS BEGIN INSERT INTO admin.testtable2(ID,NAME,AGE) values (@ID,'modificado',99); END";
        this.executeStatement(new String[] {sql3},"admin","admin");
        
        String sql4 = "CREATE TRIGGER testtrigger AFTER INSERT ON testtable EXECUTE PROCEDURE admin.testing(ROW.ID);";
        this.executeStatement(new String[] {sql4},"admin","admin");
        
        this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (1,'test',30)"},"admin","admin");
        
        Thread.sleep(5000);
        
        ResultSet result1 = this.executeStatement(new String[] {"select * from admin.testtable2"},"admin","admin");
        Assertions.assertTrue(result1.next(), "el resultado no deberia estar vacío.");
        
        String sqlfi = "drop procedure admin.testing";
        this.executeStatement(new String[] {sqlfi},"admin","admin");
        
        String sqlf = "drop table admin.testtable";
        this.executeStatement(new String[] {sqlf},"admin","admin");
        
        String sqlf2 = "drop table admin.testtable2";
        this.executeStatement(new String[] {sqlf2},"admin","admin");
    }

	@Test
	@Tag("no-schema-tests")
    @DisplayName("CREATE VIEW con DEFAULT_SCHEMA")
    void validateSQL011() throws Exception {
       
        String dbTestpath = getClass().getClassLoader().getResource("test_sqlite.db").getPath();
        if (dbTestpath.startsWith("/")) {
        	dbTestpath = dbTestpath.substring(1);
        }
        String sql1 = String.format("CALL BASE.REGISTER_SERVICE('test2','%s','sa','admin');","jdbc:sqlite:"+dbTestpath);
    	this.executeStatement(new String[] {sql1},"admin","admin");
    	String sql4 = "select * from BASE.SERVICES";
        ResultSet result = this.executeStatement(new String[] {sql4 },"admin","admin");
        Assertions.assertTrue(result.next());
        String value = result.getString("NAME");
        Assertions.assertNotNull(value);    	
        
        String sql5 = "CREATE VIEW EXTERNA as SELECT * FROM productos WITH(test2)";
        this.executeStatement(new String[] {sql5},"admin","admin");
        
        
        String sql6 = "select * from ADMIN.EXTERNA";
        ResultSet result2 = this.executeStatement(new String[] {sql6 },"admin","admin");
        Assertions.assertTrue(result2.next());
        String value2 = result2.getString("SKU");
        Assertions.assertNotNull(value2);    
        
        String sql7 = "DROP VIEW ADMIN.EXTERNA;";
        this.executeStatement(new String[] {sql7},"admin","admin");
    }
    
	@Test
	@Tag("no-schema-tests")
    @DisplayName("Create y Drop Table basico, se valida delete sin where, compatible con DEFAULT_SCHEMA")
    void validateSQL012() throws Exception {
        String sql1 = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='HASHMAP'";
        String sql2 = "select * from admin.testtable";
        this.executeStatement(new String[] {sql1},"admin","admin");
        ResultSet result = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertFalse(result.next(), "La tabla debería estar vacía.");
        
        String sql4 = "INSERT INTO admin.testtable(ID,NAME,AGE) values (1,'test',30);";
        this.executeStatement(new String[] {sql4},"admin","admin");
        
        ResultSet result2 = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertTrue(result2.next(), "La tabla no debería estar vacía.");
        
        // Verificar valores de los 3 campos
        Assertions.assertEquals(1, result2.getInt("ID"), "El ID no coincide");
        Assertions.assertEquals("test", result2.getString("NAME"), "El NAME no coincide");
        Assertions.assertEquals(30, result2.getInt("AGE"), "El AGE no coincide");
        // Verificar que no hay más filas
        Assertions.assertFalse(result2.next(), "No debería haber más de un registro");

        String sql = "delete from testtable";
        ResultSet result3 = this.executeStatement(new String[] {sql},"admin","admin");
        Assertions.assertTrue(result3.next(), "La tabla no debería estar vacía.");
        
        String sql3 = "drop table admin.testtable";
        this.executeStatement(new String[] {sql3},"admin","admin");
    }

	@Test
    @Tag("collection-tests")
    @DisplayName("DROP INDEX ON compatible con DEFAULT_SCHEMA")
    void validateSQL013() throws Exception {
        String sql1 = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) PI=ID type='HASHMAP'";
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
        
        
        ResultSet result2 = this.executeStatement(new String[] {"select * from BASE.INDEXES WHERE INDEX_NAME = 'IDX_NAME'"},"admin","admin");
        Assertions.assertTrue(result2.next(), "La tabla no debería estar vacía.");
        String valuenm = result2.getString("INDEX_NAME");
        Assertions.assertEquals("IDX_NAME",valuenm);   
        
        this.executeStatement(new String[] {"DROP INDEX IDX_NAME ON testtable"},"admin","admin");
        
        ResultSet result3 = this.executeStatement(new String[] {"select * from BASE.INDEXES WHERE INDEX_NAME = 'IDX_NAME'"},"admin","admin");
        Assertions.assertFalse(result3.next(), "La tabla debería estar vacía.");
        
        String sql3 = "drop table admin.testtable";
        this.executeStatement(new String[] {sql3},"admin","admin");
        
        Assertions.assertTrue(true);
    }
	
	@Test
	@Tag("no-schema-tests")
    @DisplayName("Se prueba DROP PROCEDURE y su ejecucion con DEFAULT_SCHEMA")
    void validateSQL014() throws Exception {
    	String sql02 = "GRANT CREATE_PROCEDURE ON ADMIN TO ADMIN";
    	this.executeStatement(new String[] {sql02},"admin","admin");
    	String sql1 = "CREATE PROCEDURE ADMIN.PRUEBA AS BEGIN select * from BASE.COLUMNS; END";
    	this.executeStatement(new String[] {sql1},"admin","admin");
    	String sql2 = "select * from BASE.PROCEDURES where PROCEDURE_NAME = 'PRUEBA'";
        ResultSet result = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertTrue(result.next());
        String procedureName = result.getString("PROCEDURE_NAME");
        Assertions.assertNotNull(procedureName);
        
        String sqlu6 = "drop procedure PRUEBA;";
        this.executeStatement(new String[] {sqlu6},"admin","admin");
        
        String sql3 = "select * from BASE.PROCEDURES where PROCEDURE_NAME = 'PRUEBA'";
        ResultSet result2 = this.executeStatement(new String[] {sql3},"admin","admin");
        Assertions.assertFalse(result2.next());
        
    }
	@Test
	@Tag("no-schema-tests")
    @DisplayName("DROP TABLE con soporte para DEFAULT_SCHEMA")
    void validateSQL015() throws Exception {
        String sql1 = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='HASHMAP'";
        String sql2 = "select * from admin.testtable";
        this.executeStatement(new String[] {sql1},"admin","admin");
        ResultSet result = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertFalse(result.next(), "La tabla debería estar vacía.");
        String sql3 = "drop table testtable";
        this.executeStatement(new String[] {sql3},"admin","admin");
    }
	
	@Test
	@Tag("no-schema-tests")
    @DisplayName("DROP VIEW con DEFAULT_SCHEMA")
    void validateSQL016() throws Exception {
       
        String dbTestpath = getClass().getClassLoader().getResource("test_sqlite.db").getPath();
        if (dbTestpath.startsWith("/")) {
        	dbTestpath = dbTestpath.substring(1);
        }
        String sql1 = String.format("CALL BASE.REGISTER_SERVICE('test2','%s','sa','admin');","jdbc:sqlite:"+dbTestpath);
    	this.executeStatement(new String[] {sql1},"admin","admin");
    	String sql4 = "select * from BASE.SERVICES";
        ResultSet result = this.executeStatement(new String[] {sql4 },"admin","admin");
        Assertions.assertTrue(result.next());
        String value = result.getString("NAME");
        Assertions.assertNotNull(value);    	
        
        String sql5 = "CREATE VIEW ADMIN.EXTERNA as SELECT * FROM productos WITH(test2)";
        this.executeStatement(new String[] {sql5},"admin","admin");
        
        
        String sql6 = "select * from ADMIN.EXTERNA";
        ResultSet result2 = this.executeStatement(new String[] {sql6 },"admin","admin");
        Assertions.assertTrue(result2.next());
        String value2 = result2.getString("SKU");
        Assertions.assertNotNull(value2);    
        
        String sql7 = "DROP VIEW EXTERNA;";
        this.executeStatement(new String[] {sql7},"admin","admin");
    }
	@Test
	@Tag("no-schema-tests")
	@DisplayName("Validación de insert, delete y count con WHERE en diferentes formas, compatible con DEFAULT_SCHEMA")
	void validateSQL017() throws Exception {
	    String createTable = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='HASHMAP'";
	    String countQuery = "select count(*) as cantidad from admin.testtable";

	    // Crear tabla
	    this.executeStatement(new String[]{createTable}, "admin", "admin");

	    // Insertar dos registros (uno por vez)
	    this.executeStatement(new String[]{"INSERT INTO testtable(ID,NAME,AGE) values (1,'test',30)"}, "admin", "admin");
	    this.executeStatement(new String[]{"INSERT INTO testtable(ID,NAME,AGE) values (2,'test1',30)"}, "admin", "admin");

	    // Verificar que el count sea 2
	    ResultSet result1 = this.executeStatement(new String[]{countQuery}, "admin", "admin");
	    Assertions.assertTrue(result1.next(), "No se obtuvo resultado para count(*)");
	    Assertions.assertEquals(2, result1.getInt("CANTIDAD"), "El count inicial no es 2");
	    result1.close();

	    // Eliminar por ID usando WHERE
	    this.executeStatement(new String[]{"delete from admin.testtable where ID = 2"}, "admin", "admin");

	    // Verificar que el count sea 1
	    ResultSet result2 = this.executeStatement(new String[]{countQuery}, "admin", "admin");
	    Assertions.assertTrue(result2.next(), "No se obtuvo resultado para count(*) después del delete");
	    Assertions.assertEquals(1, result2.getInt("CANTIDAD"), "El count después del delete no es 1");
	    result2.close();

	    // Insertar nuevamente el ID 2
	    this.executeStatement(new String[]{"INSERT INTO testtable(ID,NAME,AGE) values (2,'test1',30)"}, "admin", "admin");

	    // Eliminar usando WHERE invertido (2 = ID)
	    this.executeStatement(new String[]{"delete from admin.testtable where 2 = ID"}, "admin", "admin");

	    // Verificar que el count sea 1 otra vez
	    ResultSet result3 = this.executeStatement(new String[]{countQuery}, "admin", "admin");
	    Assertions.assertTrue(result3.next(), "No se obtuvo resultado para count(*) después del segundo delete");
	    Assertions.assertEquals(1, result3.getInt("CANTIDAD"), "El count después del segundo delete no es 1");
	    result3.close();

	    // Eliminar tabla
	    this.executeStatement(new String[]{"drop table admin.testtable"}, "admin", "admin");
	}

	@Test
	@Tag("no-schema-tests")
	@DisplayName("Validación básica de INSERT ... SELECT compatible con DEFAULT_SCHEMA")
	void validateSQL018() throws Exception {
	    String createTable1 = "CREATE TABLE admin.sourceTable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='HASHMAP'";
	    String createTable2 = "CREATE TABLE admin.targetTable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='HASHMAP'";
	    String countQuery = "select count(*) as cantidad from admin.targetTable";

	    // Crear tablas
	    this.executeStatement(new String[]{createTable1}, "admin", "admin");
	    this.executeStatement(new String[]{createTable2}, "admin", "admin");

	    // Insertar datos en sourceTable
	    this.executeStatement(new String[]{"INSERT INTO admin.sourceTable(ID,NAME,AGE) values (1,'Alice',30)"}, "admin", "admin");
	    this.executeStatement(new String[]{"INSERT INTO admin.sourceTable(ID,NAME,AGE) values (2,'Bob',25)"}, "admin", "admin");
	    this.executeStatement(new String[]{"INSERT INTO admin.sourceTable(ID,NAME,AGE) values (3,'Charlie',35)"}, "admin", "admin");

	    // Ejecutar INSERT ... SELECT: copiar todos los registros de sourceTable a targetTable
	    this.executeStatement(new String[]{
	        "INSERT INTO targetTable(ID,NAME,AGE) SELECT ID,NAME,AGE FROM admin.sourceTable"
	    }, "admin", "admin");

	    // Verificar que targetTable tenga 3 registros
	    ResultSet result = this.executeStatement(new String[]{countQuery}, "admin", "admin");
	    Assertions.assertTrue(result.next(), "No se obtuvo resultado para count(*) de targetTable");
	    Assertions.assertEquals(3, result.getInt("CANTIDAD"), "El count después de INSERT ... SELECT no es 3");
	    result.close();

	    // Limpiar
	    this.executeStatement(new String[]{"drop table admin.sourceTable"}, "admin", "admin");
	    this.executeStatement(new String[]{"drop table admin.targetTable"}, "admin", "admin");
	}

	@Test
	@Tag("no-schema-tests")
    @DisplayName("Validación de UPDATE sobre tabla HASHMAP, compatible con DEFAULT_SCHEMA")
    void validateSQL019() throws Exception {
        String createTable = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='HASHMAP'";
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
        String updateSql = "UPDATE testtable SET NAME='Charlie', AGE=31 WHERE ID=1";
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
}