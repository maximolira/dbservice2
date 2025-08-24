package cl.telemodem.jdbcservice2.unit.driver;


import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCParser;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCResultSet;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class JDBCParserTest {

    @Test
    void testParseResultSet() throws Exception {
    	new JDBCParser();
        String json = "[{\"resultArray\":[{\"name\":\"Alice\"}],\"metadataArray\":[{\"name\":\"name\"}]}]";
        InputStream input = new ByteArrayInputStream(json.getBytes());
        JDBCResultSet resultSet = JDBCParser.parseResultSet(input, "OWNER1");
        
        assertTrue(resultSet.next());
        assertEquals("Alice",resultSet.getString(1));
    }
    
    @Test
    void testParseErrorResultSet() throws Exception {
        String json = "esto no es json";
        InputStream input = new ByteArrayInputStream(json.getBytes());
        try {
        	JDBCResultSet resultSet = JDBCParser.parseResultSet(input, "OWNER1");
        	assertTrue(resultSet.next());
            assertEquals("Alice",resultSet.getString(1));	
		} catch (Exception e) {
			assertTrue(true);
		}
        
    }

    @Test
    void testReadErrorMessage() throws Exception {
        HttpURLConnection conn = mock(HttpURLConnection.class);
        String errorJson = "Some error occurred";
        InputStream errorStream = new ByteArrayInputStream(errorJson.getBytes());

        when(conn.getErrorStream()).thenReturn(errorStream);

        String result = JDBCParser.readErrorMessage(conn);

        assertEquals(errorJson, result);
    }
    @Test
    void testReadErrorMessageCatch() throws IOException {
    	 HttpURLConnection conn = mock(HttpURLConnection.class);
         InputStream errorStream = mock(InputStream.class);
         when(errorStream.read(any(byte[].class), anyInt(), anyInt()))
                 .thenThrow(new IOException("forced"));
         when(conn.getErrorStream()).thenReturn(errorStream);
         String result = JDBCParser.readErrorMessage(conn);
         assertEquals("Unknown error", result);
    }

    @Test
    void testReadUpdateCountWithResultArray() throws Exception {
        String json = "[{\"result\":[[1,\"Alice\"],[2,\"Bob\"]]}]";
        InputStream input = new ByteArrayInputStream(json.getBytes());

        Integer count = JDBCParser.readUpdateCount(input);

        assertEquals(2, count);
    }

    @Test
    void testReadUpdateCountWithUpdateInfo() throws Exception {
        String json = "[{\"updateInfo\":{\"rowsAffected\":5}}]";
        InputStream input = new ByteArrayInputStream(json.getBytes());

        Integer count = JDBCParser.readUpdateCount(input);

        assertEquals(5, count);
    }

    @Test
    void testReadUpdateCountInvalidJson() throws Exception {
        String json = "invalid json";
        InputStream input = new ByteArrayInputStream(json.getBytes());

        Integer count = JDBCParser.readUpdateCount(input);

        assertEquals(-1, count);
    }
}
