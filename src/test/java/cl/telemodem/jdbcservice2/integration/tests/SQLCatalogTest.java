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
public class SQLCatalogTest extends BaseSQLTest {

	
    @Test
    @Tag("basic-tests")
    @DisplayName("Validación de SQL SELECT en BASE.TABLES")
    void validateSQL001() throws Exception {
        String sql = "SELECT * FROM BASE.TABLES";
        ResultSet result = this.executeStatement(new String[] {sql},"admin","admin");
        Assertions.assertTrue(result.next());
    }
    
    
    
    @Test
    @Tag("basic-tests")
    @DisplayName("Validación de SQL SELECT en BASE.CATALOG")
    void validateSQL002() throws Exception {
        String sql1 = "select * from BASE.CATALOG";
        ResultSet resultSet = this.executeStatement(new String[] {sql1},"admin","admin");
        Assertions.assertTrue(resultSet.next(), "El ResultSet está vacío.");
        String name = resultSet.getString("TABLE_CAT");
        Assertions.assertEquals("BASE", name);
        resultSet.close();
    }

    @Test
    @Tag("basic-tests")
    @DisplayName("Validación de SQL SELECT en BASE.COLUMNS")
    void validateSQL003() throws Exception {
        String sql = "select * from BASE.COLUMNS";
        ResultSet result = this.executeStatement(new String[] {sql},"admin","admin");
        Assertions.assertTrue(result.next());
        String columnName = result.getString("COLUMN_NAME");
        Assertions.assertNotNull(columnName);
    }

    
    @Test
    @Tag("basic-tests")
    @DisplayName("Validación de SQL SELECT en BASE.PROCEDURES")
    void validateSQL004() throws Exception {
        String sql = "select * from BASE.PROCEDURES";
        ResultSet result = this.executeStatement(new String[] {sql},"admin","admin");
        Assertions.assertTrue(result.next());
        String procedureName = result.getString("PROCEDURE_NAME");
        Assertions.assertNotNull(procedureName);
    }

    @Test
    @Tag("basic-tests")
    @DisplayName("Validación de SQL SELECT en BASE.SCHEMAS")
    void validateSQL005() throws Exception {
        String sql = "select * from BASE.SCHEMAS";
        ResultSet result = this.executeStatement(new String[] {sql},"admin","admin");
        Assertions.assertTrue(result.next());
        String schemaName = result.getString("TABLE_SCHEM");
        Assertions.assertNotNull(schemaName);
    }

    @Test
    @Tag("basic-tests")
    @DisplayName("Validación de SP GET_ENV")
    void validateSQL006() throws Exception {
        String sql = "SELECT BASE.GET_ENV('JAVA_HOME')";
        ResultSet result = this.executeStatement(new String[] {sql},"admin","admin");
        Assertions.assertTrue(result.next());
        String value = result.getString("EXPR$0");
        Assertions.assertNotNull(value);
        Assertions.assertNotEquals("", value);
    }

    @Test
    @Tag("basic-tests")
    @DisplayName("Validación de INNER JOIN entre BASE.TABLES y BASE.COLUMNS")
    void validateSQL007() throws Exception {
        String sql = "SELECT t.TABLE_NAME, c.COLUMN_NAME " +
                     "FROM BASE.TABLES t " +
                     "INNER JOIN BASE.COLUMNS c ON t.TABLE_NAME = c.TABLE_NAME";
        ResultSet result = this.executeStatement(new String[] {sql}, "admin", "admin");
        Assertions.assertTrue(result.next());
        String tableName = result.getString("TABLE_NAME");
        String columnName = result.getString("COLUMN_NAME");
        Assertions.assertNotNull(tableName);
        Assertions.assertNotNull(columnName);
    }

    @Test
    @Tag("basic-tests")
    @DisplayName("Validación de LEFT JOIN entre BASE.TABLES y BASE.SCHEMAS")
    void validateSQL008() throws Exception {
        String sql = "SELECT t.TABLE_NAME, s.TABLE_SCHEM " +
                     "FROM BASE.TABLES t " +
                     "LEFT JOIN BASE.SCHEMAS s ON t.TABLE_SCHEM = s.TABLE_SCHEM";
        ResultSet result = this.executeStatement(new String[] {sql}, "admin", "admin");
        Assertions.assertTrue(result.next());
        String tableName = result.getString("TABLE_NAME");
        String schemaName = result.getString("TABLE_SCHEM");
        Assertions.assertNotNull(tableName);
        Assertions.assertNotNull(schemaName);
    }

