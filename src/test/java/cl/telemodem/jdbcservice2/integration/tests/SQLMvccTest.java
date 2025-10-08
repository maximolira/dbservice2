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
public class SQLMvccTest extends BaseWALTest {
	

	@Test
    @Tag("mvcc-tests")
    @DisplayName("Select, se comprueban campos adicionales de MVCC ")
    void validateSQL001() throws Exception {
		this.executeStatement(new String[] {"CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) PI=ID type='HASHMAP'"},"admin","admin");
		this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (1,'test1',30)"},"admin","admin");
		
		ResultSet result = this.executeStatement(new String[] {"select * from admin.testtable where ID = 1"},"admin","admin");
        Assertions.assertTrue(result.next(), "La tabla no debería estar vacía.");
        Assertions.assertNotNull(result.getString("MVCC_ROW_ID"));
		
		this.executeStatement(new String[] {"DROP TABLE admin.testtable"},"admin","admin");
		Assertions.assertTrue(true);
	}
	
	@Test
    @Tag("mvcc-tests")
    @DisplayName("Select, se comprueban cierre de registro al updatear con MVCC ")
    void validateSQL002() throws Exception {
		this.executeStatement(new String[] {"CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) PI=ID type='HASHMAP'"},"admin","admin");
		this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (1,'test1',30)"},"admin","admin");
		this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (2,'test1',30)"},"admin","admin");
		this.executeStatement(new String[] {"UPDATE admin.testtable set NAME = 'testing' where ID = 2"},"admin","admin");
		
		ResultSet result = this.executeStatement(new String[] {"select count(*) as cantidad from admin.testtable"},"admin","admin");
        Assertions.assertTrue(result.next(), "La tabla no debería estar vacía.");
        Assertions.assertEquals(2,result.getInt("CANTIDAD"));
        
        ResultSet result2 = this.executeStatement(new String[] {"select count(*) as cantidad from admin.testtable WITH(NO_MVCC)"},"admin","admin");
        Assertions.assertTrue(result2.next(), "La tabla no debería estar vacía.");
        Assertions.assertEquals(2,result2.getInt("CANTIDAD"));
		
		this.executeStatement(new String[] {"DROP TABLE admin.testtable"},"admin","admin");
		Assertions.assertTrue(true);
	}
	
	@Test
    @Tag("mvcc-tests")
    @DisplayName("Select, se comprueban cierre de registro al eliminar con MVCC ")
    void validateSQL003() throws Exception {
		this.executeStatement(new String[] {"CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) PI=ID type='HASHMAP'"},"admin","admin");
		this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (1,'test1',30)"},"admin","admin");
		this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (2,'test1',30)"},"admin","admin");
		this.executeStatement(new String[] {"delete from admin.testtable WHERE ID = 2"},"admin","admin");
		
		ResultSet result = this.executeStatement(new String[] {"select count(*) as cantidad from admin.testtable"},"admin","admin");
        Assertions.assertTrue(result.next(), "La tabla no debería estar vacía.");
        Assertions.assertEquals(1,result.getInt("CANTIDAD"));
        
        ResultSet result2 = this.executeStatement(new String[] {"select count(*) as cantidad from admin.testtable WITH(NO_MVCC)"},"admin","admin");
        Assertions.assertTrue(result2.next(), "La tabla no debería estar vacía.");
        Assertions.assertEquals(1,result2.getInt("CANTIDAD"));
		
		this.executeStatement(new String[] {"DROP TABLE admin.testtable"},"admin","admin");
		Assertions.assertTrue(true);
	}
}
