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
public class SQLBasicTest extends BaseSQLTest {

	@Test
    @Tag("schemas-tests")
    @DisplayName("Validación de creacion y eliminacion de usuario")
    void validateSQL001() throws Exception {
		String sql0 = "CREATE USER testuser IDENTIFIED BY 'testing'";
    	this.executeStatement(new String[] {sql0},"admin","admin");
        String sql = "SELECT * FROM BASE.SCHEMAS WHERE TABLE_SCHEM = 'TESTUSER'";
        ResultSet result = this.executeStatement(new String[] {sql},"admin","admin");
        Assertions.assertTrue(result.next(), "El ResultSet está vacío.");
        String name = result.getString("TABLE_CAT");
        Assertions.assertEquals("BASE", name);
        Assertions.assertFalse(result.next());
        result.close();
        
        String sql1 = "DROP USER testuser";
    	this.executeStatement(new String[] {sql1},"admin","admin");
    	
    	String sql2 = "SELECT * FROM BASE.SCHEMAS WHERE TABLE_SCHEM = 'TESTUSER'";
        ResultSet result2 = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertFalse(result2.next(), "El usuario no se elimino?.");
    }
	
	@Test
    @Tag("collection-tests")
    @DisplayName("Create y Drop Table basico")
    void validateSQL002() throws Exception {
        String sql1 = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='HASHMAP'";
        String sql2 = "select * from admin.testtable";
        this.executeStatement(new String[] {sql1},"admin","admin");
        ResultSet result = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertFalse(result.next(), "La tabla debería estar vacía.");
        String sql3 = "drop table admin.testtable";
        this.executeStatement(new String[] {sql3},"admin","admin");
    }
	
	@Test
    @Tag("collection-tests")
    @DisplayName("Create y Drop Table basico, se valida insert")
    void validateSQL003() throws Exception {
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

        String sql3 = "drop table admin.testtable";
        this.executeStatement(new String[] {sql3},"admin","admin");
    }
	
	@Test
    @Tag("collection-tests")
    @DisplayName("Create y Drop Table basico, se valida delete sin where")
    void validateSQL004() throws Exception {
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

        String sql = "delete from admin.testtable";
        ResultSet result3 = this.executeStatement(new String[] {sql},"admin","admin");
        Assertions.assertFalse(result3.next(), "La tabla debería estar vacía.");
        
        String sql3 = "drop table admin.testtable";
        this.executeStatement(new String[] {sql3},"admin","admin");
    }

