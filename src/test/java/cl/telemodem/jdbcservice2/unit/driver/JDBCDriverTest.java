package cl.telemodem.jdbcservice2.unit.driver;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import static org.mockito.Mockito.*;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCConnection;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCDriver;

import java.io.IOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.sql.DriverPropertyInfo;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

class JDBCDriverTest {

    private JDBCDriver driver;

    @BeforeEach
    void setUp() {
        driver = new JDBCDriver();
    }

    @Test
    void testAcceptsValidUrl() throws SQLException {
        assertTrue(driver.acceptsURL("jdbc:service://localhost"));
    }

    @Test
    void testRejectsInvalidUrl() throws SQLException {
        assertFalse(driver.acceptsURL("jdbc:invalid://localhost"));
    }

    @Test
    void testConnectWithInvalidUrlReturnsNull() throws SQLException {
        Properties props = new Properties();
        props.setProperty("user", "testUser");
        props.setProperty("password", "testPass");
        assertNull(driver.connect("jdbc:invalid://localhost", props));
    }

    @Test
    void testConnectWithValidUrlReturnsConnection() throws SQLException, IOException {
    	URI fakeUri = mock(URI.class);   
    	URL fakeUrl = mock(URL.class);
    	OutputStream stream = mock(OutputStream.class);
    	when(fakeUri.toURL()).thenReturn(fakeUrl);
    	HttpURLConnection conn1 = mock(HttpURLConnection.class);
    	when(fakeUrl.openConnection()).thenReturn(conn1);
    	when(conn1.getOutputStream()).thenReturn(stream);
    	when(conn1.getResponseCode()).thenReturn(200); 
    	try (MockedStatic<URI> mockedStatic = mockStatic(URI.class)) {
    		mockedStatic.when(() -> URI.create(anyString())).thenReturn(fakeUri);
    		Properties props = new Properties();
            props.setProperty("user", "admin");
            props.setProperty("password", "admin");
            var conn = driver.connect("jdbc:service:localhost:8080", props);
            assertNotNull(conn);
            assertInstanceOf(JDBCConnection.class, conn);        
    	}
    	
    	/*
    	Properties props = new Properties();
        props.setProperty("user", "testUser");
        props.setProperty("password", "testPass");

        var conn = driver.connect("jdbc:service://localhost", props);

        assertNotNull(conn);
        assertInstanceOf(JDBCConnection.class, conn);
        */
    }

    @Test
    void testGetPropertyInfo() throws SQLException {
        DriverPropertyInfo[] infos = driver.getPropertyInfo("jdbc:service://localhost", new Properties());
        assertEquals(2, infos.length);
        assertEquals("username", infos[0].name);
        assertEquals("password", infos[1].name);
    }

    @Test
    void testGetMajorAndMinorVersion() {
        assertEquals(0, driver.getMajorVersion());
        assertEquals(1, driver.getMinorVersion());
    }

    @Test
    void testJdbcCompliantIsFalse() {
        assertFalse(driver.jdbcCompliant());
    }

    @Test
    void testGetParentLoggerThrowsException() {
        assertThrows(SQLFeatureNotSupportedException.class, () -> driver.getParentLogger());
    }
}
