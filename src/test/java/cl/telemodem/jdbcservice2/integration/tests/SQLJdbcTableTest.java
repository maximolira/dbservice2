package cl.telemodem.jdbcservice2.integration.tests;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.ResultSet;
import java.sql.SQLException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.annotation.DirtiesContext.ClassMode;
import org.springframework.test.context.TestPropertySource;

import cl.telemodem.jdbcservice2.integration.BaseSQLTest;
import cl.telemodem.jdbcservice2.integration.BaseWALTest;



@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT)
@DirtiesContext(classMode = ClassMode.AFTER_CLASS)
@TestPropertySource(properties = "spring.profiles.active=test")
public class SQLJdbcTableTest extends BaseWALTest {

	private String resourcesLocation = "C:\\Users\\diego\\Documents\\GitHub\\dbservice2\\src\\main\\resources";
	
	@BeforeEach
	void init() throws ClassNotFoundException, SQLException, IOException, URISyntaxException {
		String sql0 = "CREATE USER testuser IDENTIFIED BY 'testing'";
		this.executeStatement(new String[] {sql0},"admin","admin");
    	String sql1 = "GRANT CREATE ON TESTUSER TO ADMIN";
    	this.executeStatement(new String[] {sql1},"admin","admin");
    	String sql2 = "GRANT DROP ON TESTUSER TO ADMIN";
    	this.executeStatement(new String[] {sql2},"admin","admin");
    	String sql3 = "GRANT INSERT ON TESTUSER TO ADMIN";
    	this.executeStatement(new String[] {sql3},"admin","admin");
    	String sql4 = "GRANT UPDATE ON TESTUSER TO ADMIN";
    	this.executeStatement(new String[] {sql4},"admin","admin");
    	String sql5 = "GRANT DELETE ON TESTUSER TO ADMIN";
    	this.executeStatement(new String[] {sql5},"admin","admin");
    	String sql6 = "GRANT REVOKE ON TESTUSER TO ADMIN";
    	this.executeStatement(new String[] {sql6},"admin","admin");
    	Files.copy(Path.of(resourcesLocation, "test_sqlite.db"), Path.of(getClass().getClassLoader().getResource("test_sqlite.db").toURI()), StandardCopyOption.REPLACE_EXISTING);
	}

	@AfterEach
	void fin() throws ClassNotFoundException, SQLException {
		String sql2 = "drop user testuser";
		this.executeStatement(new String[] {sql2},"admin","admin");
	}
	
    @Test
    @Tag("jdbc-tests")
    @DisplayName("Se registra nuevo datasource y se comprueba desde el catalogo.")
    void validateSQL001() throws Exception {
       
        String dbTestpath = getClass().getClassLoader().getResource("test_sqlite.db").getPath();
        if (dbTestpath.startsWith("/")) {
        	dbTestpath = dbTestpath.substring(1);
        }
        String sql1 = String.format("CALL BASE.REGISTER_SERVICE('test1','%s','sa','admin');",dbTestpath);
    	this.executeStatement(new String[] {sql1},"admin","admin");
    	String sql4 = "select * from BASE.SERVICES";
        ResultSet result = this.executeStatement(new String[] {sql4 },"admin","admin");
        Assertions.assertTrue(result.next());
        String value = result.getString("NAME");
        Assertions.assertNotNull(value);    	
    }
    
    @Test
    @Tag("jdbc-tests")
    @DisplayName("Se registra nuevo datasource y se comprueba desde el catalogo. Luego se hace select sobre una nueva vista externa")
    void validateSQL002() throws Exception {
       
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
        
        String sql7 = "DROP VIEW ADMIN.EXTERNA;";
        this.executeStatement(new String[] {sql7},"admin","admin");
    }
    
    @Test
    @Tag("jdbc-tests")
    @DisplayName("Se registra nuevo datasource y se comprueba desde el catalogo. Luego se hace un DROP VIEW")
    void validateSQL003() throws Exception {
       
        String dbTestpath = getClass().getClassLoader().getResource("test_sqlite.db").getPath();
        if (dbTestpath.startsWith("/")) {
        	dbTestpath = dbTestpath.substring(1);
        }
        String sql1 = String.format("CALL BASE.REGISTER_SERVICE('test3','%s','sa','admin');","jdbc:sqlite:"+dbTestpath);
    	this.executeStatement(new String[] {sql1},"admin","admin");
    	
    	String sql4 = "select * from BASE.SERVICES";
        ResultSet result = this.executeStatement(new String[] {sql4 },"admin","admin");
        Assertions.assertTrue(result.next());
        String value = result.getString("NAME");
        Assertions.assertNotNull(value);    	
        
        String sql5 = "CREATE VIEW ADMIN.EXTERNA3 as SELECT * FROM productos WITH(test3)";
        this.executeStatement(new String[] {sql5},"admin","admin");
        
        
        String sql6 = "select * from ADMIN.EXTERNA3";
        ResultSet result2 = this.executeStatement(new String[] {sql6 },"admin","admin");
        Assertions.assertTrue(result2.next());
        String value2 = result2.getString("SKU");
        Assertions.assertNotNull(value2);    
        
        String sql7 = "DROP VIEW ADMIN.EXTERNA3;";
        this.executeStatement(new String[] {sql7},"admin","admin");
        
        String sql8 = "select * from BASE.TABLES where TABLE_NAME = 'EXTERNA3'";
        ResultSet result3 = this.executeStatement(new String[] {sql8 },"admin","admin");
        Assertions.assertFalse(result3.next());
           
    }
}