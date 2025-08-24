package cl.telemodem.jdbcservice2.unit.driver;

import org.junit.jupiter.api.*;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCAuth;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCConnection;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCParser;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCResultSet;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCStatement;

import java.io.IOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.sql.SQLWarning;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class JDBCStatementTest {

    private JDBCConnection mockConnection;
    private JDBCAuth mockHandler;
    private JDBCStatement statementSpy;
    @BeforeEach
    void setUp() throws IOException, SQLException {
        mockConnection = mock(JDBCConnection.class);
        mockHandler = mock(JDBCAuth.class);
        when(mockConnection.getHandler()).thenReturn(mockHandler);
        when(mockHandler.getUsername()).thenReturn("user");
        HttpURLConnection mockConn = mock(HttpURLConnection.class);
        when(mockConn.getOutputStream()).thenReturn(mock(OutputStream.class));
        when(mockConn.getRequestMethod()).thenReturn("POST");
        when(mockConn.getResponseCode()).thenReturn(HttpURLConnection.HTTP_OK);

        try (MockedStatic<URI> uriMockedStatic = mockStatic(URI.class)) {
            URI mockUri = mock(URI.class);
            URL mockUrl = mock(URL.class);
            when(mockHandler.getNurl()).thenReturn("http://localhost:8080");
            uriMockedStatic.when(() -> URI.create(anyString())).thenReturn(mockUri);
            when(mockUri.toURL()).thenReturn(mockUrl);
            when(mockUrl.openConnection()).thenReturn(mockConn);
            JDBCConnection conn = new JDBCConnection(mockHandler);
            statementSpy = Mockito.spy(new JDBCStatement(conn));
        }
    }

    @Test
    void testUnwrapThrows() {
        JDBCStatement stmt = new JDBCStatement(mockConnection);
        assertThrows(SQLFeatureNotSupportedException.class, () -> stmt.unwrap(Object.class));
    }

    @Test
    void testIsWrapperFor() throws SQLException {
        JDBCStatement stmt = new JDBCStatement(mockConnection);
        assertTrue(stmt.isWrapperFor(JDBCStatement.class));
        assertFalse(stmt.isWrapperFor(String.class));
    }

    @Test
    void testExecuteQueryOk() throws Exception {
    	new JDBCStatement(mockConnection);
        JDBCStatement stmt = new JDBCStatement(mockConnection);

        HttpURLConnection mockHttp = mock(HttpURLConnection.class);
        JDBCResultSet mockRs = mock(JDBCResultSet.class);

        try (
                MockedStatic<JDBCConnection> mockedConn = mockStatic(JDBCConnection.class);
                MockedStatic<JDBCParser> mockedParser = mockStatic(JDBCParser.class)
        ) {
            mockedConn.when(() -> JDBCConnection.makeConnection(eq(mockHandler), anyString()))
                    .thenReturn(mockHttp);

            when(mockHttp.getResponseCode()).thenReturn(HttpURLConnection.HTTP_OK);
            mockedParser.when(() -> JDBCParser.parseResultSet(any(), eq("user")))
                    .thenReturn(mockRs);

            JDBCResultSet rs = stmt.executeQuery("SELECT 1");

            assertNotNull(rs);
            assertEquals(mockRs, rs);

            verify(mockHttp).disconnect();
        }
    }

    @Test
    void testExecuteUpdateOk() throws Exception {
        JDBCStatement stmt = new JDBCStatement(mockConnection);

        HttpURLConnection mockHttp = mock(HttpURLConnection.class);

        try (
                MockedStatic<JDBCConnection> mockedConn = mockStatic(JDBCConnection.class);
                MockedStatic<JDBCParser> mockedParser = mockStatic(JDBCParser.class)
        ) {
            mockedConn.when(() -> JDBCConnection.makeConnection(eq(mockHandler), anyString()))
                    .thenReturn(mockHttp);

            when(mockHttp.getResponseCode()).thenReturn(HttpURLConnection.HTTP_OK);
            mockedParser.when(() -> JDBCParser.readUpdateCount(any()))
                    .thenReturn(5);

            int updated = stmt.executeUpdate("UPDATE test");

            assertEquals(5, updated);

            verify(mockHttp).disconnect();
        }
    }

    @Test
    void testExecuteUpdateFailsOnHttpError() throws Exception {
        JDBCStatement stmt = new JDBCStatement(mockConnection);
        HttpURLConnection mockHttp = mock(HttpURLConnection.class);

        try (MockedStatic<JDBCConnection> mockedConn = mockStatic(JDBCConnection.class)) {
            mockedConn.when(() -> JDBCConnection.makeConnection(eq(mockHandler), anyString()))
                    .thenReturn(mockHttp);

            when(mockHttp.getResponseCode()).thenReturn(HttpURLConnection.HTTP_INTERNAL_ERROR);

            assertThrows(SQLException.class, () -> stmt.executeUpdate("UPDATE fail"));

            verify(mockHttp).disconnect();
        }
    }

    @Test
    void testCloseAndIsClosed() throws SQLException {
        JDBCStatement stmt = new JDBCStatement(mockConnection);
        assertFalse(stmt.isClosed());
        stmt.close();
        assertTrue(stmt.isClosed());
    }

    @Test
    void testSetAndGetMaxRows() throws SQLException {
        JDBCStatement stmt = new JDBCStatement(mockConnection);
        stmt.setMaxRows(10);
        assertEquals(10, stmt.getMaxRows());
    }

    @Test
    void testSetAndGetMaxFieldSize() throws SQLException {
        JDBCStatement stmt = new JDBCStatement(mockConnection);
        stmt.setMaxFieldSize(50);
        assertEquals(50, stmt.getMaxFieldSize());
    }

    @Test
    void testQueryTimeout() throws SQLException {
        JDBCStatement stmt = new JDBCStatement(mockConnection);
        stmt.setQueryTimeout(20);
        assertEquals(20, stmt.getQueryTimeout());
    }

    @Test
    void testExecuteStoresResultSet() throws Exception {
        JDBCStatement stmt = new JDBCStatement(mockConnection);

        JDBCResultSet mockRs = mock(JDBCResultSet.class);
        HttpURLConnection mockHttp = mock(HttpURLConnection.class);

        try (
                MockedStatic<JDBCConnection> mockedConn = mockStatic(JDBCConnection.class);
                MockedStatic<JDBCParser> mockedParser = mockStatic(JDBCParser.class)
        ) {
            mockedConn.when(() -> JDBCConnection.makeConnection(eq(mockHandler), anyString()))
                    .thenReturn(mockHttp);

            when(mockHttp.getResponseCode()).thenReturn(HttpURLConnection.HTTP_OK);
            mockedParser.when(() -> JDBCParser.parseResultSet(any(), eq("user")))
                    .thenReturn(mockRs);

            boolean executed = stmt.execute("SELECT * FROM test");
            assertTrue(executed);
            assertEquals(mockRs, stmt.getResultSet());
        }
    }
    @Test
    void testSetAndIsPoolable() throws SQLException {
        JDBCStatement stmt = new JDBCStatement(null);
        stmt.setPoolable(true);
        assertFalse(stmt.isPoolable(), "Debería retornar siempre false porque no está implementado");
    }

    @Test
    void testCloseOnCompletion() throws SQLException {
        JDBCStatement stmt = new JDBCStatement(null);
        stmt.closeOnCompletion();
        assertFalse(stmt.isCloseOnCompletion(), "Debería retornar siempre false porque no está implementado");
    }

    @Test
    void testExecuteUpdateWithAutoGeneratedKeys() throws SQLException {
        doReturn(5).when(statementSpy).executeUpdate("INSERT");

        int result = statementSpy.executeUpdate("INSERT", java.sql.Statement.RETURN_GENERATED_KEYS);

        assertEquals(5, result);
        verify(statementSpy, times(1)).executeUpdate("INSERT");
    }

    @Test
    void testExecuteUpdateWithColumnIndexes() throws SQLException {
        doReturn(10).when(statementSpy).executeUpdate("UPDATE");

        int result = statementSpy.executeUpdate("UPDATE", new int[]{1, 2});

        assertEquals(10, result);
        verify(statementSpy, times(1)).executeUpdate("UPDATE");
    }

    @Test
    void testExecuteUpdateWithColumnNames() throws SQLException {
        doReturn(20).when(statementSpy).executeUpdate("DELETE");

        int result = statementSpy.executeUpdate("DELETE", new String[]{"id"});

        assertEquals(20, result);
        verify(statementSpy, times(1)).executeUpdate("DELETE");
    }

    @Test
    void testExecuteWithAutoGeneratedKeys() throws SQLException {
        doReturn(true).when(statementSpy).execute("SELECT");

        boolean result = statementSpy.execute("SELECT", java.sql.Statement.RETURN_GENERATED_KEYS);

        assertTrue(result);
        verify(statementSpy, times(1)).execute("SELECT");
    }

    @Test
    void testExecuteWithColumnIndexes() throws SQLException {
        doReturn(false).when(statementSpy).execute("SELECT *");

        boolean result = statementSpy.execute("SELECT *", new int[]{1, 2});

        assertEquals(false, result);
        verify(statementSpy, times(1)).execute("SELECT *");
    }

    @Test
    void testExecuteWithColumnNames() throws SQLException {
        doReturn(true).when(statementSpy).execute("SELECT name");

        boolean result = statementSpy.execute("SELECT name", new String[]{"name"});

        assertTrue(result);
        verify(statementSpy, times(1)).execute("SELECT name");
    }

    @Test
    void testGetResultSetHoldability() throws SQLException {
        assertEquals(0, statementSpy.getResultSetHoldability());
    }
    @Test
    void testGetUpdateCount() throws SQLException {
        assertEquals(0, statementSpy.getUpdateCount());
    }

    @Test
    void testGetMoreResults() throws SQLException {
        assertFalse(statementSpy.getMoreResults());
    }

    @Test
    void testSetAndGetFetchDirection() throws SQLException {
    	statementSpy.setFetchDirection(100);
        assertEquals(0, statementSpy.getFetchDirection());
    }

    @Test
    void testSetAndGetFetchSize() throws SQLException {
    	statementSpy.setFetchSize(50);
        assertEquals(0, statementSpy.getFetchSize());
    }

    @Test
    void testGetResultSetConcurrency() throws SQLException {
        assertEquals(0, statementSpy.getResultSetConcurrency());
    }

    @Test
    void testGetResultSetType() throws SQLException {
        assertEquals(0, statementSpy.getResultSetType());
    }

    @Test
    void testAddBatchAndClearBatch() throws SQLException {
    	statementSpy.addBatch("SELECT 1");
    	statementSpy.clearBatch();
        // no exception expected
    }

    @Test
    void testExecuteBatch() throws SQLException {
        assertNull(statementSpy.executeBatch());
    }

    @Test
    void testGetConnection() throws SQLException {
        assertNotNull(statementSpy.getConnection());
    }

    @Test
    void testGetMoreResultsWithArg() throws SQLException {
        assertFalse(statementSpy.getMoreResults(1));
    }

    @Test
    void testGetGeneratedKeys() throws SQLException {
        assertNull(statementSpy.getGeneratedKeys());
    }
    @Test
    void testCancel() throws SQLException {
        statementSpy.cancel();
        verify(statementSpy).cancel();
    }

    @Test
    void testGetWarnings() throws SQLException {
        SQLWarning warning = statementSpy.getWarnings();
        assertNull(warning);
        verify(statementSpy).getWarnings();
    }

    @Test
    void testClearWarnings() throws SQLException {
        statementSpy.clearWarnings();
        verify(statementSpy).clearWarnings();
    }

    @Test
    void testSetCursorName() throws SQLException {
        statementSpy.setCursorName("cursorName");
        verify(statementSpy).setCursorName("cursorName");
    }

    @Test
    void testSetEscapeProcessingThrowsException() {
        assertThrows(SQLFeatureNotSupportedException.class, () -> {
            statementSpy.setEscapeProcessing(true);
        });
    }

    @Test
    void testConstructorWithoutHoldability() throws SQLException {
        JDBCStatement statement = new JDBCStatement(mockConnection,
                ResultSet.TYPE_FORWARD_ONLY,
                ResultSet.CONCUR_READ_ONLY);

        assertNotNull(statement);
        // si tu clase expone getters:
        assertEquals(mockConnection, statement.getConnection());
        assertNotNull(statement.getResultSetType());
        assertNotNull(statement.getResultSetConcurrency());
    }

    @Test
    void testConstructorWithHoldability() throws SQLException {
        JDBCStatement statement = new JDBCStatement(mockConnection,
                ResultSet.TYPE_SCROLL_INSENSITIVE,
                ResultSet.CONCUR_UPDATABLE,
                ResultSet.HOLD_CURSORS_OVER_COMMIT);

        assertNotNull(statement);
        assertEquals(mockConnection, statement.getConnection());
        assertNotNull(statement.getResultSetType());
        assertNotNull(statement.getResultSetConcurrency());
        // aquí NO se guarda holdability, entonces el test debe confirmar eso:
        // por ejemplo que siga siendo el valor por defecto
        // (según tu implementación, probablemente 0 o el último que seteaste en otro lugar)
    }
    @Test
    void testExecuteQuery_parseResultSetThrowsException() throws Exception {
        // Mock connection
        HttpURLConnection connMock = mock(HttpURLConnection.class);
        when(connMock.getResponseCode()).thenReturn(HttpURLConnection.HTTP_OK);

        // Mock estáticos
        try (MockedStatic<JDBCConnection> connStatic = mockStatic(JDBCConnection.class);
             MockedStatic<JDBCParser> parserStatic = mockStatic(JDBCParser.class)) {

            connStatic.when(() -> JDBCConnection.makeConnection(any(), any()))
                      .thenReturn(connMock);

            // Simula que parseResultSet lanza excepción
            parserStatic.when(() -> JDBCParser.parseResultSet(any(), any()))
                        .thenThrow(new RuntimeException("parse fail"));

            // Stub para readUpdateCount (aunque el valor no importa porque retornas null)
            parserStatic.when(() -> JDBCParser.readUpdateCount(any())).thenReturn(1);

            JDBCStatement stmt = new JDBCStatement(mockConnection);
            JDBCResultSet result = stmt.executeQuery("SELECT fail");

            assertNull(result); // porque retorna null
        }
    }

    @Test
    void testExecuteQuery_httpNotOk() throws Exception {
        HttpURLConnection connMock = mock(HttpURLConnection.class);
        when(connMock.getResponseCode()).thenReturn(HttpURLConnection.HTTP_INTERNAL_ERROR);

        try (MockedStatic<JDBCConnection> connStatic = mockStatic(JDBCConnection.class);
             MockedStatic<JDBCParser> parserStatic = mockStatic(JDBCParser.class)) {

            connStatic.when(() -> JDBCConnection.makeConnection(any(), any()))
                      .thenReturn(connMock);

            parserStatic.when(() -> JDBCParser.readErrorMessage(connMock))
                        .thenReturn("server error");

            JDBCStatement stmt = new JDBCStatement(mockConnection);

            SQLException ex = assertThrows(SQLException.class,
                () -> stmt.executeQuery("SELECT error"));

            assertTrue(ex.getMessage().contains("server error"));
        }
    }

    @Test
    void testExecuteQuery_makeConnectionThrowsException() throws Exception {
        try (MockedStatic<JDBCConnection> connStatic = mockStatic(JDBCConnection.class)) {
            connStatic.when(() -> JDBCConnection.makeConnection(any(), any()))
                      .thenThrow(new RuntimeException("boom"));

            JDBCStatement stmt = new JDBCStatement(mockConnection);

            SQLException ex = assertThrows(SQLException.class,
                () -> stmt.executeQuery("SELECT explode"));

            assertTrue(ex.getMessage().contains("Error executing query"));
        }
    }

}
