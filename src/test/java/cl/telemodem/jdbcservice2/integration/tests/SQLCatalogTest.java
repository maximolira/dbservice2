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
    @DisplayName("Validación de alias INFORMATION_SCHEMA sobre BASE")
    void validateInformationSchemaAlias() throws Exception {
        for (String table : new String[] { "TABLES", "COLUMNS", "SCHEMAS", "SCHEMATA", "CATALOG", "DATATYPES" }) {
            ResultSet rs = this.executeStatement(new String[] {"SELECT * FROM INFORMATION_SCHEMA." + table}, "admin", "admin");
            Assertions.assertTrue(rs.next(), "INFORMATION_SCHEMA." + table + " debería tener filas");
            rs.close();
        }
    }

    @Test
    @Tag("basic-tests")
    @DisplayName("Validación de SP GET_ENV")
    void validateSQL006() throws Exception {
        String sql = "EXECUTE BASE.GET_ENV('JAVA_HOME')";
        ResultSet result = this.executeStatement(new String[] {sql},"admin","admin");
        Assertions.assertTrue(result.next());
        String value = result.getString("ENVNAME");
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
        String sql = "EXECUTE BASE.GET_PROP('logging.level.root')";
        ResultSet result = this.executeStatement(new String[] {sql},"admin","admin");
        Assertions.assertTrue(result.next());
        String value = result.getString("PROPNAME");
        Assertions.assertNotNull(value);
        Assertions.assertNotEquals("", value);
    }
      
    @Test
    @Tag("basic-tests")
    @DisplayName("Validación de funcion JSONPATH")
    void validateSQL019() throws Exception {
        String sql = "SELECT BASE.JSONPATH('{\"test\":2}','$.test') FROM BASE.TABLES";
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
    	String sql02 = "GRANT CREATE_PROCEDURE ON TESTUSER TO ADMIN";
    	this.executeStatement(new String[] {sql0,sql01,sql02},"admin","admin");
    	String sql1 = "CREATE PROCEDURE testuser.PRUEBA AS BEGIN select * from BASE.COLUMNS; END";
    	this.executeStatement(new String[] {sql1},"admin","admin");
    	String sql2 = "select * from BASE.PROCEDURES where PROCEDURE_NAME = 'PRUEBA'";
        ResultSet result = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertTrue(result.next());
        String procedureName = result.getString("PROCEDURE_NAME");
        Assertions.assertNotNull(procedureName);
        String sql3 = "CALL testuser.PRUEBA()";
        ResultSet result1 = this.executeStatement(new String[] {sql3},"admin","admin");
        Assertions.assertTrue(result1.next());
        String value = result1.getString("COLUMN_NAME");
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
    	String sql02 = "GRANT CREATE_PROCEDURE ON TESTUSER TO ADMIN";
    	String sql03 = "GRANT DESCRIBE ON TESTUSER TO ADMIN";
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
        
        String sql3 = "EXECUTE BASE.SHOW_PROCEDURE('testuser','PRUEBA')";
        ResultSet result1 = this.executeStatement(new String[] {sql3},"admin","admin");
        Assertions.assertTrue(result1.next());
        String procedurebody = result1.getString("DESCRIBE");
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
    	String sql02 = "GRANT CREATE_PROCEDURE ON TESTUSER TO ADMIN";
    	String sql03 = "GRANT DROP_PROCEDURE ON TESTUSER TO ADMIN";
    	String sql04 = "GRANT DESCRIBE ON TESTUSER TO ADMIN";
    	this.executeStatement(new String[] {sql0},"admin","admin");
    	this.executeStatement(new String[] {sql01},"admin","admin");
    	this.executeStatement(new String[] {sql02},"admin","admin");
    	this.executeStatement(new String[] {sql03},"admin","admin");
    	this.executeStatement(new String[] {sql04},"admin","admin");
    	String sql1 = "CREATE PROCEDURE testuser.PRUEBA AS BEGIN select * from BASE.COLUMNS; END";
    	this.executeStatement(new String[] {sql1},"admin","admin");
    	String sql2 = "select * from BASE.PROCEDURES where PROCEDURE_NAME = 'PRUEBA'";
        ResultSet result = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertTrue(result.next());
        String procedureName = result.getString("PROCEDURE_NAME");
        Assertions.assertNotNull(procedureName);        
        
        String sql3 = "EXECUTE BASE.SHOW_PROCEDURE('testuser','PRUEBA')";
        ResultSet result1 = this.executeStatement(new String[] {sql3},"admin","admin");
        Assertions.assertTrue(result1.next());
        String procedurebody = result1.getString("DESCRIBE");
        Assertions.assertNotNull(procedurebody);
        
        String sqlu6 = "CALL BASE.DELETE_PROCEDURE('testuser','PRUEBA')";
        this.executeStatement(new String[] {sqlu6},"admin","admin");
        
        String sqlu7 = "drop user testuser";
        this.executeStatement(new String[] {sqlu7},"admin","admin");
    }
    
    @Test
    @Tag("privileges-tests")
    @DisplayName("Se prueba GRANT y REVOKE de privilegios básicos individualmente")
    void validateSQL023() throws Exception {
        // Crear usuario de prueba y tabla
        this.executeStatement(new String[] {"CREATE USER testuser IDENTIFIED BY 'testing'"}, "admin", "admin");

        String sql06 = "GRANT REVOKE ON TESTUSER TO ADMIN";
		this.executeStatement(new String[] {sql06},"admin","admin");
        // Lista de privilegios básicos
        String[] basicPrivileges = {"SELECT", "INSERT", "UPDATE", "DELETE"};
        for (String priv : basicPrivileges) {
            // GRANT individual
            this.executeStatement(new String[] {"GRANT " + priv + " ON TESTUSER TO ADMIN"}, "admin", "admin");

            // Verificar en catálogo
            ResultSet rs = this.executeStatement(new String[] {
                "SELECT * FROM BASE.PRIVILEGES WHERE ON1 = 'TESTUSER' AND TO1 = 'ADMIN' AND PRIVILEGE = '" + priv + "'"
            }, "admin", "admin");
            Assertions.assertTrue(rs.next(), "No se encontró privilegio " + priv);

            // REVOKE individual
            this.executeStatement(new String[] {"REVOKE " + priv + " ON TESTUSER FROM ADMIN"}, "admin", "admin");

            // Validar que desapareció
            ResultSet rs2 = this.executeStatement(new String[] {
                    "SELECT * FROM BASE.PRIVILEGES WHERE ON1 = 'TESTUSER' AND TO1 = 'ADMIN' AND PRIVILEGE = '" + priv + "'"
                }, "admin", "admin");
            Assertions.assertFalse(rs2.next(), "El privilegio " + priv + " no fue revocado correctamente");
        }

        // Cleanup
        this.executeStatement(new String[] {"DROP USER testuser"}, "admin", "admin");
    }

    @Test
    @Tag("privileges-tests")
    @DisplayName("Se prueba GRANT y REVOKE de privilegios DDL individualmente (DROP, ALTER)")
    void validateSQL024() throws Exception {
        this.executeStatement(new String[] {"CREATE USER testuser IDENTIFIED BY 'testing'"}, "admin", "admin");
        
        String sql06 = "GRANT REVOKE ON TESTUSER TO ADMIN";
		this.executeStatement(new String[] {sql06},"admin","admin");
		
        
        String[] ddlPrivileges = {"DROP", "ALTER"};
        for (String priv : ddlPrivileges) {
            this.executeStatement(new String[] {"GRANT " + priv + " ON TESTUSER TO ADMIN"}, "admin", "admin");

            // Verificar en catálogo
            ResultSet rs = this.executeStatement(new String[] {
                "SELECT * FROM BASE.PRIVILEGES WHERE ON1 = 'TESTUSER' AND TO1 = 'ADMIN' AND PRIVILEGE = '" + priv + "'"
            }, "admin", "admin");
            Assertions.assertTrue(rs.next(), "No se encontró privilegio " + priv);

            this.executeStatement(new String[] {"REVOKE " + priv + " ON TESTUSER FROM ADMIN"}, "admin", "admin");

            // Validar que desapareció
            ResultSet rs2 = this.executeStatement(new String[] {
                    "SELECT * FROM BASE.PRIVILEGES WHERE ON1 = 'TESTUSER' AND TO1 = 'ADMIN' AND PRIVILEGE = '" + priv + "'"
                }, "admin", "admin");
            Assertions.assertFalse(rs2.next(), "El privilegio " + priv + " no fue revocado correctamente");
        }

        this.executeStatement(new String[] {"DROP USER testuser"}, "admin", "admin");
    }

    @Test
    @Tag("comment-tests")
    @DisplayName("Validación de COMMENT ON TABLE")
    void validateSQL025() throws Exception {
        this.executeStatement(new String[] {"CREATE TABLE ADMIN.TEST_COMMENT_TABLE (ID INTEGER)"}, "admin", "admin");
        this.executeStatement(new String[] {"COMMENT ON TABLE ADMIN.TEST_COMMENT_TABLE IS 'Tabla de prueba'"}, "admin", "admin");
        ResultSet rs = this.executeStatement(new String[] {
            "SELECT TABLE_COMMENT FROM BASE.TABLES WHERE TABLE_NAME = 'TEST_COMMENT_TABLE'"
        }, "admin", "admin");
        Assertions.assertTrue(rs.next());
        Assertions.assertEquals("Tabla de prueba", rs.getString("TABLE_COMMENT"));

        this.executeStatement(new String[] {"DROP TABLE ADMIN.TEST_COMMENT_TABLE"}, "admin", "admin");
    }

    @Test
    @Tag("comment-tests")
    @DisplayName("Validación de COMMENT ON COLUMN")
    void validateSQL026() throws Exception {
        this.executeStatement(new String[] {"CREATE TABLE ADMIN.TEST_COMMENT_TABLE2 (COLUMNA INTEGER)"}, "admin", "admin");
        this.executeStatement(new String[] {"COMMENT ON COLUMN ADMIN.TEST_COMMENT_TABLE2.COLUMNA IS 'Columna de prueba'"}, "admin", "admin");
        ResultSet rs = this.executeStatement(new String[] {
            "SELECT COLUMN_COMMENT FROM BASE.COLUMNS WHERE TABLE_NAME = 'TEST_COMMENT_TABLE2' AND COLUMN_NAME='COLUMNA'"
        }, "admin", "admin");
        Assertions.assertTrue(rs.next());
        Assertions.assertEquals("Columna de prueba", rs.getString("COLUMN_COMMENT"));
        this.executeStatement(new String[] {"DROP TABLE ADMIN.TEST_COMMENT_TABLE2"}, "admin", "admin");
    }
    
    @Test
    @Tag("privileges-tests")
    @DisplayName("Se prueba GRANT y REVOKE de privilegios EXECUTE y CREATE individualmente")
    void validateSQL027() throws Exception {
        this.executeStatement(new String[] {"CREATE USER testuser IDENTIFIED BY 'testing'"}, "admin", "admin");

        String sql06 = "GRANT REVOKE ON TESTUSER TO ADMIN";
        this.executeStatement(new String[] {sql06},"admin","admin");
        String sql07 = "GRANT DROP ON TESTUSER TO ADMIN";
        this.executeStatement(new String[] {sql07},"admin","admin");
        
        String[] privileges = {"EXECUTE", "CREATE"};
        for (String priv : privileges) {
            this.executeStatement(new String[] {"GRANT " + priv + " ON TESTUSER TO ADMIN"}, "admin", "admin");

            ResultSet rs = this.executeStatement(new String[] {
                "SELECT * FROM BASE.PRIVILEGES WHERE ON1 = 'TESTUSER' AND TO1 = 'ADMIN' AND PRIVILEGE = '" + priv + "'"
            }, "admin", "admin");
            Assertions.assertTrue(rs.next(), "No se encontró privilegio " + priv);

            this.executeStatement(new String[] {"REVOKE " + priv + " ON TESTUSER FROM ADMIN"}, "admin", "admin");

            ResultSet rs2 = this.executeStatement(new String[] {
                "SELECT * FROM BASE.PRIVILEGES WHERE ON1 = 'TESTUSER' AND TO1 = 'ADMIN' AND PRIVILEGE = '" + priv + "'"
            }, "admin", "admin");
            Assertions.assertFalse(rs2.next(), "El privilegio " + priv + " no fue revocado correctamente");
        }

        this.executeStatement(new String[] {"DROP USER testuser"}, "admin", "admin");
    }

    @Test
    @Tag("privileges-tests")
    @DisplayName("Se prueba GRANT/REVOKE de privilegios en múltiples usuarios")
    void validateSQL028() throws Exception {
        this.executeStatement(new String[] {"CREATE USER user1 IDENTIFIED BY 'pwd1'"}, "admin", "admin");
        this.executeStatement(new String[] {"CREATE USER user2 IDENTIFIED BY 'pwd2'"}, "admin", "admin");

        String sql06 = "GRANT REVOKE ON USER1 TO ADMIN";
        this.executeStatement(new String[] {sql06},"admin","admin");
        
        String sql07 = "GRANT REVOKE ON USER2 TO ADMIN";
        this.executeStatement(new String[] {sql07},"admin","admin");
        
        
        
        String[] users = {"USER1", "USER2"};
        String priv = "SELECT";

        for (String user : users) {
            this.executeStatement(new String[] {"GRANT " + priv + " ON "+ user + " TO ADMIN"}, "admin", "admin");

            ResultSet rs = this.executeStatement(new String[] {
                "SELECT * FROM BASE.PRIVILEGES WHERE TO1 = 'ADMIN' AND ON1 = '" + user + "' AND PRIVILEGE = '" + priv + "'"
            }, "admin", "admin");
            Assertions.assertTrue(rs.next(), "No se encontró privilegio en " + user);

            this.executeStatement(new String[] {"REVOKE " + priv + " ON " + user + " from admin"}, "admin", "admin");

            ResultSet rs2 = this.executeStatement(new String[] {
                "SELECT * FROM BASE.PRIVILEGES WHERE TO1 = 'ADMIN' AND ON1 = '" + user + "' AND PRIVILEGE = '" + priv + "'"
            }, "admin", "admin");
            Assertions.assertFalse(rs2.next(), "El privilegio no fue revocado en " + user);
        }

        this.executeStatement(new String[] {"DROP USER user1" }, "admin", "admin");
        this.executeStatement(new String[] {"DROP USER user2" }, "admin", "admin");
    }

    @Test
    @Tag("privileges-tests")
    @DisplayName("INSERT desde usuario con GRANT y verificación de REVOKE")
    void validateSQL029() throws Exception {
        // Crear usuario y tabla
        this.executeStatement(new String[] {"CREATE USER testuser IDENTIFIED BY 'testing'",}, "admin", "admin");

        this.executeStatement(new String[] {"GRANT CREATE ON TESTUSER TO ADMIN"}, "admin", "admin");
        this.executeStatement(new String[] {"GRANT SELECT ON TESTUSER TO ADMIN"}, "admin", "admin");
        this.executeStatement(new String[] {"GRANT DROP ON TESTUSER TO ADMIN"}, "admin", "admin");
        this.executeStatement(new String[] {"GRANT REVOKE ON TESTUSER TO ADMIN"}, "admin", "admin");
        this.executeStatement(new String[] {"GRANT INSERT ON TESTUSER to ADMIN"}, "admin", "admin");
        
        this.executeStatement(new String[] {"CREATE TABLE TESTUSER.TEST_CRUD (ID INTEGER, NAME VARCHAR(50))"}, "admin", "admin");
        
       
        this.executeStatement(new String[] {"INSERT INTO TESTUSER.TEST_CRUD (ID, NAME) VALUES (1, 'Juan')"}, "admin", "admin");

        // Verificar en la tabla
        ResultSet rs = this.executeStatement(new String[] {"SELECT * FROM TESTUSER.TEST_CRUD WHERE ID=1"}, "admin", "admin");
        Assertions.assertTrue(rs.next());
        Assertions.assertEquals("Juan", rs.getString("NAME"));

        // Revocar INSERT
        this.executeStatement(new String[] {"REVOKE INSERT ON TESTUSER FROM ADMIN"}, "admin", "admin");

        // Intento de INSERT debe fallar
        Assertions.assertThrows(Exception.class, () -> {
            this.executeStatement(new String[] {"INSERT INTO TESTUSER.TEST_CRUD (ID, NAME) VALUES (2, 'Pedro')"}, "admin", "admin");
        });

        // Cleanup
        this.executeStatement(new String[] {"DROP TABLE TESTUSER.TEST_CRUD"}, "admin", "admin");
        this.executeStatement(new String[] {"DROP USER testuser"}, "admin", "admin");
    }

    
    @Test
    @Tag("collection-tests")
    @DisplayName("Se prueba CREATE PROCEDURE con parametros y su ejecucion.")
    void validateSQL030() throws Exception {
    	String sql0 = "CREATE USER testuser IDENTIFIED BY 'testing'";
    	String sql01 = "GRANT EXECUTE ON TESTUSER TO ADMIN";
    	String sql02 = "GRANT CREATE_PROCEDURE ON TESTUSER TO ADMIN";
    	this.executeStatement(new String[] {sql0,sql01,sql02},"admin","admin");
    	String sql1 = "CREATE PROCEDURE testuser.PRUEBA(tablename VARCHAR) AS BEGIN select * from BASE.COLUMNS where TABLE_NAME = @tablename; END";
    	this.executeStatement(new String[] {sql1},"admin","admin");
    	String sql2 = "select * from BASE.PROCEDURES where PROCEDURE_NAME = 'PRUEBA'";
        ResultSet result = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertTrue(result.next());
        String procedureName = result.getString("PROCEDURE_NAME");
        Assertions.assertNotNull(procedureName);
        String sql3 = "CALL testuser.PRUEBA('TABLES')";
        ResultSet result1 = this.executeStatement(new String[] {sql3},"admin","admin");
        Assertions.assertTrue(result1.next());
        String value = result1.getString("TABLE_NAME");
        Assertions.assertNotNull(value);
        String sqlu6 = "drop user testuser";
        this.executeStatement(new String[] {sqlu6},"admin","admin");
    }
    
    @Test
    @Tag("basic-tests")
    @DisplayName("Validación de SP MEMORY_USAGE")
    void validateSQL031() throws Exception {
        String sql = "EXECUTE BASE.MEMORY_USAGE()";
        ResultSet result = this.executeStatement(new String[] {sql},"admin","admin");
        Assertions.assertTrue(result.next());
        String value = result.getString("FREE_MEMORY_MB");
        Assertions.assertNotNull(value);
        Assertions.assertNotEquals("", value);
    }
    @Test
    @Tag("basic-tests")
    @DisplayName("Validación de SP DISK_USAGE")
    void validateSQL032() throws Exception {
        String sql = "EXECUTE BASE.DISK_USAGE()";
        ResultSet result = this.executeStatement(new String[] {sql},"admin","admin");
        Assertions.assertTrue(result.next());
        String value = result.getString("FREE_DISK_GB");
        Assertions.assertNotNull(value);
        Assertions.assertNotEquals("", value);
    }
    
    @Test
    @Tag("basic-tests")
    @DisplayName("Validación de SQL SELECT en BASE.TABLES")
    void validateSQL033() throws Exception {
        String sql = "select * from BASE.COLUMNS c, BASE.TABLES t where c.TABLE_NAME = t.TABLE_NAME";
        ResultSet result = this.executeStatement(new String[] {sql},"admin","admin");
        Assertions.assertTrue(result.next());
    }
    
    @Test
    @Tag("basic-tests")
    @DisplayName("Validación de SQL SELECT en BASE.TABLES, se ejecuta con DESCRIBE para ver mas logs")
    void validateSQL034() throws Exception {
        String sql = "DESCRIBE SELECT * FROM BASE.TABLES";
        ResultSet result = this.executeStatement(new String[] {sql},"admin","admin");
        Assertions.assertTrue(result.next());
        
        String sql2 = "select * from BASE.STATISTICS";
        ResultSet result2 = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertTrue(result2.next());
        
    }
    
    @Test
    @Tag("basic-tests")
    @DisplayName("Validación de funcion XPATH erroneo")
    void validateSQL035() throws Exception {
        String sql = "SELECT BASE.XPATH('no es un XML','/root/person[1]/name') FROM BASE.TABLES";
        ResultSet result = this.executeStatement(new String[] {sql},"admin","admin");
        Assertions.assertTrue(result.next());
        String value = result.getString("EXPR$0");
        Assertions.assertNull(value);
    }
    
    @Test
    @Tag("basic-tests")
    @DisplayName("Validación de funcion JSONPATH vacio")
    void validateSQL036() throws Exception {
    	String sql = "SELECT BASE.JSONPATH('','') FROM BASE.TABLES";
    	ResultSet result = this.executeStatement(new String[] {sql},"admin","admin");
        Assertions.assertTrue(result.next());
        String value = result.getString("EXPR$0");
        Assertions.assertNull(value);
    }
    
    @Test
    @Tag("basic-tests")
    @DisplayName("Validación de function TO_DATE")
    void validateSQL037() throws Exception {
        String sql = "SELECT BASE.TO_DATE('2025-09-11', 'yyyy-MM-dd')";
        ResultSet result = this.executeStatement(new String[] {sql},"admin","admin");
        Assertions.assertTrue(result.next());
        String value = result.getString("EXPR$0");
        Assertions.assertNotNull(value);   
    }

    @Test
    @Tag("basic-tests")
    @DisplayName("Validación de function TO_TIMESTAMP")
    void validateSQL038() throws Exception {
        String sql = "SELECT BASE.TO_TIMESTAMP('2025-09-11 15:30:45', 'yyyy-MM-dd HH:mm:ss')";
        ResultSet result = this.executeStatement(new String[] {sql},"admin","admin");
        Assertions.assertTrue(result.next());
        String value = result.getString("EXPR$0");
        Assertions.assertNotNull(value);   
    }

  
    @Test
    @Tag("collection-tests")
    @DisplayName("Se prueba CREATE PROCEDURE y su ejecucion. Luego de elimina con DROP PROCEDURE")
    void validateSQL039() throws Exception {
    	String sql0 = "CREATE USER testuser IDENTIFIED BY 'testing'";
    	String sql01 = "GRANT EXECUTE ON TESTUSER TO ADMIN";
    	String sql02 = "GRANT CREATE_PROCEDURE ON TESTUSER TO ADMIN";
    	String sql04 = "GRANT DROP_PROCEDURE ON TESTUSER TO ADMIN";
    	this.executeStatement(new String[] {sql0,sql01,sql02,sql04},"admin","admin");
    	String sql1 = "CREATE PROCEDURE testuser.PRUEBA AS BEGIN select * from BASE.COLUMNS; END";
    	this.executeStatement(new String[] {sql1},"admin","admin");
    	String sql2 = "select * from BASE.PROCEDURES where PROCEDURE_NAME = 'PRUEBA'";
        ResultSet result = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertTrue(result.next());
        String procedureName = result.getString("PROCEDURE_NAME");
        Assertions.assertNotNull(procedureName);
        String sql3 = "CALL testuser.PRUEBA()";
        ResultSet result1 = this.executeStatement(new String[] {sql3},"admin","admin");
        Assertions.assertTrue(result1.next());
        String value = result1.getString("COLUMN_NAME");
        Assertions.assertNotNull(value);
        
        this.executeStatement(new String[] {"DROP PROCEDURE testuser.PRUEBA;"},"admin","admin");
        String sql4 = "select * from BASE.PROCEDURES where PROCEDURE_NAME = 'PRUEBA'";
        ResultSet result2 = this.executeStatement(new String[] {sql4},"admin","admin");
        Assertions.assertFalse(result2.next());

        String sqlu6 = "drop user testuser";
        this.executeStatement(new String[] {sqlu6},"admin","admin");
    }
    
    
    @Test
    @Tag("collection-tests")
    @DisplayName("Se prueba CREATE PROCEDURE y su ejecucion. Luego de elimina con el SP BASE.DELETE_PROCEDURE")
    void validateSQL040() throws Exception {
    	String sql0 = "CREATE USER testuser IDENTIFIED BY 'testing'";
    	String sql01 = "GRANT EXECUTE ON TESTUSER TO ADMIN";
    	String sql02 = "GRANT CREATE_PROCEDURE ON TESTUSER TO ADMIN";
    	String sql04 = "GRANT DROP_PROCEDURE ON TESTUSER TO ADMIN";
    	this.executeStatement(new String[] {sql0,sql01,sql02,sql04},"admin","admin");
    	String sql1 = "CREATE PROCEDURE testuser.PRUEBA AS BEGIN select * from BASE.COLUMNS; END";
    	this.executeStatement(new String[] {sql1},"admin","admin");
    	String sql2 = "select * from BASE.PROCEDURES where PROCEDURE_NAME = 'PRUEBA'";
        ResultSet result = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertTrue(result.next());
        String procedureName = result.getString("PROCEDURE_NAME");
        Assertions.assertNotNull(procedureName);
        String sql3 = "CALL testuser.PRUEBA()";
        ResultSet result1 = this.executeStatement(new String[] {sql3},"admin","admin");
        Assertions.assertTrue(result1.next());
        String value = result1.getString("COLUMN_NAME");
        Assertions.assertNotNull(value);
        
        this.executeStatement(new String[] {"CALL BASE.DELETE_PROCEDURE('testuser','prueba');"},"admin","admin");
        String sql4 = "select * from BASE.PROCEDURES where PROCEDURE_NAME = 'PRUEBA'";
        ResultSet result2 = this.executeStatement(new String[] {sql4},"admin","admin");
        Assertions.assertFalse(result2.next());

        String sqlu6 = "drop user testuser";
        this.executeStatement(new String[] {sqlu6},"admin","admin");
    }
    
    
    @Test
    @Tag("basic-tests")
    @DisplayName("Validación de function CURRENT_TMSTMP")
    void validateSQL041() throws Exception {
        String sql = "SELECT BASE.CURRENT_TMSTMP()";
        ResultSet result = this.executeStatement(new String[] {sql},"admin","admin");
        Assertions.assertTrue(result.next());
        String value = result.getString("EXPR$0");
        Assertions.assertNotNull(value);   
    }
    
    @Test
    @Tag("basic-tests")
    @DisplayName("Validación de SQL SELECT en BASE.TABLES con QUOTES")
    void validateSQL042() throws Exception {
        String sql = "SELECT * FROM \"BASE.TABLES\"";
        ResultSet result = this.executeStatement(new String[] {sql},"admin","admin");
        Assertions.assertTrue(result.next());
    }
}