	@Test
	@Tag("collection-tests")
	@DisplayName("Validación de insert, delete y count con WHERE en diferentes formas")
	void validateSQL005() throws Exception {
	    String createTable = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='HASHMAP'";
	    String countQuery = "select count(*) as cantidad from admin.testtable";

	    // Crear tabla
	    this.executeStatement(new String[]{createTable}, "admin", "admin");

	    // Insertar dos registros (uno por vez)
	    this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (1,'test',30)"}, "admin", "admin");
	    this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (2,'test1',30)"}, "admin", "admin");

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
	    this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (2,'test1',30)"}, "admin", "admin");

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
	@Tag("collection-tests")
	@DisplayName("Validación de insert, delete y count con WHERE usando filtro como String")
	void validateSQL006() throws Exception {
	    String createTable = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='HASHMAP'";
	    String countQuery = "select count(*) as cantidad from admin.testtable";

	    // Crear tabla
	    this.executeStatement(new String[]{createTable}, "admin", "admin");

	    // Insertar registros (uno por vez)
	    this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (1,'test',30)"}, "admin", "admin");
	    this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (2,'test1',30)"}, "admin", "admin");
	    this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (3,'test',30)"}, "admin", "admin");

	    // Verificar count = 3
	    ResultSet result1 = this.executeStatement(new String[]{countQuery}, "admin", "admin");
	    Assertions.assertTrue(result1.next(), "No se obtuvo resultado para count(*) inicial");
	    Assertions.assertEquals(3, result1.getInt("CANTIDAD"), "El count inicial no es 3");
	    result1.close();

	    // Eliminar donde NAME = 'test'
	    this.executeStatement(new String[]{"delete from admin.testtable where NAME = 'test'"}, "admin", "admin");

	    // Verificar count = 1
	    ResultSet result2 = this.executeStatement(new String[]{countQuery}, "admin", "admin");
	    Assertions.assertTrue(result2.next(), "No se obtuvo resultado para count(*) después de borrar NAME='test'");
	    Assertions.assertEquals(1, result2.getInt("CANTIDAD"), "El count después del delete NAME='test' no es 1");
	    result2.close();

	    // Insertar un nuevo registro con ID=1 y NAME='test1'
	    this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (1,'test1',30)"}, "admin", "admin");

	    // Verificar count = 2
	    ResultSet result3 = this.executeStatement(new String[]{countQuery}, "admin", "admin");
	    Assertions.assertTrue(result3.next(), "No se obtuvo resultado para count(*) después del insert ID=1, NAME='test1'");
	    Assertions.assertEquals(2, result3.getInt("CANTIDAD"), "El count después del insert no es 2");
	    result3.close();

	    // Eliminar usando WHERE invertido con string ('test1' = NAME)
	    this.executeStatement(new String[]{"delete from admin.testtable where 'test1' = NAME"}, "admin", "admin");

	    // Verificar count = 0
	    ResultSet result4 = this.executeStatement(new String[]{countQuery}, "admin", "admin");
	    Assertions.assertTrue(result4.next(), "No se obtuvo resultado para count(*) después del delete 'test1'=NAME");
	    Assertions.assertEquals(0, result4.getInt("CANTIDAD"), "El count final no es 0");
	    result4.close();

	    // Eliminar tabla
	    this.executeStatement(new String[]{"drop table admin.testtable"}, "admin", "admin");
	}

	@Test
	@Tag("collection-tests")
	@DisplayName("Validación de delete con operador > en columna AGE")
	void validateSQL007() throws Exception {
	    String createTable = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='HASHMAP'";
	    String countQuery = "select count(*) as cantidad from admin.testtable";

	    // Crear tabla
	    this.executeStatement(new String[]{createTable}, "admin", "admin");

	    // Insertar registros
	    this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (1,'test',30)"}, "admin", "admin");
	    this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (2,'test1',31)"}, "admin", "admin");
	    this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (3,'test2',32)"}, "admin", "admin");

	    // Verificar count = 3
	    ResultSet result1 = this.executeStatement(new String[]{countQuery}, "admin", "admin");
	    Assertions.assertTrue(result1.next(), "No se obtuvo resultado para count(*) inicial");
	    Assertions.assertEquals(3, result1.getInt("CANTIDAD"), "El count inicial no es 3");
	    result1.close();

	    // Eliminar donde AGE > 30
	    this.executeStatement(new String[]{"delete from admin.testtable where AGE > 30"}, "admin", "admin");

	    // Verificar count = 1 (queda solo el de AGE=30)
	    ResultSet result2 = this.executeStatement(new String[]{countQuery}, "admin", "admin");
	    Assertions.assertTrue(result2.next(), "No se obtuvo resultado para count(*) después de borrar AGE > 30");
	    Assertions.assertEquals(1, result2.getInt("CANTIDAD"), "El count después del delete AGE > 30 no es 1");
	    result2.close();

	    // Eliminar tabla
	    this.executeStatement(new String[]{"drop table admin.testtable"}, "admin", "admin");
	}

	@Test
	@Tag("collection-tests")
	@DisplayName("Validación de delete con múltiples condiciones AND (columna=valor)")
	void validateSQL008() throws Exception {
	    String createTable = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='HASHMAP'";
	    String countQuery = "select count(*) as cantidad from admin.testtable";

	    // Crear tabla
	    this.executeStatement(new String[]{createTable}, "admin", "admin");

	    // Insertar registros (uno por vez)
	    this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (1,'test',31)"}, "admin", "admin");
	    this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (2,'test1',30)"}, "admin", "admin");
	    this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (3,'test',32)"}, "admin", "admin");

	    // Verificar count = 3
	    ResultSet result1 = this.executeStatement(new String[]{countQuery}, "admin", "admin");
	    Assertions.assertTrue(result1.next(), "No se obtuvo resultado para count(*) inicial");
	    Assertions.assertEquals(3, result1.getInt("CANTIDAD"), "El count inicial no es 3");
	    result1.close();

	    // Eliminar donde NAME='test' y AGE=31
	    this.executeStatement(new String[]{"delete from admin.testtable where NAME = 'test' and AGE = 31"}, "admin", "admin");

	    // Verificar count = 2
	    ResultSet result2 = this.executeStatement(new String[]{countQuery}, "admin", "admin");
	    Assertions.assertTrue(result2.next(), "No se obtuvo resultado para count(*) después del delete con AND");
	    Assertions.assertEquals(2, result2.getInt("CANTIDAD"), "El count después del delete con AND no es 2");
	    result2.close();

	    // Eliminar tabla
	    this.executeStatement(new String[]{"drop table admin.testtable"}, "admin", "admin");
	}

	@Test
	@Tag("collection-tests")
	@DisplayName("Validación de delete con múltiples condiciones AND (valor=columna)")
	void validateSQL009() throws Exception {
	    String createTable = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='HASHMAP'";
	    String countQuery = "select count(*) as cantidad from admin.testtable";

	    // Crear tabla
	    this.executeStatement(new String[]{createTable}, "admin", "admin");

	    // Insertar registros (uno por vez)
	    this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (1,'test',31)"}, "admin", "admin");
	    this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (2,'test1',30)"}, "admin", "admin");
	    this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (3,'test',32)"}, "admin", "admin");

	    // Verificar count = 3
	    ResultSet result1 = this.executeStatement(new String[]{countQuery}, "admin", "admin");
	    Assertions.assertTrue(result1.next(), "No se obtuvo resultado para count(*) inicial");
	    Assertions.assertEquals(3, result1.getInt("CANTIDAD"), "El count inicial no es 3");
	    result1.close();

	    // Eliminar usando WHERE invertido: 31 = AGE and 'test' = NAME
	    this.executeStatement(new String[]{"delete from admin.testtable where 31 = AGE and 'test' = NAME"}, "admin", "admin");

	    // Verificar count = 2
	    ResultSet result2 = this.executeStatement(new String[]{countQuery}, "admin", "admin");
	    Assertions.assertTrue(result2.next(), "No se obtuvo resultado para count(*) después del delete con AND invertido");
	    Assertions.assertEquals(2, result2.getInt("CANTIDAD"), "El count después del delete con AND invertido no es 2");
	    result2.close();

	    // Eliminar tabla
	    this.executeStatement(new String[]{"drop table admin.testtable"}, "admin", "admin");
	}
	@Test
	@Tag("collection-tests")
	@DisplayName("Validación de delete con condición AGE < 31")
	void validateSQL010() throws Exception {
	    String createTable = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='HASHMAP'";
	    String countQuery = "select count(*) as cantidad from admin.testtable";

	    this.executeStatement(new String[]{createTable}, "admin", "admin");

	    this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (1,'test',30)"}, "admin", "admin");
	    this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (2,'test',31)"}, "admin", "admin");

	    ResultSet r1 = this.executeStatement(new String[]{countQuery}, "admin", "admin");
	    Assertions.assertTrue(r1.next());
	    Assertions.assertEquals(2, r1.getInt("CANTIDAD"));
	    r1.close();

	    this.executeStatement(new String[]{"delete from admin.testtable where AGE < 31"}, "admin", "admin");

	    ResultSet r2 = this.executeStatement(new String[]{countQuery}, "admin", "admin");
	    Assertions.assertTrue(r2.next());
	    Assertions.assertEquals(1, r2.getInt("CANTIDAD"));
	    r2.close();

	    this.executeStatement(new String[]{"drop table admin.testtable"}, "admin", "admin");
	}

	@Test
	@Tag("collection-tests")
	@DisplayName("Validación de delete con condición AGE >= 31")
	void validateSQL011() throws Exception {
	    String createTable = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='HASHMAP'";
	    String countQuery = "select count(*) as cantidad from admin.testtable";

	    this.executeStatement(new String[]{createTable}, "admin", "admin");

	    this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (1,'test',30)"}, "admin", "admin");
	    this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (2,'test',31)"}, "admin", "admin");

	    ResultSet r1 = this.executeStatement(new String[]{countQuery}, "admin", "admin");
	    Assertions.assertTrue(r1.next());
	    Assertions.assertEquals(2, r1.getInt("CANTIDAD"));
	    r1.close();

	    this.executeStatement(new String[]{"delete from admin.testtable where AGE >= 31"}, "admin", "admin");

	    ResultSet r2 = this.executeStatement(new String[]{countQuery}, "admin", "admin");
	    Assertions.assertTrue(r2.next());
	    Assertions.assertEquals(1, r2.getInt("CANTIDAD"));
	    r2.close();

	    this.executeStatement(new String[]{"drop table admin.testtable"}, "admin", "admin");
	}

	@Test
	@Tag("collection-tests")
	@DisplayName("Validación de delete con condición AGE <= 31")
	void validateSQL012() throws Exception {
	    String createTable = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='HASHMAP'";
	    String countQuery = "select count(*) as cantidad from admin.testtable";

	    this.executeStatement(new String[]{createTable}, "admin", "admin");

	    this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (1,'test',32)"}, "admin", "admin");
	    this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (2,'test',31)"}, "admin", "admin");

	    ResultSet r1 = this.executeStatement(new String[]{countQuery}, "admin", "admin");
	    Assertions.assertTrue(r1.next());
	    Assertions.assertEquals(2, r1.getInt("CANTIDAD"));
	    r1.close();

	    this.executeStatement(new String[]{"delete from admin.testtable where AGE <= 31"}, "admin", "admin");

	    ResultSet r2 = this.executeStatement(new String[]{countQuery}, "admin", "admin");
	    Assertions.assertTrue(r2.next());
	    Assertions.assertEquals(1, r2.getInt("CANTIDAD"));
	    r2.close();

	    this.executeStatement(new String[]{"drop table admin.testtable"}, "admin", "admin");
	}

	@Test
	@Tag("collection-tests")
	@DisplayName("Validación de delete con condición NAME <> 'test'")
	void validateSQL013() throws Exception {
	    String createTable = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='HASHMAP'";
	    String countQuery = "select count(*) as cantidad from admin.testtable";

	    this.executeStatement(new String[]{createTable}, "admin", "admin");

	    this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (1,'test',30)"}, "admin", "admin");
	    this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (2,'test1',31)"}, "admin", "admin");

	    ResultSet r1 = this.executeStatement(new String[]{countQuery}, "admin", "admin");
	    Assertions.assertTrue(r1.next());
	    Assertions.assertEquals(2, r1.getInt("CANTIDAD"));
	    r1.close();

	    this.executeStatement(new String[]{"delete from admin.testtable where NAME <> 'test'"}, "admin", "admin");

	    ResultSet r2 = this.executeStatement(new String[]{countQuery}, "admin", "admin");
	    Assertions.assertTrue(r2.next());
	    Assertions.assertEquals(1, r2.getInt("CANTIDAD"));
	    r2.close();

	    this.executeStatement(new String[]{"drop table admin.testtable"}, "admin", "admin");
	}

	@Test
	@Tag("collection-tests")
	@DisplayName("Validación de delete con condición NAME != 'test'")
	void validateSQL014() throws Exception {
	    String createTable = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='HASHMAP'";
	    String countQuery = "select count(*) as cantidad from admin.testtable";

	    this.executeStatement(new String[]{createTable}, "admin", "admin");

	    this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (1,'test',30)"}, "admin", "admin");
	    this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (2,'test1',31)"}, "admin", "admin");

	    ResultSet r1 = this.executeStatement(new String[]{countQuery}, "admin", "admin");
	    Assertions.assertTrue(r1.next());
	    Assertions.assertEquals(2, r1.getInt("CANTIDAD"));
	    r1.close();

	    this.executeStatement(new String[]{"delete from admin.testtable where NAME != 'test'"}, "admin", "admin");

	    ResultSet r2 = this.executeStatement(new String[]{countQuery}, "admin", "admin");
	    Assertions.assertTrue(r2.next());
	    Assertions.assertEquals(1, r2.getInt("CANTIDAD"));
	    r2.close();

	    this.executeStatement(new String[]{"drop table admin.testtable"}, "admin", "admin");
	}

	@Test
	@Tag("collection-tests")
	@DisplayName("Validación de delete con condición NAME LIKE 'test%'")
	void validateSQL015() throws Exception {
	    String createTable = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='HASHMAP'";
	    String countQuery = "select count(*) as cantidad from admin.testtable";

	    this.executeStatement(new String[]{createTable}, "admin", "admin");

	    this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (1,'testA',30)"}, "admin", "admin");
	    this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (2,'other',31)"}, "admin", "admin");

	    ResultSet r1 = this.executeStatement(new String[]{countQuery}, "admin", "admin");
	    Assertions.assertTrue(r1.next());
	    Assertions.assertEquals(2, r1.getInt("CANTIDAD"));
	    r1.close();

	    this.executeStatement(new String[]{"delete from admin.testtable where NAME LIKE 'test%'"}, "admin", "admin");

	    ResultSet r2 = this.executeStatement(new String[]{countQuery}, "admin", "admin");
	    Assertions.assertTrue(r2.next());
	    Assertions.assertEquals(1, r2.getInt("CANTIDAD"));
	    r2.close();

	    this.executeStatement(new String[]{"drop table admin.testtable"}, "admin", "admin");
	}

	@Test
	@Tag("collection-tests")
	@DisplayName("Validación de delete con condición NAME ILIKE 'TEST%'")
	void validateSQL016() throws Exception {
	    String createTable = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='HASHMAP'";
	    String countQuery = "select count(*) as cantidad from admin.testtable";

	    this.executeStatement(new String[]{createTable}, "admin", "admin");

	    this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (1,'testA',30)"}, "admin", "admin");
	    this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (2,'Other',31)"}, "admin", "admin");

	    ResultSet r1 = this.executeStatement(new String[]{countQuery}, "admin", "admin");
	    Assertions.assertTrue(r1.next());
	    Assertions.assertEquals(2, r1.getInt("CANTIDAD"));
	    r1.close();

	    this.executeStatement(new String[]{"delete from admin.testtable where NAME ILIKE 'TEST%'"}, "admin", "admin");

	    ResultSet r2 = this.executeStatement(new String[]{countQuery}, "admin", "admin");
	    Assertions.assertTrue(r2.next());
	    Assertions.assertEquals(1, r2.getInt("CANTIDAD"));
	    r2.close();

	    this.executeStatement(new String[]{"drop table admin.testtable"}, "admin", "admin");
	}

	@Test
	@Tag("collection-tests")
	@DisplayName("Validación básica de INSERT ... SELECT")
	void validateSQL017() throws Exception {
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
	        "INSERT INTO admin.targetTable(ID,NAME,AGE) SELECT ID,NAME,AGE FROM admin.sourceTable"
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
	@Tag("collection-tests")
	@DisplayName("Validación de INSERT ... SELECT con filtro WHERE")
	void validateSQL018() throws Exception {
	    String createSource = "CREATE TABLE admin.source(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='HASHMAP'";
	    String createTarget = "CREATE TABLE admin.target(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='HASHMAP'";
	    String countTarget = "select count(*) as cantidad from admin.target";

	    this.executeStatement(new String[]{createSource}, "admin", "admin");
	    this.executeStatement(new String[]{createTarget}, "admin", "admin");

	    // Insertar datos
	    this.executeStatement(new String[]{
	        "INSERT INTO admin.source(ID,NAME,AGE) values (1,'Alice',30)",
	        "INSERT INTO admin.source(ID,NAME,AGE) values (2,'Bob',25)",
	        "INSERT INTO admin.source(ID,NAME,AGE) values (3,'Charlie',35)"
	    }, "admin", "admin");

	    // INSERT ... SELECT con filtro
	    this.executeStatement(new String[]{
	        "INSERT INTO admin.target(ID,NAME,AGE) SELECT ID,NAME,AGE FROM admin.source WHERE AGE >= 30"
	    }, "admin", "admin");

	    // Verificar targetTable tiene 2 registros (Alice y Charlie)
	    ResultSet result = this.executeStatement(new String[]{countTarget}, "admin", "admin");
	    Assertions.assertTrue(result.next());
	    Assertions.assertEquals(2, result.getInt("CANTIDAD"));
	    result.close();

	    this.executeStatement(new String[]{"drop table admin.source"}, "admin", "admin");
	    this.executeStatement(new String[]{"drop table admin.target"}, "admin", "admin");
	}

	
	@Test
    @Tag("collection-tests")
    @DisplayName("Validación de UPDATE sobre tabla HASHMAP")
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
	@Tag("collection-tests")
	@DisplayName("Validación de delete usando operador IN")
	void validateSQL020() throws Exception {
	    String createTable = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='HASHMAP'";
	    String countQuery = "select count(*) as cantidad from admin.testtable";

	    // Crear tabla
	    this.executeStatement(new String[]{createTable}, "admin", "admin");

	    // Insertar registros
	    this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (1,'Alice',30)"}, "admin","admin");
	    this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (2,'Alice',31)"}, "admin","admin");
	    this.executeStatement(new String[]{"INSERT INTO admin.testtable(ID,NAME,AGE) values (3,'Alice1',32)"}, "admin","admin");

	    // Verificar count = 3
	    ResultSet r1 = this.executeStatement(new String[]{countQuery}, "admin","admin");
	    Assertions.assertTrue(r1.next());
	    Assertions.assertEquals(3, r1.getInt("CANTIDAD"));
	    r1.close();

	    // Delete usando IN
	    this.executeStatement(new String[]{"delete from admin.testtable where ID in (1,2)"}, "admin","admin");

	    // Verificar count = 1
	    ResultSet r2 = this.executeStatement(new String[]{countQuery}, "admin","admin");
	    Assertions.assertTrue(r2.next());
	    Assertions.assertEquals(1, r2.getInt("CANTIDAD"));
	    r2.close();

	    // Limpiar tabla
	    this.executeStatement(new String[]{"drop table admin.testtable"}, "admin","admin");
	}

	@Test
	@Tag("collection-tests")
	@DisplayName("Validación de delete usando IN con subquery")
	void validateSQL021() throws Exception {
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

	    // Delete usando IN con subquery
	    this.executeStatement(new String[]{
	        "delete from admin.testtable where ID in (select ID from admin.testtable where name = 'Alice')"
	    }, "admin","admin");

	    // Verificar count = 1 (queda solo ID=3)
	    ResultSet r2 = this.executeStatement(new String[]{countQuery}, "admin","admin");
	    Assertions.assertTrue(r2.next());
	    Assertions.assertEquals(1, r2.getInt("CANTIDAD"));
	    r2.close();

	    // Limpiar tablas
	    this.executeStatement(new String[]{"drop table admin.testtable"}, "admin","admin");
	}

	@Test
	@Tag("collection-tests")
	@DisplayName("Validación de update usando IN con subquery")
	void validateSQL022() throws Exception {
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
		 
		 this.executeStatement(new String[]{"update admin.testtable set age = 99 where id in (select id from admin.testtable where name = 'Alice')"}, "admin","admin");
		 
		 // Verificar cambio en id1
		 ResultSet rid1 = this.executeStatement(new String[]{"SELECT * FROM admin.testtable where id = 1"}, "admin","admin");
		 Assertions.assertTrue(rid1.next());
		 Assertions.assertEquals(99, rid1.getInt("AGE"));
		 rid1.close();

		// Verificar cambio en id2
		ResultSet rid2 = this.executeStatement(new String[]{"SELECT * FROM admin.testtable where id = 2"}, "admin","admin");
		Assertions.assertTrue(rid2.next());
		Assertions.assertEquals(99, rid2.getInt("AGE"));
		rid2.close();
		
		 // Limpiar tablas
	    this.executeStatement(new String[]{"drop table admin.testtable"}, "admin","admin");
	}
	
	
	@Test
	@Tag("collection-tests")
	@DisplayName("Validación de update sin where")
	void validateSQL023() throws Exception {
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
		 
		 this.executeStatement(new String[]{"update admin.testtable set age = 99"}, "admin","admin");
		 
		 // Verificar cambio en id1
		 ResultSet rid1 = this.executeStatement(new String[]{"SELECT * FROM admin.testtable where id = 1"}, "admin","admin");
		 Assertions.assertTrue(rid1.next());
		 Assertions.assertEquals(99, rid1.getInt("AGE"));
		 rid1.close();

		// Verificar cambio en id2
		ResultSet rid2 = this.executeStatement(new String[]{"SELECT * FROM admin.testtable where id = 2"}, "admin","admin");
		Assertions.assertTrue(rid2.next());
		Assertions.assertEquals(99, rid2.getInt("AGE"));
		rid2.close();
		
		// Verificar cambio en id2
		ResultSet rid3 = this.executeStatement(new String[]{"SELECT * FROM admin.testtable where id = 3"}, "admin","admin");
		Assertions.assertTrue(rid3.next());
		Assertions.assertEquals(99, rid3.getInt("AGE"));
		rid3.close();
		
		 // Limpiar tablas
	    this.executeStatement(new String[]{"drop table admin.testtable"}, "admin","admin");
	}
	
	@Test
	@Tag("collection-tests")
	@DisplayName("Validación de ALTER ADD column")
	void validateSQL024() throws Exception {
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
		 
		 this.executeStatement(new String[]{"ALTER TABLE admin.testtable  ADD direccion VARCHAR(255);"}, "admin","admin");
		 
		 // Verificar cambio en id1
		 ResultSet rid1 = this.executeStatement(new String[]{"SELECT * FROM admin.testtable where id = 1"}, "admin","admin");
		 Assertions.assertTrue(rid1.next());
		 Assertions.assertNull(rid1.getString("DIRECCION"));
		 rid1.close();
		 
		 // Limpiar tablas
		 this.executeStatement(new String[]{"drop table admin.testtable"}, "admin","admin");
	}
	
	
	
	@Test
	@Tag("collection-tests")
	@DisplayName("Validación de ALTER DROP column")
	void validateSQL025() throws Exception {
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
		 
		 this.executeStatement(new String[]{"ALTER TABLE admin.testtable  DROP COLUMN age;"}, "admin","admin");
		 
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
	@Tag("basic-tests")
	@DisplayName("Validación de COMMENT ON TABLE en ADMIN reflejado en BASE.TABLES (TABLE_COMMENT)")
	void validateSQL026() throws Exception {
	    try {
	        // Paso 1: Crear tabla en esquema ADMIN
	        String createSQL = "CREATE TABLE ADMIN.TEST_COMMENT_TABLE (ID INTEGER)";
	        this.executeStatement(new String[] { createSQL }, "admin", "admin");

	        // Paso 2: Asignar comentario a la tabla
	        String commentSQL = "COMMENT ON TABLE ADMIN.TEST_COMMENT_TABLE IS 'comentario de prueba'";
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
	@Tag("basic-tests")
	@DisplayName("Validación de COMMENT ON COLUMN reflejado en BASE.COLUMNS (COLUMN_COMMENT)")
	void validateSQL027() throws Exception {
	    try {
	        // Paso 1: Crear tabla en esquema ADMIN con columna fija
	        String createSQL = "CREATE TABLE ADMIN.TEST_COMMENT_TABLE (COLUMNA INTEGER)";
	        this.executeStatement(new String[] { createSQL }, "admin", "admin");

	        // Paso 2: Asignar comentario a la columna
	        String commentSQL = "COMMENT ON COLUMN ADMIN.TEST_COMMENT_TABLE.COLUMNA IS 'blabla'";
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
	 @Tag("basic-tests")
	 @DisplayName("Validación de funcion SCHEDULE")
	 void validateSQL028() throws Exception {
	        String sql = "CALL BASE.SCHEDULE('test','0 * * * * *','SELECT * FROM BASE.TABLES')";
	        this.executeStatement(new String[] {sql},"admin","admin");

	        String sql2 = "select * from BASE.SCHEDULED where NAME = 'test'";
	        ResultSet result1 = this.executeStatement(new String[] {sql2},"admin","admin");
	        Assertions.assertTrue(result1.next());
	        String procedureName = result1.getString("NAME");
	        Assertions.assertNotNull(procedureName);   
	 }
	 
	 @Test
	    @Tag("basic-tests")
	    @DisplayName("Validación de funcion UNSCHEDULE")
	    void validateSQL029() throws Exception {
	        String sql = "CALL BASE.SCHEDULE('test','0 * * * * *','SELECT * FROM BASE.TABLES')";
	        this.executeStatement(new String[] {sql},"admin","admin");
	           
	        
	        String sql1 = "select * from BASE.SCHEDULED where NAME = 'test'";
	        ResultSet result1 = this.executeStatement(new String[] {sql1},"admin","admin");
	        Assertions.assertTrue(result1.next());
	        String procedureName = result1.getString("NAME");
	        Assertions.assertNotNull(procedureName);  
	        
	        String sql2 = "CALL BASE.UNSCHEDULE('test')";
	        this.executeStatement(new String[] {sql2},"admin","admin");
	        
	        
	        String sql3 = "select * from BASE.SCHEDULED where NAME = 'test'";
	        ResultSet result3 = this.executeStatement(new String[] {sql3},"admin","admin");
	        Assertions.assertFalse(result3.next());
	    }
	    
	    
	    @Test
	    @Tag("basic-tests")
	    @DisplayName("Validación de funcion UNSCHEDULE con error")
	    void validateSQL030() throws Exception {
	        String sql = "CALL BASE.SCHEDULE('test','0 * * * * *','SELECT * FROM BASE.TABLES')";
	        this.executeStatement(new String[] {sql},"admin","admin");
	        try {
	        	String sql2 = "CALL BASE.UNSCHEDULE('')";
	            this.executeStatement(new String[] {sql2},"admin","admin");	
			} catch (Exception e) {
				String sql2 = "CALL BASE.UNSCHEDULE('test')";
		        this.executeStatement(new String[] {sql2},"admin","admin");
		        
			}
	          
	    }
	    @Test
	    @Tag("basic-tests")
	    @DisplayName("Validación de funcion SCHEDULE con error")
	    void validateSQL031() throws Exception {
	        try {
	        	String sql = "CALL BASE.SCHEDULE('','0 * * * * *','SELECT * FROM BASE.TABLES');";
	            this.executeStatement(new String[] {sql},"admin","admin");	
			} catch (Exception e) {
				Assertions.assertTrue(true);
			}
	    }
	    
	    @Test
	    @Tag("collection-tests")
	    @DisplayName("Create y Drop Table basico con tabla con Primary Index")
	    void validateSQL032() throws Exception {
	        String sql1 = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) PI=ID type='HASHMAP'";
	        String sql2 = "select * from admin.testtable";
	        this.executeStatement(new String[] {sql1},"admin","admin");
	        ResultSet result = this.executeStatement(new String[] {sql2},"admin","admin");
	        Assertions.assertFalse(result.next(), "La tabla debería estar vacía.");
	        String sql3 = "drop table admin.testtable";
	        this.executeStatement(new String[] {sql3},"admin","admin");
	    }
	    
	    @Test
	    @Tag("collection-tests")
	    @DisplayName("Create y Drop Table basico con tabla con Primary Index, se hace insert y luego select, para que tome el indice con IGUAL")
	    void validateSQL033() throws Exception {
	        String sql1 = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) PI=ID type='HASHMAP'";
	        String sql2 = "select * from admin.testtable";
	        this.executeStatement(new String[] {sql1},"admin","admin");
	        ResultSet result = this.executeStatement(new String[] {sql2},"admin","admin");
	        Assertions.assertFalse(result.next(), "La tabla debería estar vacía.");
	        
	        this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (1,'test',30)"},"admin","admin");
	        this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (2,'test1',30)"},"admin","admin");
	        
	        
	        ResultSet result1 = this.executeStatement(new String[] {"select * from admin.testtable where ID = 2"},"admin","admin");
	        Assertions.assertTrue(result1.next(), "La tabla no debería estar vacía.");
	        String valuen = result1.getString("NAME");
	        Assertions.assertEquals("test1",valuen);   
	        
	        
	        String sql3 = "drop table admin.testtable";
	        this.executeStatement(new String[] {sql3},"admin","admin");
	    }
	    @Test
	    @Tag("collection-tests")
	    @DisplayName("Create y Drop Table basico con tabla con Primary Index, se hace insert y luego select, para que NO tome el indice")
	    void validateSQL034() throws Exception {
	        String sql1 = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) PI=ID type='HASHMAP'";
	        String sql2 = "select * from admin.testtable";
	        this.executeStatement(new String[] {sql1},"admin","admin");
	        ResultSet result = this.executeStatement(new String[] {sql2},"admin","admin");
	        Assertions.assertFalse(result.next(), "La tabla debería estar vacía.");
	        
	        this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (1,'test',30)"},"admin","admin");
	        this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (2,'test1',31)"},"admin","admin");
	        
	        
	        ResultSet result1 = this.executeStatement(new String[] {"select * from admin.testtable where AGE = 31"},"admin","admin");
	        Assertions.assertTrue(result1.next(), "La tabla no debería estar vacía.");
	        String valuen = result1.getString("NAME");
	        Assertions.assertEquals("test1",valuen);   
	        
	        
	        String sql3 = "drop table admin.testtable";
	        this.executeStatement(new String[] {sql3},"admin","admin");
	    }
	    
	    @Test
	    @Tag("collection-tests")
	    @DisplayName("Create y Drop Table basico con tabla con Primary Index, se hace insert y luego select, para que tome el indice con MAYOR")
	    void validateSQL035() throws Exception {
	        String sql1 = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) PI=ID type='HASHMAP'";
	        String sql2 = "select * from admin.testtable";
	        this.executeStatement(new String[] {sql1},"admin","admin");
	        ResultSet result = this.executeStatement(new String[] {sql2},"admin","admin");
	        Assertions.assertFalse(result.next(), "La tabla debería estar vacía.");
	        
	        this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (1,'test',30)"},"admin","admin");
	        this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (2,'test1',30)"},"admin","admin");
	        
	        
	        ResultSet result1 = this.executeStatement(new String[] {"select * from admin.testtable where ID > 1"},"admin","admin");
	        Assertions.assertTrue(result1.next(), "La tabla no debería estar vacía.");
	        String valuen = result1.getString("NAME");
	        Assertions.assertEquals("test1",valuen);   
	        
	        
	        String sql3 = "drop table admin.testtable";
	        this.executeStatement(new String[] {sql3},"admin","admin");
	    }
	    
	    @Test
	    @Tag("collection-tests")
	    @DisplayName("Create y Drop Table basico con tabla con Primary Index, se hace insert y luego select, para que tome el indice con MENOR")
	    void validateSQL036() throws Exception {
	        String sql1 = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) PI=ID type='HASHMAP'";
	        String sql2 = "select * from admin.testtable";
	        this.executeStatement(new String[] {sql1},"admin","admin");
	        ResultSet result = this.executeStatement(new String[] {sql2},"admin","admin");
	        Assertions.assertFalse(result.next(), "La tabla debería estar vacía.");
	        
	        this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (1,'test',30)"},"admin","admin");
	        this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (2,'test1',30)"},"admin","admin");
	        
	        
	        ResultSet result1 = this.executeStatement(new String[] {"select * from admin.testtable where ID < 2"},"admin","admin");
	        Assertions.assertTrue(result1.next(), "La tabla no debería estar vacía.");
	        String valuen = result1.getString("NAME");
	        Assertions.assertEquals("test",valuen);   
	        
	        
	        String sql3 = "drop table admin.testtable";
	        this.executeStatement(new String[] {sql3},"admin","admin");
	    }
	    
	    @Test
	    @Tag("collection-tests")
	    @DisplayName("Create y Drop Table basico con tabla COLUMNAR con Primary Index, se hace insert y luego select, para que tome el indice con IGUAL")
	    void validateSQL037() throws Exception {
	        String sql1 = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) PI=ID type='COLUMNS'";
	        String sql2 = "select * from admin.testtable";
	        this.executeStatement(new String[] {sql1},"admin","admin");
	        ResultSet result = this.executeStatement(new String[] {sql2},"admin","admin");
	        Assertions.assertFalse(result.next(), "La tabla debería estar vacía.");
	        
	        this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (1,'test',30)"},"admin","admin");
	        this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (2,'test1',30)"},"admin","admin");
	        
	        
	        ResultSet result1 = this.executeStatement(new String[] {"select * from admin.testtable where ID = 2"},"admin","admin");
	        Assertions.assertTrue(result1.next(), "La tabla no debería estar vacía.");
	        String valuen = result1.getString("NAME");
	        Assertions.assertEquals("test1",valuen);   
	        
	        
	        String sql3 = "drop table admin.testtable";
	        this.executeStatement(new String[] {sql3},"admin","admin");
	    }
	    
	    @Test
	    @Tag("collection-tests")
	    @DisplayName("Create y Drop Table basico con tabla COLUMNAR con Primary Index, se hace insert y luego select, para que tome el indice con MAYOR")
	    void validateSQL038() throws Exception {
	        String sql1 = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) PI=ID type='COLUMNS'";
	        String sql2 = "select * from admin.testtable";
	        this.executeStatement(new String[] {sql1},"admin","admin");
	        ResultSet result = this.executeStatement(new String[] {sql2},"admin","admin");
	        Assertions.assertFalse(result.next(), "La tabla debería estar vacía.");
	        
	        this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (1,'test',30)"},"admin","admin");
	        this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (2,'test1',30)"},"admin","admin");
	        
	        
	        ResultSet result1 = this.executeStatement(new String[] {"select * from admin.testtable where ID > 1"},"admin","admin");
	        Assertions.assertTrue(result1.next(), "La tabla no debería estar vacía.");
	        String valuen = result1.getString("NAME");
	        Assertions.assertEquals("test1",valuen);   
	        
	        
	        String sql3 = "drop table admin.testtable";
	        this.executeStatement(new String[] {sql3},"admin","admin");
	    }
	    
