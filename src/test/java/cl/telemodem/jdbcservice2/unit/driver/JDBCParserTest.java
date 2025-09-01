package cl.telemodem.jdbcservice2.unit.driver;

import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCParser;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCResultSet;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class JDBCParserTest {

    @Test
    void testParseResultSet() throws Exception {
    	new JDBCParser();
        String json = "[{\"resultArray\":[{\"name\":\"Alice\"}],\"metadataArray\":[{\"name\":\"name\"}]}]";
        JDBCResultSet resultSet = JDBCParser.parseResultSet(json, "OWNER1");
        
        assertTrue(resultSet.next());
        assertEquals("Alice",resultSet.getString(1));
    }
    
    @Test
    void testParseErrorResultSet() throws Exception {
        String json = "esto no es json";
        try {
        	JDBCResultSet resultSet = JDBCParser.parseResultSet(json, "OWNER1");
        	assertTrue(resultSet.next());
            assertEquals("Alice",resultSet.getString(1));	
		} catch (Exception e) {
			assertTrue(true);
		}
        
    }

    @Test
    void testReadUpdateCountWithResultArray() throws Exception {
        String json = "[{\"result\":[[1,\"Alice\"],[2,\"Bob\"]]}]";
        Integer count = JDBCParser.readUpdateCount(json);

        assertEquals(2, count);
    }

    @Test
    void testReadUpdateCountWithUpdateInfo() throws Exception {
        String json = "[{\"updateInfo\":{\"rowsAffected\":5}}]";
        Integer count = JDBCParser.readUpdateCount(json);

        assertEquals(5, count);
    }

    @Test
    void testReadUpdateCountInvalidJson() throws Exception {
        String json = "invalid json";
        
        Integer count = JDBCParser.readUpdateCount(json);

        assertEquals(-1, count);
    }
}
