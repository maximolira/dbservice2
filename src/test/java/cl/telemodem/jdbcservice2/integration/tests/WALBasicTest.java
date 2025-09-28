package cl.telemodem.jdbcservice2.integration.tests;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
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
public class WALBasicTest extends BaseWALTest {

	@Test
    @Tag("wal-tests")
    @DisplayName("Validación de creacion y eliminacion de usuario con el WAL prendido")
    void validateSQL001() throws Exception {
		String sql0 = "CREATE USER testuser IDENTIFIED BY 'testing'";
    	this.executeStatement(new String[] {sql0},"admin","admin");
    	Thread.sleep(3000);
        String sql = "SELECT * FROM BASE.SCHEMAS WHERE TABLE_SCHEM = 'TESTUSER'";
        ResultSet result = this.executeStatement(new String[] {sql},"admin","admin");
        Assertions.assertTrue(result.next(), "El ResultSet está vacío.");
        String name = result.getString("TABLE_CAT");
        Assertions.assertEquals("BASE", name);
        Assertions.assertFalse(result.next());
        result.close();
        
        String sql1 = "DROP USER testuser";
    	this.executeStatement(new String[] {sql1},"admin","admin");
    	Thread.sleep(3000);
    	String sql2 = "SELECT * FROM BASE.SCHEMAS WHERE TABLE_SCHEM = 'TESTUSER'";
        ResultSet result2 = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertFalse(result2.next(), "El usuario no se elimino?.");
    }
	

    @Test
    @Tag("wal-tests")
    @DisplayName("Se prueba CREATE PROCEDURE con parametros y su ejecucion.luego ROLLBACK")
    void validateSQL002() throws Exception {
    	    	
        String sqlct = "CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) PI=ID type='HASHMAP'";
        this.executeStatement(new String[] {sqlct},"admin","admin");
        
    	String sql1 = "CREATE PROCEDURE admin.PRUEBA(tablename VARCHAR) AS BEGIN INSERT INTO admin.testtable(ID,NAME,AGE) values (1,@tablename,31);INSERT INTO admin.testtable(ID,NAME,AGE) values (uno,'test',31); END";
    	this.executeStatement(new String[] {sql1},"admin","admin");
    	
        String sql3 = "CALL admin.PRUEBA('TABLES')";
        this.executeStatement(new String[] {sql3},"admin","admin");
        
        String sql = "SELECT * FROM admin.testtable";
    	ResultSet result = this.executeStatement(new String[] {sql},"admin","admin");
        Assertions.assertFalse(result.next());
           
        String sqlu6 = "drop table admin.testtable";
        this.executeStatement(new String[] {sqlu6},"admin","admin");
    }
    
    @Test
    @Tag("wal-tests")
    @DisplayName("Se prueba CREATE PROCEDURE con parametros y su ejecucion con Error y se comprueba ROLLBACK.")
    void validateSQL003() throws Exception {
    	String table = "admin.testtable2_"+randomAlphaString(4);
    	String spname = "admin.PRUEBA2_"+randomAlphaString(3);
    	this.executeStatement(new String[] {"CREATE TABLE "+table+"(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) PI=ID type='HASHMAP'"},"admin","admin");
    	String sql1 = "CREATE PROCEDURE "+spname+"(tablename VARCHAR) AS BEGIN INSERT INTO "+table+"(ID,NAME,AGE) values (1,@tablename,31);INSERT INTO "+table+"(ID,NAME,AGE) values (uno,'test',31); END";
    	this.executeStatement(new String[] {sql1},"admin","admin");
    	this.executeStatement(new String[] {"CALL "+spname+"('TABLES')"},"admin","admin");
    	String sql2 = "select * from "+table;
        ResultSet result = this.executeStatement(new String[] {sql2},"admin","admin");
        Assertions.assertFalse(result.next());
        
        String sqlu6 = "drop table "+table;
        this.executeStatement(new String[] {sqlu6},"admin","admin");
    }
    
    @Test
    @Tag("wal-tests")
    @DisplayName("Se prueba a exportar un snapshot y luego a cargarlo con BASE.LOAD_SNAPSHOT")
    void validateSQL004() throws Exception {
    	this.executeStatement(new String[] {"CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) PI=ID type='HASHMAP'"},"admin","admin");
    	
    	this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (1,'test1',30)"},"admin","admin");
    	this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (2,'test1',30)"},"admin","admin");
    	this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (3,'test1',30)"},"admin","admin");
    	
    	this.executeStatement(new String[] {"EXECUTE BASE.SAVE_SNAPSHOT('c:\\\\tmp\\\\catalog-snapshots-testing.zip')"},"admin","admin");
    	Path snapshotFile = Paths.get("c:\\\\tmp\\\\catalog-snapshots-testing.zip");
        Assertions.assertTrue(Files.exists(snapshotFile),"El archivo de snapshot no fue generado en la ruta esperada: " + snapshotFile);
        
        String sql3 = "drop table admin.testtable";
        this.executeStatement(new String[] {sql3},"admin","admin");
        Assertions.assertTrue(true);
    }
    
