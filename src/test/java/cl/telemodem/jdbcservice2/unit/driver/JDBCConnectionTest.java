package cl.telemodem.jdbcservice2.unit.driver;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.*;

@SuppressWarnings("resource")
class JDBCConnectionTest {

    private JDBCAuth mockAuth;
    private JDBCSocketClient mockSocket;

    @BeforeEach
    void setUp() {
        mockAuth = mock(JDBCAuth.class);
        when(mockAuth.getNurl()).thenReturn("ws://localhost:8080/ws");
        when(mockAuth.getPassword()).thenReturn("dummyToken");

        mockSocket = mock(JDBCSocketClient.class);
    }

  

    
	@Test
    void testConstructorAndSendQuery() throws Exception {
    	JDBCConnection conn = new JDBCConnection(mockAuth, mockSocket);
        when(mockSocket.sendQuery("SELECT 1")).thenReturn("result");

        String res = conn.sendQuery("SELECT 1");
        assertEquals("result", res);
        verify(mockSocket).sendQuery("SELECT 1");
    }

    @Test
    void testCloseAndIsClosed() throws Exception {
        // Usamos el constructor que inyecta el mockSocket
        JDBCConnection conn = new JDBCConnection(mockAuth, mockSocket);

        doNothing().when(mockSocket).close();

        assertFalse(conn.isClosed());
        conn.close();
        assertTrue(conn.isClosed());

        verify(mockSocket).close();
    }


    @Test
    void testStatementsCreation() throws Exception {
    	JDBCConnection conn = new JDBCConnection(mockAuth, mockSocket);
        assertNotNull(conn.createStatement());
        assertNotNull(conn.prepareStatement("SQL"));
        assertNotNull(conn.prepareCall("{CALL myProcedure()}"));
    }

    @Test
    void testUnsupportedOperations() throws Exception {
    	JDBCConnection conn = new JDBCConnection(mockAuth, mockSocket);
        assertThrows(Exception.class, () -> conn.unwrap(JDBCConnection.class));
        assertThrows(Exception.class, () -> conn.setAutoCommit(false));
        assertThrows(Exception.class, conn::commit);
        assertThrows(Exception.class, conn::rollback);
        assertThrows(Exception.class, () -> conn.nativeSQL("SELECT 1"));
    }

    @Test
    void testGettersAndSetters() throws Exception {
    	JDBCConnection conn = new JDBCConnection(mockAuth, mockSocket);
        assertEquals(mockAuth, conn.getHandler());

        JDBCAuth newAuth = mock(JDBCAuth.class);
        conn.setHandler(newAuth);
        assertEquals(newAuth, conn.getHandler());
    }
}
