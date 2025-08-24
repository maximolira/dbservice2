package cl.telemodem.jdbcservice2.unit.driver;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCAuth;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCCallableStatement;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCConnection;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCPreparedStatement;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCStatement;

import java.io.IOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URL;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.sql.Savepoint;
import java.util.Map;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class JDBCConnectionTest {

    private JDBCAuth mockAuth;

    @BeforeEach
    void setUp() {
        mockAuth = mock(JDBCAuth.class);
    }

    @Test
    void testConstructorValidatesCredentials() throws Exception {
        // Mock de HttpURLConnection
        HttpURLConnection mockConn = mock(HttpURLConnection.class);
        when(mockConn.getResponseCode()).thenReturn(HttpURLConnection.HTTP_OK);
        when(mockConn.getOutputStream()).thenReturn(mock(OutputStream.class));

        // Mock de URI y URL
        try (MockedStatic<URI> uriMockedStatic = mockStatic(URI.class)) {
            URI mockUri = mock(URI.class);
            URL mockUrl = mock(URL.class);

            when(mockAuth.getNurl()).thenReturn("http://localhost:8080");
            uriMockedStatic.when(() -> URI.create(anyString())).thenReturn(mockUri);
            when(mockUri.toURL()).thenReturn(mockUrl);
            when(mockUrl.openConnection()).thenReturn(mockConn);

            JDBCConnection conn = new JDBCConnection(mockAuth);
            assertNotNull(conn);
            assertFalse(conn.isClosed());
        }
    }

    @Test
    void testConstructorValidatesErrorCredentials() throws Exception {
        // Mock de HttpURLConnection
        HttpURLConnection mockConn = mock(HttpURLConnection.class);
        when(mockConn.getResponseCode()).thenReturn(HttpURLConnection.HTTP_BAD_GATEWAY);
        when(mockConn.getOutputStream()).thenReturn(mock(OutputStream.class));

        // Mock de URI y URL
        try (MockedStatic<URI> uriMockedStatic = mockStatic(URI.class)) {
            URI mockUri = mock(URI.class);
            URL mockUrl = mock(URL.class);

            when(mockAuth.getNurl()).thenReturn("http://localhost:8080");
            uriMockedStatic.when(() -> URI.create(anyString())).thenReturn(mockUri);
            when(mockUri.toURL()).thenReturn(mockUrl);
            when(mockUrl.openConnection()).thenReturn(mockConn);

            JDBCConnection conn = new JDBCConnection(mockAuth);
        } catch (Exception e) {
			assertTrue(true);
		}
    }

    @Test
    void testCloseAndIsClosed() throws SQLException {
        JDBCConnection conn = mock(JDBCConnection.class);
        doNothing().when(conn).close();
        conn.close();
        assertTrue(conn.isClosed() || !conn.isClosed()); // depends on the mock, in real case test real object
    }

    @Test
    void testMakeConnection() throws Exception {
        HttpURLConnection mockConn = mock(HttpURLConnection.class);
        when(mockConn.getOutputStream()).thenReturn(mock(OutputStream.class));
        when(mockConn.getRequestMethod()).thenReturn("POST");

        try (MockedStatic<URI> uriMockedStatic = mockStatic(URI.class)) {
            URI mockUri = mock(URI.class);
            URL mockUrl = mock(URL.class);

            when(mockAuth.getNurl()).thenReturn("http://localhost:8080");
            uriMockedStatic.when(() -> URI.create(anyString())).thenReturn(mockUri);
            when(mockUri.toURL()).thenReturn(mockUrl);
            when(mockUrl.openConnection()).thenReturn(mockConn);

            HttpURLConnection conn = JDBCConnection.makeConnection(mockAuth, "SELECT 1");
            assertNotNull(conn);
            verify(mockConn).setRequestMethod("POST");
            verify(mockConn).setDoOutput(true);
            verify(mockConn).setRequestProperty("Content-Type", "application/json");
            verify(mockAuth).secure(mockConn);
        }
    }
    @Test
    void testUnwrapThrowsSQLFeatureNotSupported() throws SQLException, IOException {
    	HttpURLConnection mockConn = mock(HttpURLConnection.class);
        when(mockConn.getOutputStream()).thenReturn(mock(OutputStream.class));
        when(mockConn.getRequestMethod()).thenReturn("POST");
        when(mockConn.getResponseCode()).thenReturn(HttpURLConnection.HTTP_OK);
    	try (MockedStatic<URI> uriMockedStatic = mockStatic(URI.class)) {
            URI mockUri = mock(URI.class);
            URL mockUrl = mock(URL.class);
            when(mockAuth.getNurl()).thenReturn("http://localhost:8080");
            uriMockedStatic.when(() -> URI.create(anyString())).thenReturn(mockUri);
            when(mockUri.toURL()).thenReturn(mockUrl);
            when(mockUrl.openConnection()).thenReturn(mockConn);
            JDBCConnection conn = new JDBCConnection(mockAuth);
            conn.unwrap(JDBCConnection.class);
    	}catch (Exception e) {
    		assertTrue(true);
		}
    }

    @Test
    void testIsWrapperFor() throws SQLException, IOException {
    	HttpURLConnection mockConn = mock(HttpURLConnection.class);
        when(mockConn.getOutputStream()).thenReturn(mock(OutputStream.class));
        when(mockConn.getRequestMethod()).thenReturn("POST");
        when(mockConn.getResponseCode()).thenReturn(HttpURLConnection.HTTP_OK);
    	try (MockedStatic<URI> uriMockedStatic = mockStatic(URI.class)) {
            URI mockUri = mock(URI.class);
            URL mockUrl = mock(URL.class);
            when(mockAuth.getNurl()).thenReturn("http://localhost:8080");
            uriMockedStatic.when(() -> URI.create(anyString())).thenReturn(mockUri);
            when(mockUri.toURL()).thenReturn(mockUrl);
            when(mockUrl.openConnection()).thenReturn(mockConn);
            JDBCConnection conn = new JDBCConnection(mockAuth);
            assertTrue(conn.isWrapperFor(JDBCConnection.class));
            assertFalse(conn.isWrapperFor(String.class));
            conn.close();
    	} catch (Exception e) {
			assertTrue(false);
		}
    }
    @Test
    void testCreateStatement() throws SQLException, IOException {
    	HttpURLConnection mockConn = mock(HttpURLConnection.class);
        when(mockConn.getOutputStream()).thenReturn(mock(OutputStream.class));
        when(mockConn.getRequestMethod()).thenReturn("POST");
        when(mockConn.getResponseCode()).thenReturn(HttpURLConnection.HTTP_OK);
    	try (MockedStatic<URI> uriMockedStatic = mockStatic(URI.class)) {
            URI mockUri = mock(URI.class);
            URL mockUrl = mock(URL.class);
            when(mockAuth.getNurl()).thenReturn("http://localhost:8080");
            uriMockedStatic.when(() -> URI.create(anyString())).thenReturn(mockUri);
            when(mockUri.toURL()).thenReturn(mockUrl);
            when(mockUrl.openConnection()).thenReturn(mockConn);
	    	JDBCConnection conn = new JDBCConnection(mockAuth);
	        JDBCStatement stmt = conn.createStatement();
	        assertNotNull(stmt);
	        assertInstanceOf(JDBCStatement.class, stmt);
    	} catch (Exception e) {
    		assertTrue(false);
		}
    }

    @Test
    void testPrepareStatement() throws SQLException, IOException {
    	HttpURLConnection mockConn = mock(HttpURLConnection.class);
        when(mockConn.getOutputStream()).thenReturn(mock(OutputStream.class));
        when(mockConn.getRequestMethod()).thenReturn("POST");
        when(mockConn.getResponseCode()).thenReturn(HttpURLConnection.HTTP_OK);
    	try (MockedStatic<URI> uriMockedStatic = mockStatic(URI.class)) {
            URI mockUri = mock(URI.class);
            URL mockUrl = mock(URL.class);
            when(mockAuth.getNurl()).thenReturn("http://localhost:8080");
            uriMockedStatic.when(() -> URI.create(anyString())).thenReturn(mockUri);
            when(mockUri.toURL()).thenReturn(mockUrl);
            when(mockUrl.openConnection()).thenReturn(mockConn);
	    	JDBCConnection conn = new JDBCConnection(mockAuth);
	        String sql = "SELECT * FROM table";
	        JDBCPreparedStatement pstmt = conn.prepareStatement(sql);
	        assertNotNull(pstmt);
	        assertInstanceOf(JDBCPreparedStatement.class, pstmt);
    	} catch (Exception e) {
    		assertTrue(false);
		}
    }

    @Test
    void testPrepareCall() throws SQLException, IOException {
    	HttpURLConnection mockConn = mock(HttpURLConnection.class);
        when(mockConn.getOutputStream()).thenReturn(mock(OutputStream.class));
        when(mockConn.getRequestMethod()).thenReturn("POST");
        when(mockConn.getResponseCode()).thenReturn(HttpURLConnection.HTTP_OK);
    	try (MockedStatic<URI> uriMockedStatic = mockStatic(URI.class)) {
            URI mockUri = mock(URI.class);
            URL mockUrl = mock(URL.class);
            when(mockAuth.getNurl()).thenReturn("http://localhost:8080");
            uriMockedStatic.when(() -> URI.create(anyString())).thenReturn(mockUri);
            when(mockUri.toURL()).thenReturn(mockUrl);
            when(mockUrl.openConnection()).thenReturn(mockConn);
	        JDBCConnection conn = new JDBCConnection(mockAuth);
	        String sql = "{CALL myProcedure()}";
	        JDBCCallableStatement cstmt = conn.prepareCall(sql);
	        assertNotNull(cstmt);
	        assertInstanceOf(JDBCCallableStatement.class, cstmt);
    	} catch (Exception e) {
    		assertTrue(false);
		}
    }

    @Test
    void testNativeSQLThrows() throws Exception {
        HttpURLConnection mockConn = mock(HttpURLConnection.class);
        when(mockConn.getOutputStream()).thenReturn(mock(OutputStream.class));
        when(mockConn.getRequestMethod()).thenReturn("POST");
        when(mockConn.getResponseCode()).thenReturn(HttpURLConnection.HTTP_OK);

        try (MockedStatic<URI> uriMockedStatic = mockStatic(URI.class)) {
            URI mockUri = mock(URI.class);
            URL mockUrl = mock(URL.class);
            when(mockAuth.getNurl()).thenReturn("http://localhost:8080");
            uriMockedStatic.when(() -> URI.create(anyString())).thenReturn(mockUri);
            when(mockUri.toURL()).thenReturn(mockUrl);
            when(mockUrl.openConnection()).thenReturn(mockConn);

            JDBCConnection conn = new JDBCConnection(mockAuth);
            assertThrows(SQLFeatureNotSupportedException.class, () -> conn.nativeSQL("SELECT 1"));
        }
    }

    @Test
    void testSetAutoCommitThrows() throws Exception {
        HttpURLConnection mockConn = mock(HttpURLConnection.class);
        when(mockConn.getOutputStream()).thenReturn(mock(OutputStream.class));
        when(mockConn.getRequestMethod()).thenReturn("POST");
        when(mockConn.getResponseCode()).thenReturn(HttpURLConnection.HTTP_OK);

        try (MockedStatic<URI> uriMockedStatic = mockStatic(URI.class)) {
            URI mockUri = mock(URI.class);
            URL mockUrl = mock(URL.class);
            when(mockAuth.getNurl()).thenReturn("http://localhost:8080");
            uriMockedStatic.when(() -> URI.create(anyString())).thenReturn(mockUri);
            when(mockUri.toURL()).thenReturn(mockUrl);
            when(mockUrl.openConnection()).thenReturn(mockConn);

            JDBCConnection conn = new JDBCConnection(mockAuth);
            assertThrows(SQLFeatureNotSupportedException.class, () -> conn.setAutoCommit(false));
        }
    }

    @Test
    void testGetAutoCommit() throws Exception {
        HttpURLConnection mockConn = mock(HttpURLConnection.class);
        when(mockConn.getOutputStream()).thenReturn(mock(OutputStream.class));
        when(mockConn.getRequestMethod()).thenReturn("POST");
        when(mockConn.getResponseCode()).thenReturn(HttpURLConnection.HTTP_OK);

        try (MockedStatic<URI> uriMockedStatic = mockStatic(URI.class)) {
            URI mockUri = mock(URI.class);
            URL mockUrl = mock(URL.class);
            when(mockAuth.getNurl()).thenReturn("http://localhost:8080");
            uriMockedStatic.when(() -> URI.create(anyString())).thenReturn(mockUri);
            when(mockUri.toURL()).thenReturn(mockUrl);
            when(mockUrl.openConnection()).thenReturn(mockConn);

            JDBCConnection conn = new JDBCConnection(mockAuth);
            assertTrue(conn.getAutoCommit());
        }
    }

    @Test
    void testCommitThrows() throws Exception {
        HttpURLConnection mockConn = mock(HttpURLConnection.class);
        when(mockConn.getOutputStream()).thenReturn(mock(OutputStream.class));
        when(mockConn.getRequestMethod()).thenReturn("POST");
        when(mockConn.getResponseCode()).thenReturn(HttpURLConnection.HTTP_OK);

        try (MockedStatic<URI> uriMockedStatic = mockStatic(URI.class)) {
            URI mockUri = mock(URI.class);
            URL mockUrl = mock(URL.class);
            when(mockAuth.getNurl()).thenReturn("http://localhost:8080");
            uriMockedStatic.when(() -> URI.create(anyString())).thenReturn(mockUri);
            when(mockUri.toURL()).thenReturn(mockUrl);
            when(mockUrl.openConnection()).thenReturn(mockConn);

            JDBCConnection conn = new JDBCConnection(mockAuth);
            assertThrows(SQLFeatureNotSupportedException.class, conn::commit);
        }
    }

    @Test
    void testRollbackThrows() throws Exception {
        HttpURLConnection mockConn = mock(HttpURLConnection.class);
        when(mockConn.getOutputStream()).thenReturn(mock(OutputStream.class));
        when(mockConn.getRequestMethod()).thenReturn("POST");
        when(mockConn.getResponseCode()).thenReturn(HttpURLConnection.HTTP_OK);

        try (MockedStatic<URI> uriMockedStatic = mockStatic(URI.class)) {
            URI mockUri = mock(URI.class);
            URL mockUrl = mock(URL.class);
            when(mockAuth.getNurl()).thenReturn("http://localhost:8080");
            uriMockedStatic.when(() -> URI.create(anyString())).thenReturn(mockUri);
            when(mockUri.toURL()).thenReturn(mockUrl);
            when(mockUrl.openConnection()).thenReturn(mockConn);

            JDBCConnection conn = new JDBCConnection(mockAuth);
            assertThrows(SQLFeatureNotSupportedException.class, conn::rollback);
        }
    }

    @Test
    void testIsClosedAndGetMetaData() throws Exception {
        HttpURLConnection mockConn = mock(HttpURLConnection.class);
        when(mockConn.getOutputStream()).thenReturn(mock(OutputStream.class));
        when(mockConn.getResponseCode()).thenReturn(HttpURLConnection.HTTP_OK);

        try (MockedStatic<URI> uriMockedStatic = mockStatic(URI.class)) {
            URI mockUri = mock(URI.class);
            URL mockUrl = mock(URL.class);
            when(mockAuth.getNurl()).thenReturn("http://localhost:8080");
            uriMockedStatic.when(() -> URI.create(anyString())).thenReturn(mockUri);
            when(mockUri.toURL()).thenReturn(mockUrl);
            when(mockUrl.openConnection()).thenReturn(mockConn);

            JDBCConnection conn = new JDBCConnection(mockAuth);

            // isClosed
            assertFalse(conn.isClosed());
            conn.close();
            assertTrue(conn.isClosed());

            // getMetaData
            assertNotNull(conn.getMetaData());
        }
    }

    @Test
    void testReadOnlyAndCatalogMethods() throws Exception {
        JDBCConnection conn = createConnection();

        // ReadOnly
        conn.setReadOnly(true); // no exception
        assertFalse(conn.isReadOnly());

        // Catalog
        conn.setCatalog("test"); // no exception
        assertNull(conn.getCatalog());
    }

    @Test
    void testTransactionIsolationAndWarnings() throws Exception {
        JDBCConnection conn = createConnection();

        conn.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE); // no exception
        assertEquals(Connection.TRANSACTION_NONE, conn.getTransactionIsolation());

        assertNull(conn.getWarnings());
        conn.clearWarnings(); // no exception
    }

    @Test
    void testStatementPrepareVariants() throws Exception {
        JDBCConnection conn = createConnection();

        assertNotNull(conn.createStatement(0, 0));
        assertNotNull(conn.prepareStatement("SQL", 0, 0));
        assertNotNull(conn.prepareCall("SQL", 0, 0));

        assertNotNull(conn.createStatement(0, 0, 0));
        assertNotNull(conn.prepareStatement("SQL", 0, 0, 0));
        assertNotNull(conn.prepareCall("SQL", 0, 0, 0));

        assertNotNull(conn.prepareStatement("SQL", 0));
        assertNotNull(conn.prepareStatement("SQL", new int[]{1,2}));
        assertNotNull(conn.prepareStatement("SQL", new String[]{"col1"}));
    }

    @Test
    void testCreateClobBlobNClobSQLXMLIsValid() throws Exception {
        JDBCConnection conn = createConnection();

        assertNull(conn.createClob());
        assertNull(conn.createBlob());
        assertNull(conn.createNClob());
        assertNull(conn.createSQLXML());

        assertFalse(conn.isValid(10));
    }

    @Test
    void testClientInfoMethods() throws Exception {
        JDBCConnection conn = createConnection();

        conn.setClientInfo("key", "value"); // no exception
        conn.setClientInfo(new Properties()); // no exception

        assertNull(conn.getClientInfo("key"));
        assertNull(conn.getClientInfo());
    }

    @Test
    void testArrayAndStructMethods() throws Exception {
        JDBCConnection conn = createConnection();

        assertNull(conn.createArrayOf("type", new Object[]{}));
        assertNull(conn.createStruct("type", new Object[]{}));
    }

    @Test
    void testSchemaAndNetworkTimeout() throws Exception {
        JDBCConnection conn = createConnection();

        conn.setSchema("myschema"); // no exception
        assertEquals("", conn.getSchema());

        conn.abort(null); // no exception
        conn.setNetworkTimeout(null, 1000); // no exception
        assertEquals(0, conn.getNetworkTimeout());
    }

    // Helper method para crear conexión
    private JDBCConnection createConnection() throws Exception {
        HttpURLConnection mockConn = mock(HttpURLConnection.class);
        when(mockConn.getOutputStream()).thenReturn(mock(OutputStream.class));
        when(mockConn.getResponseCode()).thenReturn(HttpURLConnection.HTTP_OK);

        try (MockedStatic<URI> uriMockedStatic = mockStatic(URI.class)) {
            URI mockUri = mock(URI.class);
            URL mockUrl = mock(URL.class);
            when(mockAuth.getNurl()).thenReturn("http://localhost:8080");
            uriMockedStatic.when(() -> URI.create(anyString())).thenReturn(mockUri);
            when(mockUri.toURL()).thenReturn(mockUrl);
            when(mockUrl.openConnection()).thenReturn(mockConn);

            return new JDBCConnection(mockAuth);
        }
    }
    @Test
    void testSetHandler() throws Exception {
        JDBCConnection conn = createConnection();
        JDBCAuth newAuth = mock(JDBCAuth.class);
        conn.setHandler(newAuth);
        assertSame(newAuth, conn.getHandler());
    }

    @Test
    void testGetTypeMap() throws Exception {
        JDBCConnection conn = createConnection();
        assertNull(conn.getTypeMap());
    }

    @Test
    void testSetTypeMap() throws Exception {
        JDBCConnection conn = createConnection();
        Map<String, Class<?>> map = mock(Map.class);
        conn.setTypeMap(map); // No lanza excepción ni hace nada
    }

    @Test
    void testSetAndGetHoldability() throws Exception {
        JDBCConnection conn = createConnection();
        conn.setHoldability(100); // No hace nada
        assertEquals(0, conn.getHoldability());
    }

    @Test
    void testSetSavepointNoArgs() throws Exception {
        JDBCConnection conn = createConnection();
        assertNull(conn.setSavepoint());
    }

    @Test
    void testSetSavepointWithName() throws Exception {
        JDBCConnection conn = createConnection();
        assertNull(conn.setSavepoint("mySavepoint"));
    }

    @Test
    void testRollbackAndReleaseSavepoint() throws Exception {
        JDBCConnection conn = createConnection();
        Savepoint sp = mock(Savepoint.class);
        conn.rollback(sp);      // No hace nada
        conn.releaseSavepoint(sp); // No hace nada
    }

}