    @Test
    @Tag("basic-tests")
    @DisplayName("Validación de RIGHT JOIN entre BASE.TABLES y BASE.SCHEMAS")
    void validateSQL009() throws Exception {
        String sql = "SELECT t.TABLE_NAME, c.TABLE_SCHEM " +
                     "FROM BASE.TABLES t " +
                     "RIGHT JOIN BASE.SCHEMAS c ON t.TABLE_SCHEM = c.TABLE_SCHEM";
        ResultSet result = this.executeStatement(new String[] {sql}, "admin", "admin");
        Assertions.assertTrue(result.next());
        String tableName = result.getString("TABLE_NAME");
        String catalogName = result.getString("TABLE_SCHEM");
        Assertions.assertNotNull(tableName);
        Assertions.assertNotNull(catalogName);
    }

    
    @Test
    @Tag("basic-tests")
    @DisplayName("Validación de SELECT con condiciones WHERE y JOIN")
    void validateSQL010() throws Exception {
        String sql = "SELECT t.TABLE_NAME, c.COLUMN_NAME " +
                     "FROM BASE.TABLES t " +
                     "INNER JOIN BASE.COLUMNS c ON t.TABLE_NAME = c.TABLE_NAME " +
                     "WHERE c.COLUMN_NAME LIKE '%TABLE_NAME%'";
        ResultSet result = this.executeStatement(new String[] {sql}, "admin", "admin");
        Assertions.assertTrue(result.next());
        String tableName = result.getString("TABLE_NAME");
        String columnName = result.getString("COLUMN_NAME");
        Assertions.assertNotNull(tableName);
        Assertions.assertNotNull(columnName);
    }

    @Test
    @Tag("basic-tests")
    @DisplayName("Validación de SELECT con GROUP BY y HAVING")
    void validateSQL011() throws Exception {
        String sql = "SELECT TABLE_SCHEM, COUNT(TABLE_NAME) as TABLA " +
                     "FROM BASE.TABLES " +
                     "GROUP BY TABLE_SCHEM " +
                     "HAVING COUNT(TABLE_NAME) > 1";
        ResultSet result = this.executeStatement(new String[] {sql}, "admin", "admin");
        Assertions.assertTrue(result.next());
        String tableCat = result.getString("TABLE_SCHEM");
        int tableCount = result.getInt("TABLA");
        Assertions.assertNotNull(tableCat);
        Assertions.assertTrue(tableCount > 1);
    }

    @Test
    @Tag("basic-tests")
    @DisplayName("Validación de SELECT con subconsulta")
    void validateSQL012() throws Exception {
        String sql = "SELECT TABLE_NAME " +
                     "FROM BASE.TABLES " +
                     "WHERE TABLE_NAME IN (SELECT TABLE_NAME FROM BASE.COLUMNS WHERE COLUMN_NAME = 'TABLE_NAME')";
        ResultSet result = this.executeStatement(new String[] {sql}, "admin", "admin");
        Assertions.assertTrue(result.next());
        String tableName = result.getString("TABLE_NAME");
        Assertions.assertNotNull(tableName);
    }

    @Test
    @Tag("basic-tests")
    @DisplayName("Validación de SELECT con ordenamiento y LIMIT")
    void validateSQL013() throws Exception {
        String sql = "SELECT TABLE_NAME " +
                     "FROM BASE.TABLES " +
                     "ORDER BY TABLE_NAME DESC " +
                     "LIMIT 5";
        ResultSet result = this.executeStatement(new String[] {sql}, "admin", "admin");
        Assertions.assertTrue(result.next());
        String tableName = result.getString("TABLE_NAME");
        Assertions.assertNotNull(tableName);
    }

