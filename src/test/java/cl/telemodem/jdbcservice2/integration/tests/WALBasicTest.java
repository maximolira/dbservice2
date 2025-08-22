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
	
}
