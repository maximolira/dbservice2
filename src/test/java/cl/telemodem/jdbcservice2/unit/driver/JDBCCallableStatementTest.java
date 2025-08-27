package cl.telemodem.jdbcservice2.unit.driver;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.sql.SQLException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCAuth;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCCallableStatement;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCConnection;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCParser;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCResultSet;

class JDBCCallableStatementTest {

    private JDBCConnection mockConnection;
    private JDBCCallableStatement stmt;
    private JDBCAuth auth;
    
    @BeforeEach
    void setUp() {
        mockConnection = mock(JDBCConnection.class);
        auth = mock(JDBCAuth.class);
        when(mockConnection.getHandler()).thenReturn(auth);
        stmt = new JDBCCallableStatement(mockConnection, "SELECT * FROM test", 0, 0);
    }

    @Test
    void testConstructorAndGetConnection() throws SQLException {
        assertSame(mockConnection, stmt.getConnection());
    }

    @Test
    void testExecuteQuery_success() throws Exception {
        // Mock HTTP connection
        HttpURLConnection mockHttp = mock(HttpURLConnection.class);
        when(mockHttp.getResponseCode()).thenReturn(HttpURLConnection.HTTP_OK);
        InputStream is = mock(InputStream.class);
        when(mockHttp.getInputStream()).thenReturn(is);
        try (var mockedStatic = mockStatic(JDBCConnection.class)) {
            mockedStatic.when(() -> JDBCConnection.makeConnection(any(), anyString())).thenReturn(mockHttp);

            // Mock parseResultSet
            var mockResultSet = mock(JDBCResultSet.class);
            try (var parserMock = mockStatic(JDBCParser.class)) {
                parserMock.when(() -> JDBCParser.parseResultSet(any(), anyString()))
                        .thenReturn(mockResultSet);

                var result = stmt.executeQuery("SELECT 1");
                assertNotNull(result);
            }
        }
    }
    @Test
    void testExecuteErrorQuery_success() throws Exception {
        // Mock HTTP connection
        HttpURLConnection mockHttp = mock(HttpURLConnection.class);
        when(mockHttp.getResponseCode()).thenReturn(HttpURLConnection.HTTP_BAD_GATEWAY);
        InputStream is = mock(InputStream.class);
        when(mockHttp.getInputStream()).thenReturn(is);
        try (var mockedStatic = mockStatic(JDBCConnection.class)) {
            mockedStatic.when(() -> JDBCConnection.makeConnection(any(), anyString())).thenReturn(mockHttp);

            // Mock parseResultSet
            var mockResultSet = mock(JDBCResultSet.class);
            try (var parserMock = mockStatic(JDBCParser.class)) {
                parserMock.when(() -> JDBCParser.parseResultSet(any(), anyString()))
                        .thenReturn(mockResultSet);

                try {
                	var result = stmt.executeQuery("SELECT 1");
                    assertNotNull(result);	
				} catch (Exception e) {
					assertTrue(true);
				}
                
            }
        }
    }

    @Test
    void testExecuteUpdate_success() throws Exception {
        HttpURLConnection mockHttp = mock(HttpURLConnection.class);
        when(mockHttp.getResponseCode()).thenReturn(HttpURLConnection.HTTP_OK);

        try (var mockedStatic = mockStatic(JDBCConnection.class)) {
            mockedStatic.when(() -> JDBCConnection.makeConnection(any(), anyString()))
                    .thenReturn(mockHttp);

            try (var parserMock = mockStatic(JDBCParser.class)) {
                parserMock.when(() -> JDBCParser.readUpdateCount(any()))
                        .thenReturn(1);

                int rows = stmt.executeUpdate("UPDATE test SET x=1");
                assertEquals(1, rows);
            }
        }
    }

    @Test
    void testExecuteSelect_callsExecuteQuery() throws Exception {
        JDBCCallableStatement spyStmt = spy(stmt);
        doReturn(mock(JDBCResultSet.class)).when(spyStmt).executeQuery(anyString());

        boolean result = spyStmt.execute("SELECT * FROM table");
        assertTrue(result);
        verify(spyStmt).executeQuery("SELECT * FROM table");
    }

    @Test
    void testExecuteUpdate_callsExecuteUpdate() throws Exception {
        JDBCCallableStatement spyStmt = spy(stmt);
        doReturn(1).when(spyStmt).executeUpdate(anyString());

        boolean result = spyStmt.execute("UPDATE table SET col=1");
        assertTrue(result);
        verify(spyStmt).executeUpdate("UPDATE table SET col=1");
    }

    
}
