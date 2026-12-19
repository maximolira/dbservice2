package cl.telemodem.jdbcservice2.unit.driver;

import org.junit.jupiter.api.*;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import cl.telemodem.jdbcservice2.infraestructure.jdbc.*;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@SuppressWarnings("resource")
class JDBCStatementTest {

    private JDBCConnection mockConnection;
    private JDBCAuth mockHandler;
    private JDBCStatement statementSpy;

    @BeforeEach
    void setUp() throws SQLException {
        mockConnection = mock(JDBCConnection.class);
        mockHandler = mock(JDBCAuth.class);
        when(mockConnection.getHandler()).thenReturn(mockHandler);
        when(mockHandler.getUsername()).thenReturn("user");
        statementSpy = Mockito.spy(new JDBCStatement(mockConnection));
    }

    @Test
    void testUnwrapThrows() throws SQLException {
        JDBCStatement stmt = new JDBCStatement(mockConnection);
        assertSame(stmt, stmt.unwrap(JDBCStatement.class));
        assertThrows(SQLFeatureNotSupportedException.class, () -> stmt.unwrap(String.class));
    }

    @Test
    void testIsWrapperFor() throws SQLException {
        JDBCStatement stmt = new JDBCStatement(mockConnection);
        assertTrue(stmt.isWrapperFor(JDBCStatement.class));
        assertFalse(stmt.isWrapperFor(String.class));
    }

    @Test
    void testExecuteQueryOk() throws Exception {
        JDBCStatement stmt = new JDBCStatement(mockConnection);
        JDBCResultSet mockRs = mock(JDBCResultSet.class);

        when(mockConnection.sendQuery(anyString())).thenReturn("{\"result\":[{\"col1\":1}]}");

        try (MockedStatic<JDBCParser> mockedParser = mockStatic(JDBCParser.class)) {
            mockedParser.when(() -> JDBCParser.parseResultSet(anyString(), eq("user")))
                        .thenReturn(mockRs);

            JDBCResultSet rs = stmt.executeQuery("SELECT 1");

            assertNotNull(rs);
            assertEquals(mockRs, rs);
        }
    }

    
    @Test
    void testExecuteQuery_parseResultSetThrowsException() throws Exception {
        when(mockConnection.sendQuery(anyString())).thenReturn("{\"result\":[]}");

        try (MockedStatic<JDBCParser> parserStatic = mockStatic(JDBCParser.class)) {
            parserStatic.when(() -> JDBCParser.parseResultSet(anyString(), eq("user")))
                        .thenThrow(new RuntimeException("parse fail"));

            JDBCStatement stmt = new JDBCStatement(mockConnection);

            SQLException ex = assertThrows(SQLException.class, () -> stmt.executeQuery("SELECT fail"));
            assertTrue(ex.getMessage().contains("parse fail"));
        }
    }


    
    @Test
    void testExecuteUpdateOk() throws Exception {
        JDBCStatement stmt = new JDBCStatement(mockConnection);

        when(mockConnection.sendQuery(anyString())).thenReturn("[{\"resultArray\":[{\"updatedCount\":5}],\"metadataArray\":[{}]}]");

        try (MockedStatic<JDBCParser> mockedParser = mockStatic(JDBCParser.class)) {
            mockedParser.when(() -> JDBCParser.readUpdateCount(anyString()))
                        .thenReturn(5);

            int updated = stmt.executeUpdate("UPDATE test");
            assertEquals(5, updated);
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

        when(mockConnection.sendQuery(anyString())).thenReturn("{\"result\":[{\"col1\":1}]}");

        try (MockedStatic<JDBCParser> mockedParser = mockStatic(JDBCParser.class)) {
            mockedParser.when(() -> JDBCParser.parseResultSet(anyString(), eq("user")))
                        .thenReturn(mockRs);

            boolean executed = stmt.execute("SELECT * FROM test");
            assertTrue(executed);
            assertEquals(mockRs, stmt.getResultSet());
        }
    }

    // --- Tests de métodos simples que no requieren mocks ---

    @Test
    void testSetAndIsPoolable() throws SQLException {
        JDBCStatement stmt = new JDBCStatement(null);
        stmt.setPoolable(true);
        assertFalse(stmt.isPoolable());
    }

    @Test
    void testCloseOnCompletion() throws SQLException {
        JDBCStatement stmt = new JDBCStatement(null);
        stmt.closeOnCompletion();
        assertFalse(stmt.isCloseOnCompletion());
    }

    @Test
    void testGetConnection() throws SQLException {
        assertNotNull(statementSpy.getConnection());
    }

    @Test
    void testOtherSimpleMethods() throws SQLException {
        statementSpy.setFetchDirection(100);
        assertEquals(0, statementSpy.getFetchDirection());

        statementSpy.setFetchSize(50);
        assertEquals(0, statementSpy.getFetchSize());

        statementSpy.addBatch("SELECT 1");
        statementSpy.clearBatch();
        assertNull(statementSpy.executeBatch());
    }

    @Test
    void testUnsupportedMethods() {
        assertThrows(SQLFeatureNotSupportedException.class, () -> statementSpy.setEscapeProcessing(true));
    }
}
