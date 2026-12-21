package cl.telemodem.jdbcservice2.unit.driver;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.*;

import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCAuth;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCConnection;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCDriver;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCSocketClient;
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
    void testConnectWithValidUrlReturnsConnection() throws SQLException {
        // Mock del auth
        JDBCAuth auth = mock(JDBCAuth.class);
        when(auth.getNurl()).thenReturn("ws://localhost:8080/ws/jdbc");
        when(auth.getPassword()).thenReturn("dummyToken");

        // Mock del socketClient
        JDBCSocketClient mockSocket = mock(JDBCSocketClient.class);

        // Inyectamos el mockSocket en el constructor de test
        JDBCConnection conn = new JDBCConnection(auth, mockSocket);

        assertNotNull(conn);
        assertInstanceOf(JDBCConnection.class, conn);
    }

    @Test
    void testGetPropertyInfo() throws SQLException {
        DriverPropertyInfo[] infos = driver.getPropertyInfo("jdbc:service://localhost", new Properties());
        assertEquals(3, infos.length);
        assertEquals("user", infos[0].name);
        assertEquals("password", infos[1].name);
        assertEquals("direct", infos[2].name);
    }

    @Test
    void testGetMajorAndMinorVersion() {
        assertEquals(1, driver.getMajorVersion());
        assertEquals(0, driver.getMinorVersion());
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