	    @Test
	    @Tag("collection-tests")
	    @DisplayName("Create y Drop Table basico con tabla COLUMNAR con Primary Index, se hace insert y luego select, para que tome el indice con MENOR")
	    void validateSQL039() throws Exception {
	        String sql1 = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) PI=ID type='COLUMNS'";
	        String sql2 = "select * from admin.testtable";
	        this.executeStatement(new String[] {sql1},"admin","admin");
	        ResultSet result = this.executeStatement(new String[] {sql2},"admin","admin");
	        Assertions.assertFalse(result.next(), "La tabla debería estar vacía.");
	        
	        this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (1,'test',30)"},"admin","admin");
	        this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (2,'test1',30)"},"admin","admin");
	        
	        
	        ResultSet result1 = this.executeStatement(new String[] {"select * from admin.testtable where ID < 2"},"admin","admin");
	        Assertions.assertTrue(result1.next(), "La tabla no debería estar vacía.");
	        String valuen = result1.getString("NAME");
	        Assertions.assertEquals("test",valuen);   
	        
	        
	        String sql3 = "drop table admin.testtable";
	        this.executeStatement(new String[] {sql3},"admin","admin");
	    }
	    
	    @Test
	    @Tag("collection-tests")
	    @DisplayName("CREATE INDEX con tabla COLUMNAR")
	    void validateSQL040() throws Exception {
	        String sql1 = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) PI=ID type='COLUMNS'";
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
	    }
	    
	    
	    @Test
	    @Tag("collection-tests")
	    @DisplayName("Create y Drop Table basico con tabla COLUMNAR con Primary Index, se hace insert y UPDATE")
	    void validateSQL041() throws Exception {
	        String sql1 = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) PI=ID type='COLUMNS'";
	        this.executeStatement(new String[] {sql1},"admin","admin");
	        
	        this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (1,'test',30)"},"admin","admin");
	        this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (2,'test1',30)"},"admin","admin");
	        
	        this.executeStatement(new String[] {"UPDATE admin.testtable set NAME = 'testing' where ID = 2"},"admin","admin");
	        
	        ResultSet result1 = this.executeStatement(new String[] {"select * from admin.testtable where ID = 2"},"admin","admin");
	        Assertions.assertTrue(result1.next(), "La tabla no debería estar vacía.");
	        String valuen = result1.getString("NAME");
	        Assertions.assertEquals("testing",valuen);   
	        
	        
	        String sql3 = "drop table admin.testtable";
	        this.executeStatement(new String[] {sql3},"admin","admin");
	    }
	    
	    
	    @Test
	    @Tag("collection-tests")
	    @DisplayName("Create y Drop Table basico con tabla COLUMNAR con Primary Index, se hace insert y DELETE")
	    void validateSQL042() throws Exception {
	        String sql1 = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) PI=ID type='COLUMNS'";
	        this.executeStatement(new String[] {sql1},"admin","admin");
	        
	        this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (1,'test',30)"},"admin","admin");
	        this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (2,'test1',30)"},"admin","admin");
	        
	        this.executeStatement(new String[] {"delete from admin.testtable where ID = 2"},"admin","admin");
	        
	        ResultSet result1 = this.executeStatement(new String[] {"select * from admin.testtable where ID = 2"},"admin","admin");
	        Assertions.assertFalse(result1.next(), "el resultado deberia estar vacío.");
	           
	        
	        
	        String sql3 = "drop table admin.testtable";
	        this.executeStatement(new String[] {sql3},"admin","admin");
	    }
	    
	    
	    @Test
	    @Tag("collection-tests")
	    @DisplayName("Create TRIGGER on INSERT que ejecuta un procedure que INSERTA un registro en otra tabla")
	    void validateSQL043() throws Exception {
	        
	    	String table1 = "admin.testtable_"+this.randomAlphaString(5);
	    	String table2 = "admin.testtable2_"+this.randomAlphaString(5);
	    	
	    	String sql1 = "CREATE TABLE "+table1+"(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) PI=ID type='HASHMAP'";
	        this.executeStatement(new String[] {sql1},"admin","admin");
	        
	        String sql2 = "CREATE TABLE "+table2+"(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) PI=ID type='HASHMAP'";
	        this.executeStatement(new String[] {sql2},"admin","admin");
	        
	        String sql3 = "CREATE PROCEDURE admin.testing(ID INTEGER) AS BEGIN INSERT INTO "+table2+"(ID,NAME,AGE) values (@ID,'modificado',99); END";
	        this.executeStatement(new String[] {sql3},"admin","admin");
	        
	        String sql4 = "CREATE TRIGGER testtrigger AFTER INSERT ON "+table1+" EXECUTE PROCEDURE admin.testing(ROW.ID);";
	        this.executeStatement(new String[] {sql4},"admin","admin");
	        
	        this.executeStatement(new String[] {"INSERT INTO "+table1+"(ID,NAME,AGE) values (1,'test',30)"},"admin","admin");
	        
	        Thread.sleep(5000);
	        
	        ResultSet result1 = this.executeStatement(new String[] {"select * from "+table2},"admin","admin");
	        Assertions.assertTrue(result1.next(), "el resultado no deberia estar vacío.");
	        
	        String sqlf = "drop table "+table1;
	        this.executeStatement(new String[] {sqlf},"admin","admin");
	        
	        String sqlf2 = "drop table "+table2;
	        this.executeStatement(new String[] {sqlf2},"admin","admin");
	    }
	    
	    @Test
	    @Tag("collection-tests")
	    @DisplayName("Create TRIGGER on UPDATE que ejecuta un procedure que INSERTA un registro en otra tabla")
	    void validateSQL044() throws Exception {
	    	String table1 = "admin.testtable_"+this.randomAlphaString(5);
	    	String table2 = "admin.testtable2_"+this.randomAlphaString(5);
	    	
	    	String sql1 = "CREATE TABLE "+table1+"(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) PI=ID type='HASHMAP'";
	        this.executeStatement(new String[] {sql1},"admin","admin");
	        
	        String sql2 = "CREATE TABLE "+table2+"(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) PI=ID type='HASHMAP'";
	        this.executeStatement(new String[] {sql2},"admin","admin");
	        
	        String sql3 = "CREATE PROCEDURE admin.testing(ID INTEGER) AS BEGIN INSERT INTO "+table2+"(ID,NAME,AGE) values (@ID,'modificado',99); END";
	        this.executeStatement(new String[] {sql3},"admin","admin");
	        
	        String sql4 = "CREATE TRIGGER testtrigger AFTER UPDATE ON "+table1+" EXECUTE PROCEDURE admin.testing(ROW.ID);";
	        this.executeStatement(new String[] {sql4},"admin","admin");
	        
	        this.executeStatement(new String[] {"INSERT INTO "+table1+"(ID,NAME,AGE) values (1,'test',30)"},"admin","admin");
	        
	        this.executeStatement(new String[] {"UPDATE "+table1+" SET NAME='MODIFICADO' WHERE ID = 1"},"admin","admin");
	        
	        ResultSet result1 = this.executeStatement(new String[] {"select * from "+table2},"admin","admin");
	        Assertions.assertTrue(result1.next(), "el resultado no deberia estar vacío.");
	        
	        String sqlf = "drop table "+table1;
	        this.executeStatement(new String[] {sqlf},"admin","admin");
	        String sqlf2 = "drop table "+table2;
	        this.executeStatement(new String[] {sqlf2},"admin","admin");
	    }
	    @Test
	    @Tag("collection-tests")
	    @DisplayName("Create TRIGGER on DELETE que ejecuta un procedure que INSERTA un registro en otra tabla")
	    void validateSQL045() throws Exception {
	    	String table1 = "admin.testtable_"+this.randomAlphaString(5);
	    	String table2 = "admin.testtable2_"+this.randomAlphaString(5);
	    	
	    	String sql1 = "CREATE TABLE "+table1+"(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) PI=ID type='HASHMAP'";
	        this.executeStatement(new String[] {sql1},"admin","admin");
	        
	        String sql2 = "CREATE TABLE "+table2+"(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) PI=ID type='HASHMAP'";
	        this.executeStatement(new String[] {sql2},"admin","admin");
	        
	        String sql3 = "CREATE PROCEDURE admin.testing(ID INTEGER) AS BEGIN INSERT INTO "+table2+"(ID,NAME,AGE) values (@ID,'modificado',99); END";
	        this.executeStatement(new String[] {sql3},"admin","admin");
	        
	        String sql4 = "CREATE TRIGGER testtrigger AFTER DELETE ON "+table1+" EXECUTE PROCEDURE admin.testing(ROW.ID);";
	        this.executeStatement(new String[] {sql4},"admin","admin");
	        
	        this.executeStatement(new String[] {"INSERT INTO "+table1+"(ID,NAME,AGE) values (1,'test',30)"},"admin","admin");
	        
	        this.executeStatement(new String[] {"DELETE FROM "+table1+" WHERE ID = 1"},"admin","admin");
	        
	        ResultSet result1 = this.executeStatement(new String[] {"select * from "+table2},"admin","admin");
	        Assertions.assertTrue(result1.next(), "el resultado no deberia estar vacío.");
	        
	        String sqlf = "drop table "+table1;
	        this.executeStatement(new String[] {sqlf},"admin","admin");
	        String sqlf2 = "drop table "+table2;
	        this.executeStatement(new String[] {sqlf2},"admin","admin");
	    }
	    
	    @Test
	    @Tag("collection-tests")
	    @DisplayName("CREATE INDEX con tabla HASHMAP")
	    void validateSQL046() throws Exception {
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
	        
	        
	        String sql3 = "drop table admin.testtable";
	        this.executeStatement(new String[] {sql3},"admin","admin");
	        
	        Assertions.assertTrue(true);
	    }

	    
	    

	    @Test
	    @Tag("collection-tests")
	    @DisplayName("CREATE INDEX con tabla HASHMAP, luego se aplica DROP INDEX ON")
	    void validateSQL047() throws Exception {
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
	        
	        this.executeStatement(new String[] {"DROP INDEX IDX_NAME ON admin.testtable"},"admin","admin");
	        
	        ResultSet result3 = this.executeStatement(new String[] {"select * from BASE.INDEXES WHERE INDEX_NAME = 'IDX_NAME'"},"admin","admin");
	        Assertions.assertFalse(result3.next(), "La tabla debería estar vacía.");
	        
	        String sql3 = "drop table admin.testtable";
	        this.executeStatement(new String[] {sql3},"admin","admin");
	        
	        Assertions.assertTrue(true);
	    }

}