    @Test
    @Tag("wal-tests")
    @DisplayName("Se prueba a exportar un snapshot con BASE.SAVE_SNAPSHOT")
    void validateSQL005() throws Exception {
    	this.executeStatement(new String[] {"CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) PI=ID type='HASHMAP'"},"admin","admin");
    	
    	this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (1,'test1',30)"},"admin","admin");
    	this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (2,'test1',30)"},"admin","admin");
    	this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (3,'test1',30)"},"admin","admin");
    	
    	this.executeStatement(new String[] {"EXECUTE BASE.SAVE_SNAPSHOT('c:\\\\tmp\\\\catalog-snapshots-testing.zip')"},"admin","admin");
    	Path snapshotFile = Paths.get("c:\\\\tmp\\\\catalog-snapshots-testing.zip");
        Assertions.assertTrue(Files.exists(snapshotFile),"El archivo de snapshot no fue generado en la ruta esperada: " + snapshotFile);
        
        this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (4,'test2',30)"},"admin","admin");
        
        this.executeStatement(new String[] {"EXECUTE BASE.LOAD_SNAPSHOT('c:\\\\tmp\\\\catalog-snapshots-testing.zip')"},"admin","admin");
        
        
        String sql = "SELECT * FROM admin.testtable where ID = 4";
        ResultSet result = this.executeStatement(new String[] {sql},"admin","admin");
        Assertions.assertTrue(result.next());
        String value = result.getString("NAME");
        Assertions.assertEquals("test2",value);   
        
        String sql3 = "drop table admin.testtable";
        this.executeStatement(new String[] {sql3},"admin","admin");
        Assertions.assertTrue(true);
    }
    
    @Test
    @Tag("wal-tests")
    @DisplayName("Se prueba aumento de indice OFFSET en SCHEMAS , cuando se hace query")
    void validateSQL006() throws Exception {
    	this.executeStatement(new String[] {"CREATE TABLE admin.testtable(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) PI=ID type='HASHMAP'"},"admin","admin");
    	String sql = "SELECT * FROM base.schemas where TABLE_SCHEM = 'ADMIN'";
        ResultSet result = this.executeStatement(new String[] {sql},"admin","admin");
        Assertions.assertTrue(result.next());
        Long value1 = Long.valueOf(result.getString("SCHEM_LAST_OFFSET").toString());
        this.executeStatement(new String[] {"INSERT INTO admin.testtable(ID,NAME,AGE) values (1,'test1',30)"},"admin","admin");
        
        ResultSet result2 = this.executeStatement(new String[] {sql},"admin","admin");
        Assertions.assertTrue(result2.next());
        Long value2 = Long.valueOf(result2.getString("SCHEM_LAST_OFFSET").toString());
        
        Assertions.assertTrue(value2 > value1);
        
        String sql3 = "drop table admin.testtable";
        this.executeStatement(new String[] {sql3},"admin","admin");
        Assertions.assertTrue(true);
    }
    
    @Test
    @Tag("wal-tests")
    @DisplayName("Se executa CRUD sobre tabla BIN y luego BASE.COMPACT. Se verificca que los registros permanezcan, tanto con MVCC como sin MVCC")
    void validateSQL007() throws Exception {
    	String table = "admin.testtableWBT7_"+randomAlphaString(4);
    	String sql3 = "drop table "+table; 
        this.executeStatement(new String[] {sql3},"admin","admin");
        Assertions.assertTrue(true);
    	
    	this.executeStatement(new String[] {"CREATE TABLE "+table+"(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) PI=ID type='BIN'"},"admin","admin");
    	
    	this.executeStatement(new String[] {"INSERT INTO "+table+"(ID,NAME,AGE) VALUES (1,'names',31)"},"admin","admin");
    	this.executeStatement(new String[] {"INSERT INTO "+table+"(ID,NAME,AGE) VALUES (2,'names',32)"},"admin","admin");
    	this.executeStatement(new String[] {"INSERT INTO "+table+"(ID,NAME,AGE) values (3,'names',33)"},"admin","admin");
    	this.executeStatement(new String[] {"UPDATE "+table+" set NAME = 'testing' where ID = 1"},"admin","admin");
    	this.executeStatement(new String[] {"delete FROM "+table+" where ID = 2"},"admin","admin");
    	
    	
    	this.executeStatement(new String[] {"EXECUTE BASE.COMPACT('ADMIN','"+table+"')"},"admin","admin");
    	
        ResultSet result = this.executeStatement(new String[] {"select * from "+table+" where id = 1"},"admin","admin");
        Assertions.assertTrue(result.next());
        String name = result.getString("NAME");
        Assertions.assertEquals("testing",name);
        
        ResultSet result1 = this.executeStatement(new String[] {"select * from "+table+" where id = 2"},"admin","admin");
        Assertions.assertFalse(result1.next());
        
        ResultSet result2 = this.executeStatement(new String[] {"select * from "+table+" where id = 3"},"admin","admin");
        Assertions.assertTrue(result2.next());
        String name1 = result2.getString("NAME");
        Assertions.assertEquals("names",name1);
        
        
        ResultSet result3 = this.executeStatement(new String[] {"select count(*) as cantidad from "+table+" with(NO_MVCC)"},"admin","admin");
        Assertions.assertTrue(result3.next());
        Integer count = result3.getInt("CANTIDAD");
        Assertions.assertEquals(2,count);
        
        String sql5 = "drop table "+table;;
        this.executeStatement(new String[] {sql5},"admin","admin");
        Assertions.assertTrue(true);
    }
}
