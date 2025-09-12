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
public class SQLDatatypesTest extends BaseSQLTest {

	@Test
    @Tag("datatypes-tests")
    @DisplayName("Crea tabla con campo como INTEGER y luego lo comprueba")
    void validateSQL001() throws Exception {
		this.executeStatement(new String[] {"CREATE TABLE admin.testtable(ID INTEGER) PI=ID type='HASHMAP'"},"admin","admin");
		this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID) values (1)"},"admin","admin");
		ResultSet result = this.executeStatement(new String[] {"select * from admin.testtable where ID = 1"},"admin","admin");
        Assertions.assertTrue(result.next(), "La tabla no debería estar vacía.");
        Assertions.assertEquals(1,result.getInt("ID"));
        this.executeStatement(new String[] {"DROP TABLE admin.testtable"},"admin","admin");
		Assertions.assertTrue(true);
    }
	
	@Test
    @Tag("datatypes-tests")
    @DisplayName("Crea tabla con campo como VARCHAR y luego lo comprueba")
    void validateSQL002() throws Exception {
		this.executeStatement(new String[] {"CREATE TABLE admin.testtable(ID VARCHAR) PI=ID type='HASHMAP'"},"admin","admin");
		this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID) values ('testing')"},"admin","admin");
		ResultSet result = this.executeStatement(new String[] {"select * from admin.testtable where ID = 'testing'"},"admin","admin");
        Assertions.assertTrue(result.next(), "La tabla no debería estar vacía.");
        Assertions.assertEquals("testing",result.getString("ID"));
        this.executeStatement(new String[] {"DROP TABLE admin.testtable"},"admin","admin");
		Assertions.assertTrue(true);
    }
	

	@Test
    @Tag("datatypes-tests")
    @DisplayName("Crea tabla con campo como DECIMAL y luego lo comprueba")
    void validateSQL003() throws Exception {
		this.executeStatement(new String[] {"CREATE TABLE admin.testtable(ID DECIMAL) PI=ID type='HASHMAP'"},"admin","admin");
		this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID) values (123)"},"admin","admin");
		ResultSet result = this.executeStatement(new String[] {"select * from admin.testtable where ID = 123"},"admin","admin");
        Assertions.assertTrue(result.next(), "La tabla no debería estar vacía.");
        Assertions.assertEquals(123D,result.getDouble("ID"));
        this.executeStatement(new String[] {"DROP TABLE admin.testtable"},"admin","admin");
		Assertions.assertTrue(true);
    }
	
	@Test
    @Tag("datatypes-tests")
    @DisplayName("Crea tabla con campo como BOOLEAN y luego lo comprueba")
    void validateSQL004() throws Exception {
		this.executeStatement(new String[] {"CREATE TABLE admin.testtable(ID BOOLEAN) PI=ID type='HASHMAP'"},"admin","admin");
		this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID) values (true)"},"admin","admin");
		ResultSet result = this.executeStatement(new String[] {"select * from admin.testtable where ID = true"},"admin","admin");
        Assertions.assertTrue(result.next(), "La tabla no debería estar vacía.");
        Assertions.assertEquals(true,result.getBoolean("ID"));
        this.executeStatement(new String[] {"DROP TABLE admin.testtable"},"admin","admin");
		Assertions.assertTrue(true);
    }
	
	@Test
    @Tag("datatypes-tests")
    @DisplayName("Crea tabla con campo como DATE y luego lo comprueba")
    void validateSQL005() throws Exception {
		this.executeStatement(new String[] {"CREATE TABLE admin.testtable(ID DATE) PI=ID type='HASHMAP'"},"admin","admin");
		this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID) values (Cast('2025-09-09' as DATE))"},"admin","admin");
		ResultSet result = this.executeStatement(new String[] {"select * from admin.testtable;"},"admin","admin");
        Assertions.assertTrue(result.next(), "La tabla no debería estar vacía.");
        Assertions.assertEquals(java.sql.Date.valueOf("2025-09-09"),result.getDate("ID"));     
        ResultSet result2 = this.executeStatement(new String[] {"select * from admin.testtable where ID = Cast('2025-09-09' as DATE);"},"admin","admin");
        Assertions.assertTrue(result2.next(), "La tabla no debería estar vacía.");
        Assertions.assertEquals(java.sql.Date.valueOf("2025-09-09"),result2.getDate("ID"));
        this.executeStatement(new String[] {"DROP TABLE admin.testtable"},"admin","admin");
		Assertions.assertTrue(true);
    }
	
	@Test
    @Tag("datatypes-tests")
    @DisplayName("Crea tabla con campo como TIMESTAMP y luego lo comprueba")
    void validateSQL006() throws Exception {
		this.executeStatement(new String[] {"CREATE TABLE admin.testtable(ID TIMESTAMP) PI=ID type='HASHMAP'"},"admin","admin");
		this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID) values (Cast('2025-09-11 11:20:00' as TIMESTAMP))"},"admin","admin");
		ResultSet result = this.executeStatement(new String[] {"select * from admin.testtable;"},"admin","admin");
        Assertions.assertTrue(result.next(), "La tabla no debería estar vacía.");
        Assertions.assertEquals(java.sql.Timestamp.valueOf("2025-09-11 11:20:00"),result.getTimestamp("ID"));
        
        ResultSet result2 = this.executeStatement(new String[] {"select * from admin.testtable where ID = Cast('2025-09-11 11:20:00' as TIMESTAMP);"},"admin","admin");
        Assertions.assertTrue(result2.next(), "La tabla no debería estar vacía.");
        Assertions.assertEquals(java.sql.Timestamp.valueOf("2025-09-11 11:20:00"),result2.getTimestamp("ID"));
        
        this.executeStatement(new String[] {"DROP TABLE admin.testtable"},"admin","admin");
		Assertions.assertTrue(true);
    }
	
	@Test
    @Tag("datatypes-tests")
    @DisplayName("Crea tabla con campo como DATE usando TO_DATE y luego lo comprueba")
    void validateSQL007() throws Exception {
		this.executeStatement(new String[] {"CREATE TABLE admin.testtable(ID DATE) PI=ID type='HASHMAP'"},"admin","admin");
		this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID) values (Cast('2025-09-09' as DATE))"},"admin","admin");
		ResultSet result = this.executeStatement(new String[] {"select * from admin.testtable;"},"admin","admin");
        Assertions.assertTrue(result.next(), "La tabla no debería estar vacía.");
        Assertions.assertEquals(java.sql.Date.valueOf("2025-09-09"),result.getDate("ID"));     
        ResultSet result2 = this.executeStatement(new String[] {"select * from admin.testtable where ID = BASE.TO_DATE('2025-09-09', 'yyyy-MM-dd');"},"admin","admin");
        Assertions.assertTrue(result2.next(), "La tabla no debería estar vacía.");
        Assertions.assertEquals(java.sql.Date.valueOf("2025-09-09"),result2.getDate("ID"));
        this.executeStatement(new String[] {"DROP TABLE admin.testtable"},"admin","admin");
		Assertions.assertTrue(true);
    }
	
	@Test
    @Tag("datatypes-tests")
    @DisplayName("Crea tabla con campo como TIMESTAMP y luego lo comprueba con TO_TIMESTAMP")
    void validateSQL008() throws Exception {
		this.executeStatement(new String[] {"CREATE TABLE admin.testtable(ID TIMESTAMP) PI=ID type='HASHMAP'"},"admin","admin");
		this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID) values (Cast('2025-09-11 11:20:00' as TIMESTAMP))"},"admin","admin");
		ResultSet result = this.executeStatement(new String[] {"select * from admin.testtable;"},"admin","admin");
        Assertions.assertTrue(result.next(), "La tabla no debería estar vacía.");
        Assertions.assertEquals(java.sql.Timestamp.valueOf("2025-09-11 11:20:00"),result.getTimestamp("ID"));
        
        ResultSet result2 = this.executeStatement(new String[] {"select * from admin.testtable where ID = BASE.TO_TIMESTAMP('2025-09-11 11:20:00','yyyy-MM-dd HH:mm:ss');"},"admin","admin");
        Assertions.assertTrue(result2.next(), "La tabla no debería estar vacía.");
        Assertions.assertEquals(java.sql.Timestamp.valueOf("2025-09-11 11:20:00"),result2.getTimestamp("ID"));
        
        this.executeStatement(new String[] {"DROP TABLE admin.testtable"},"admin","admin");
		Assertions.assertTrue(true);
    }
	
	@Test
    @Tag("datatypes-tests")
    @DisplayName("Crea tabla con campo como DATE inserta usando TO_DATE y luego lo comprueba")
    void validateSQL009() throws Exception {
		this.executeStatement(new String[] {"CREATE TABLE admin.testtable(ID DATE) PI=ID type='HASHMAP'"},"admin","admin");
		this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID) values (BASE.TO_DATE('2025-09-09', 'yyyy-MM-dd'))"},"admin","admin");
		ResultSet result = this.executeStatement(new String[] {"select * from admin.testtable;"},"admin","admin");
        Assertions.assertTrue(result.next(), "La tabla no debería estar vacía.");
        Assertions.assertEquals(java.sql.Date.valueOf("2025-09-09"),result.getDate("ID"));     
        ResultSet result2 = this.executeStatement(new String[] {"select * from admin.testtable where ID = BASE.TO_DATE('2025-09-09', 'yyyy-MM-dd');"},"admin","admin");
        Assertions.assertTrue(result2.next(), "La tabla no debería estar vacía.");
        Assertions.assertEquals(java.sql.Date.valueOf("2025-09-09"),result2.getDate("ID"));
        this.executeStatement(new String[] {"DROP TABLE admin.testtable"},"admin","admin");
		Assertions.assertTrue(true);
    }
	
	@Test
    @Tag("datatypes-tests")
    @DisplayName("Crea tabla con campo como TIMESTAMP inserta usando TO_TIMESTAMP y luego lo comprueba con TO_TIMESTAMP")
    void validateSQL010() throws Exception {
		this.executeStatement(new String[] {"CREATE TABLE admin.testtable(ID TIMESTAMP) PI=ID type='HASHMAP'"},"admin","admin");
		this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID) values (BASE.TO_TIMESTAMP('2025-09-11 11:20:00','yyyy-MM-dd HH:mm:ss'))"},"admin","admin");
		ResultSet result = this.executeStatement(new String[] {"select * from admin.testtable;"},"admin","admin");
        Assertions.assertTrue(result.next(), "La tabla no debería estar vacía.");
        Assertions.assertEquals(java.sql.Timestamp.valueOf("2025-09-11 11:20:00"),result.getTimestamp("ID"));
        
        ResultSet result2 = this.executeStatement(new String[] {"select * from admin.testtable where ID = BASE.TO_TIMESTAMP('2025-09-11 11:20:00','yyyy-MM-dd HH:mm:ss');"},"admin","admin");
        Assertions.assertTrue(result2.next(), "La tabla no debería estar vacía.");
        Assertions.assertEquals(java.sql.Timestamp.valueOf("2025-09-11 11:20:00"),result2.getTimestamp("ID"));
        
        this.executeStatement(new String[] {"DROP TABLE admin.testtable"},"admin","admin");
		Assertions.assertTrue(true);
    }
	
	@Test
    @Tag("datatypes-tests")
    @DisplayName("Crea tabla con campo como DATE lo inserta con Cast regular y luego la obtiene en char con TO_CHAR")
    void validateSQL011() throws Exception {
		this.executeStatement(new String[] {"CREATE TABLE admin.testtable(ID DATE) PI=ID type='HASHMAP'"},"admin","admin");
		this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID) values (Cast('2025-09-09' as DATE))"},"admin","admin");
		
		ResultSet result = this.executeStatement(new String[] {"select BASE.TO_CHAR(ID,'yyyyMMdd') as fecha from admin.testtable;"},"admin","admin");
        Assertions.assertTrue(result.next(), "La tabla no debería estar vacía.");
        Assertions.assertEquals("20250909",result.getString("FECHA"));     

        this.executeStatement(new String[] {"DROP TABLE admin.testtable"},"admin","admin");
		Assertions.assertTrue(true);
    }
	
	
	@Test
    @Tag("datatypes-tests")
    @DisplayName("Crea tabla con campo como TIMESTAMP y luego lo obtiene con formato usando TO_CHAR")
    void validateSQL012() throws Exception {
		this.executeStatement(new String[] {"CREATE TABLE admin.testtable(ID TIMESTAMP) PI=ID type='HASHMAP'"},"admin","admin");
		this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID) values (Cast('2025-09-11 11:20:00' as TIMESTAMP))"},"admin","admin");
		
		ResultSet result = this.executeStatement(new String[] {"select BASE.TO_CHAR(ID,'yyyyMMddHHmmss') as fecha from admin.testtable;"},"admin","admin");
        Assertions.assertTrue(result.next(), "La tabla no debería estar vacía.");
        Assertions.assertEquals("20250911112000",result.getString("FECHA"));
        
        this.executeStatement(new String[] {"DROP TABLE admin.testtable"},"admin","admin");
		Assertions.assertTrue(true);
    }
	
}