    @Test
    @Tag("basic-tests")
    @DisplayName("Validación de SELECT con JOIN y múltiples condiciones en WHERE")
    void validateSQL014() throws Exception {
        String sql = "SELECT t.TABLE_NAME, c.COLUMN_NAME " +
                     "FROM BASE.TABLES t " +
                     "INNER JOIN BASE.COLUMNS c ON t.TABLE_NAME = c.TABLE_NAME " +
                     "WHERE t.TABLE_SCHEM = 'BASE' " +
                     "AND c.COLUMN_NAME LIKE '%TABLE_NAME%'";
        ResultSet result = this.executeStatement(new String[] {sql}, "admin", "admin");
        Assertions.assertTrue(result.next());
        String tableName = result.getString("TABLE_NAME");
        String columnName = result.getString("COLUMN_NAME");
        Assertions.assertNotNull(tableName);
        Assertions.assertNotNull(columnName);
    }
    
    @Test
    @Tag("basic-tests")
    @DisplayName("Validación de SQL SELECT en BASE.DATATYPES")
    void validateSQL015() throws Exception {
        String sql = "SELECT * FROM BASE.DATATYPES";
        ResultSet result = this.executeStatement(new String[] {sql},"admin","admin");
        Assertions.assertTrue(result.next());
    }
    
    @Test
    @Tag("basic-tests")
    @DisplayName("Validación de SQL SELECT en BASE.PRIVILEGES")
    void validateSQL016() throws Exception {
        String sql = "SELECT * FROM BASE.PRIVILEGES";
        ResultSet result = this.executeStatement(new String[] {sql},"admin","admin");
        Assertions.assertTrue(result.next());
    }
    
    @Test
    @Tag("basic-tests")
    @DisplayName("Validación de funcion XPATH")
    void validateSQL017() throws Exception {
        String sql = "SELECT BASE.XPATH('"
        		+ "<root>\n"
        		+ "        <person>\n"
        		+ "            <name>Juan Pérez</name>\n"
        		+ "            <age>30</age>\n"
        		+ "        </person>\n"
        		+ "        <person>\n"
        		+ "            <name>María García</name>\n"
        		+ "            <age>25</age>\n"
        		+ "        </person>\n"
        		+ "    </root>"
        		+ "','/root/person[1]/name') FROM BASE.TABLES";
        ResultSet result = this.executeStatement(new String[] {sql},"admin","admin");
        Assertions.assertTrue(result.next());
        String value = result.getString("EXPR$0");
        Assertions.assertNotNull(value);
        Assertions.assertEquals("Juan Pérez", value);
    }
    
    @Test
    @Tag("basic-tests")
    @DisplayName("Validación de SP GET_PROP")
    void validateSQL018() throws Exception {
        String sql = "SELECT BASE.GET_PROP('logging.level.root')";
        ResultSet result = this.executeStatement(new String[] {sql},"admin","admin");
        Assertions.assertTrue(result.next());
        String value = result.getString("EXPR$0");
        Assertions.assertNotNull(value);
        Assertions.assertNotEquals("", value);
    }
      
    @Test
    @Tag("basic-tests")
    @DisplayName("Validación de funcion JSONPATH")
    void validateSQL019() throws Exception {
        String sql = "SELECT BASE.JSONPATH('{\\\"test\\\":2}','$.test') FROM BASE.TABLES";
        ResultSet result = this.executeStatement(new String[] {sql},"admin","admin");
        Assertions.assertTrue(result.next());
        String value = result.getString("EXPR$0");
        Assertions.assertNotNull(value);
        Assertions.assertEquals("2", value);
    }
    
    
    @Test
    @Tag("collection-tests")
    @DisplayName("Se prueba CREATE PROCEDURE y su ejecucion.")
    void validateSQL020() throws Exception {
    	String sql0 = "CREATE USER testuser IDENTIFIED BY 'testing'";
    	String sql01 = "GRANT EXECUTE ON TESTUSER TO ADMIN";
    	String sql02 = "GRANT CREATE ON TESTUSER TO ADMIN";
    	this.executeStatement(new String[] {sql0,sql01,sql02},"admin","admin");
    	String sql1 = "CREATE PROCEDURE testuser.PRUEBA AS BEGIN select * from BASE.COLUMNS; END";
    	this.executeStatement(new String[] {sql1},"admin","admin");
    	String sql2 = "select * from BASE.PROCEDURES where PROCEDURE_NAME = 'PRUEBA'";
        ResultSet result = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertTrue(result.next());
        String procedureName = result.getString("PROCEDURE_NAME");
        Assertions.assertNotNull(procedureName);
        String sql3 = "SELECT testuser.PRUEBA()";
        ResultSet result1 = this.executeStatement(new String[] {sql3},"admin","admin");
        Assertions.assertTrue(result1.next());
        String value = result1.getString("EXPR$0");
        Assertions.assertNotNull(value);
        String sqlu6 = "drop user testuser";
        this.executeStatement(new String[] {sqlu6},"admin","admin");
    }
    
