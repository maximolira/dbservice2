package cl.telemodem.jdbcservice2.unit.driver;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import cl.telemodem.jdbcservice2.infraestructure.jdbc.*;

class JDBCCallableStatementTest {

    private JDBCConnection conn;
    private JDBCCallableStatement stmt;
    private JDBCSocketClient mockSocket;

    @BeforeEach
    void setUp() throws Exception {
        // Mock del auth
        JDBCAuth auth = mock(JDBCAuth.class);
        when(auth.getNurl()).thenReturn("ws://localhost:8080/ws");
        when(auth.getToken()).thenReturn("dummyToken");

        // Mock del socket
        mockSocket = mock(JDBCSocketClient.class);

        // Usamos el constructor de test que inyecta el socket
        conn = new JDBCConnection(auth, mockSocket);

        stmt = new JDBCCallableStatement(conn, "SELECT * FROM test", 0, 0);
    }

    @Test
    void testExecuteQuery_callsSocketClient() throws Exception {
        // Construimos el JSON que espera JDBCResultSet
        JSONObject firstResult = new JSONObject();
        firstResult.put("resultArray", new JSONArray());      // filas de prueba
        firstResult.put("metadataArray", new JSONArray());    // columnas de prueba

        JSONArray fakeResponse = new JSONArray();
        fakeResponse.put(firstResult);

        // Mockeamos sendQuery para devolver nuestro JSONArray como string
        when(mockSocket.sendQuery(anyString())).thenReturn(fakeResponse.toString());

        // Ejecutamos la consulta
        JDBCResultSet rs = stmt.executeQuery("SELECT 1");

        assertNotNull(rs);  // Verificamos que no sea null
        verify(mockSocket).sendQuery("SELECT 1");
    }

    @Test
    void testExecuteUpdate_callsSocketClient() throws Exception {
        try (var parserMock = mockStatic(JDBCParser.class)) {
            parserMock.when(() -> JDBCParser.readUpdateCount(any()))
                      .thenReturn(5);

            when(mockSocket.sendQuery("UPDATE test SET x=1")).thenReturn("5");

            int rows = stmt.executeUpdate("UPDATE test SET x=1");

            assertEquals(5, rows);
            verify(mockSocket).sendQuery("UPDATE test SET x=1");
        }
    }

    @Test
    void testExecute_selectAndUpdate() throws Exception {
        JDBCCallableStatement spyStmt = spy(stmt);

        doReturn(mock(JDBCResultSet.class)).when(spyStmt).executeQuery(anyString());
        doReturn(3).when(spyStmt).executeUpdate(anyString());

        assertTrue(spyStmt.execute("SELECT * FROM table"));
        assertTrue(spyStmt.execute("UPDATE table SET col=1"));

        verify(spyStmt).executeQuery("SELECT * FROM table");
        verify(spyStmt).executeUpdate("UPDATE table SET col=1");
    }
}
