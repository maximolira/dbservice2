package cl.telemodem.jdbcservice2.unit.driver;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.sql.Time;
import java.sql.Timestamp;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCAuth;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCConnection;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCPreparedStatement;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCRedirectException;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCResultSet;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCSocketClient;
import jakarta.websocket.CloseReason;
import jakarta.websocket.RemoteEndpoint;
import jakarta.websocket.Session;

class SocketClientAndResultSetNavTest {

    @Test
    void socketClientHandlesHandshakeRedirectTimeoutErrorAndChunkedQueries() throws Exception {
        // 1. Direct connection completes handshake immediately in onOpen
        JDBCSocketClient directClient = new JDBCSocketClient("ws://localhost:8080/ws/jdbc?token=t&direct=true");
        Session session = mock(Session.class);
        RemoteEndpoint.Async asyncRemote = mock(RemoteEndpoint.Async.class);
        when(session.isOpen()).thenReturn(true);
        when(session.getAsyncRemote()).thenReturn(asyncRemote);

        directClient.onOpen(session);
        directClient.awaitConnection(1, TimeUnit.SECONDS);

        // Send query with chunked response
        doAnswer(inv -> {
            directClient.onMessage("[{\"owner\":\"ADMIN\",");
            directClient.onMessage("\"resultArray\":[]}]");
            directClient.onMessage("END_OF_RESPONSE");
            return null;
        }).when(asyncRemote).sendText("SELECT 1");

        String resp = directClient.sendQuery("SELECT 1");
        assertTrue(resp.contains("ADMIN"));

        // Server error JSON throws SQLException
        doAnswer(inv -> {
            directClient.onMessage("[{\"error\":\"syntax error\"}]");
            directClient.onMessage("END_OF_RESPONSE");
            return null;
        }).when(asyncRemote).sendText("BAD SQL");
        assertThrows(SQLException.class, () -> directClient.sendQuery("BAD SQL"));

        // Empty response throws SQLException
        doAnswer(inv -> {
            directClient.onMessage("END_OF_RESPONSE");
            return null;
        }).when(asyncRemote).sendText("EMPTY");
        assertThrows(SQLException.class, () -> directClient.sendQuery("EMPTY"));

        directClient.close();
        verify(session).close();

        // 2. Redirect handshake throws JDBCRedirectException
        JDBCSocketClient redirectClient = new JDBCSocketClient("ws://node1:8080/ws/jdbc?token=t&direct=false");
        redirectClient.onMessage("ws://node2:8080/ws/jdbc");
        assertThrows(JDBCRedirectException.class, () -> redirectClient.awaitConnection(1, TimeUnit.SECONDS));

        // 3. Matching URL handshake succeeds
        JDBCSocketClient matchClient = new JDBCSocketClient("ws://node1:8080/ws/jdbc?token=t&direct=false");
        matchClient.onMessage("ws://node1:8080/ws/jdbc");
        matchClient.awaitConnection(1, TimeUnit.SECONDS);

        // 4. Unexpected handshake payload, onClose, onError, and timeout
        JDBCSocketClient badHandshake = new JDBCSocketClient("ws://node1:8080/ws/jdbc?token=t");
        badHandshake.onMessage("NOT_A_URL");
        assertThrows(Exception.class, () -> badHandshake.awaitConnection(1, TimeUnit.SECONDS));

        JDBCSocketClient closedClient = new JDBCSocketClient("ws://node1:8080/ws/jdbc?token=t");
        closedClient.onClose(session, new CloseReason(CloseReason.CloseCodes.NORMAL_CLOSURE, "bye"));
        assertThrows(Exception.class, () -> closedClient.awaitConnection(1, TimeUnit.SECONDS));

        JDBCSocketClient errClient = new JDBCSocketClient("ws://node1:8080/ws/jdbc?token=t");
        errClient.onError(session, new RuntimeException("net err"));
        assertThrows(Exception.class, () -> errClient.awaitConnection(1, TimeUnit.SECONDS));

        JDBCSocketClient timeoutClient = new JDBCSocketClient("ws://node1:8080/ws/jdbc?token=t");
        assertThrows(TimeoutException.class, () -> timeoutClient.awaitConnection(10, TimeUnit.MILLISECONDS));

        // sendQuery without open session throws SQLException
        assertThrows(SQLException.class, () -> timeoutClient.sendQuery("SELECT 1"));
    }