    @Test
    @Tag("collection-tests")
    @DisplayName("Se prueba SHOW_PROCEDURE y su ejecucion.")
    void validateSQL021() throws Exception {
    	String sql0 = "CREATE USER testuser IDENTIFIED BY 'testing'";
    	String sql01 = "GRANT EXECUTE ON TESTUSER TO ADMIN";
    	String sql02 = "GRANT CREATE ON TESTUSER TO ADMIN";
    	this.executeStatement(new String[] {sql0},"admin","admin");
    	this.executeStatement(new String[] {sql01},"admin","admin");
    	this.executeStatement(new String[] {sql02},"admin","admin");
    	String sql1 = "CREATE PROCEDURE testuser.PRUEBA AS BEGIN select * from BASE.COLUMNS; END";
    	this.executeStatement(new String[] {sql1},"admin","admin");
    	String sql2 = "select * from BASE.PROCEDURES where PROCEDURE_NAME = 'PRUEBA'";
        ResultSet result = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertTrue(result.next());
        String procedureName = result.getString("PROCEDURE_NAME");
        Assertions.assertNotNull(procedureName);        
        
        String sql3 = "SELECT BASE.SHOW_PROCEDURE('testuser','PRUEBA')";
        ResultSet result1 = this.executeStatement(new String[] {sql3},"admin","admin");
        Assertions.assertTrue(result1.next());
        String procedurebody = result1.getString("EXPR$0");
        Assertions.assertNotNull(procedurebody);
        
        String sqlu6 = "drop user testuser";
        this.executeStatement(new String[] {sqlu6},"admin","admin");
    }
    
    
    @Test
    @Tag("collection-tests")
    @DisplayName("Se prueba DELETE_PROCEDURE y su ejecucion.")
    void validateSQL022() throws Exception {
    	String sql0 = "CREATE USER testuser IDENTIFIED BY 'testing'";
    	String sql01 = "GRANT EXECUTE ON TESTUSER TO ADMIN";
    	String sql02 = "GRANT CREATE ON TESTUSER TO ADMIN";
    	String sql03 = "GRANT DROP ON TESTUSER TO ADMIN";
    	this.executeStatement(new String[] {sql0},"admin","admin");
    	this.executeStatement(new String[] {sql01},"admin","admin");
    	this.executeStatement(new String[] {sql02},"admin","admin");
    	this.executeStatement(new String[] {sql03},"admin","admin");
    	String sql1 = "CREATE PROCEDURE testuser.PRUEBA AS BEGIN select * from BASE.COLUMNS; END";
    	this.executeStatement(new String[] {sql1},"admin","admin");
    	String sql2 = "select * from BASE.PROCEDURES where PROCEDURE_NAME = 'PRUEBA'";
        ResultSet result = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertTrue(result.next());
        String procedureName = result.getString("PROCEDURE_NAME");
        Assertions.assertNotNull(procedureName);        
        
        String sql3 = "SELECT BASE.SHOW_PROCEDURE('testuser','PRUEBA')";
        ResultSet result1 = this.executeStatement(new String[] {sql3},"admin","admin");
        Assertions.assertTrue(result1.next());
        String procedurebody = result1.getString("EXPR$0");
        Assertions.assertNotNull(procedurebody);
        
        String sqlu6 = "SELECT BASE.DELETE_PROCEDURE('testuser','PRUEBA')";
        this.executeStatement(new String[] {sqlu6},"admin","admin");
        
        String sqlu7 = "drop user testuser";
        this.executeStatement(new String[] {sqlu7},"admin","admin");
    }
}