    @Test
    void resultSetNavigationAndAdditionalGettersWork() throws Exception {
        JSONArray meta = new JSONArray()
                .put(new JSONObject().put("name", "ID").put("type", "INTEGER").put("size", 10).put("isNullable", false))
                .put(new JSONObject().put("name", "NAME").put("type", "VARCHAR").put("size", 50).put("isNullable", true));

        JSONArray rows = new JSONArray()
                .put(new JSONObject().put("ID", 1).put("NAME", "one"))
                .put(new JSONObject().put("ID", 2).put("NAME", "two"));

        JDBCResultSet rs = new JDBCResultSet(rows, meta, "ADMIN");
        assertTrue(rs.isBeforeFirst());
        assertFalse(rs.isFirst());
        assertEquals(1, rs.findColumn("ID"));
        assertThrows(SQLException.class, () -> rs.findColumn("MISSING"));

        assertTrue(rs.first());
        assertTrue(rs.isFirst());
        assertFalse(rs.previous());
        assertEquals(1, rs.getInt(1));
        assertEquals(1, rs.getObject(1));
        assertEquals("one", rs.getObject("NAME"));

        assertTrue(rs.last());
        assertTrue(rs.isLast());
        assertEquals(2, rs.getInt(1));

        assertTrue(rs.previous());
        assertEquals(1, rs.getInt(1));

        assertTrue(rs.absolute(2));
        assertEquals(2, rs.getInt(1));
        assertFalse(rs.absolute(99));

        assertTrue(rs.relative(-1));
        assertEquals(1, rs.getInt(1));

        rs.afterLast();
        assertTrue(rs.isAfterLast());
        rs.beforeFirst();
        assertTrue(rs.isBeforeFirst());
        rs.close();
    }

    @Test
    void preparedStatementBindsAllNumericAndTemporalTypes() throws Exception {
        JDBCConnection conn = mock(JDBCConnection.class);
        JDBCAuth auth = mock(JDBCAuth.class);
        when(auth.getUsername()).thenReturn("ADMIN");
        when(conn.getHandler()).thenReturn(auth);
        when(conn.sendQuery(anyString())).thenReturn("[{\"owner\":\"ADMIN\",\"hasResultSet\":false,\"resultArray\":[],\"metadataArray\":[]}]");

        String sql = "INSERT INTO T VALUES (?,?,?,?,?,?,?,?,?)";
        JDBCPreparedStatement ps = new JDBCPreparedStatement(conn, sql);
        ps.setByte(1, (byte) 1);
        ps.setShort(2, (short) 2);
        ps.setFloat(3, 3.5f);
        ps.setDouble(4, 4.5);
        ps.setBigDecimal(5, new BigDecimal("5.5"));
        ps.setTime(6, Time.valueOf("12:00:00"));
        ps.setTimestamp(7, new Timestamp(0L));
        ps.setBytes(8, "hi".getBytes());
        ps.setObject(9, "obj");

        assertFalse(ps.execute());
        verify(conn).sendQuery(argThat(q ->
                q.contains("1") && q.contains("3.5") && q.contains("5.5") && q.contains("'obj'")));

        // execute() on SELECT returns true and preserves template for reuse
        JDBCPreparedStatement psSelect = new JDBCPreparedStatement(conn, "SELECT * FROM T WHERE ID = ?");
        psSelect.setInt(1, 77);
        assertTrue(psSelect.execute());
        assertNotNull(psSelect.getResultSet());
        psSelect.setInt(1, 88);
        assertTrue(psSelect.execute());
        verify(conn).sendQuery("SELECT * FROM T WHERE ID = 77");
        verify(conn).sendQuery("SELECT * FROM T WHERE ID = 88");
        ps.close();
        psSelect.close();
    }
}
