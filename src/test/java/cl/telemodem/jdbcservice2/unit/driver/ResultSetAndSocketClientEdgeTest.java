package cl.telemodem.jdbcservice2.unit.driver;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.SQLException;
import java.sql.Time;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.concurrent.TimeUnit;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCRedirectException;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCResultSet;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCSocketClient;
import jakarta.websocket.CloseReason;
import jakarta.websocket.RemoteEndpoint;
import jakarta.websocket.Session;

class ResultSetAndSocketClientEdgeTest {

    @Test
    void resultSetHandlesJsonNullsMalformedDatesAndOutOfBoundsCursor() throws Exception {
        JSONArray meta = new JSONArray()
                .put(new JSONObject().put("name", "ID").put("type", Types.INTEGER))
                .put(new JSONObject().put("name", "FLAG").put("type", Types.BOOLEAN))
                .put(new JSONObject().put("name", "PRICE").put("type", Types.DOUBLE))
                .put(new JSONObject().put("name", "DT").put("type", Types.DATE))
                .put(new JSONObject().put("name", "TM").put("type", Types.TIME))
                .put(new JSONObject().put("name", "TS").put("type", Types.TIMESTAMP));

        JSONArray rows = new JSONArray()
                .put(new JSONObject()
                        .put("ID", JSONObject.NULL)
                        .put("FLAG", "notABool")
                        .put("PRICE", "notADouble")
                        .put("DT", "bad-date")
                        .put("TM", "bad-time")
                        .put("TS", "bad-ts"))
                .put(new JSONObject()
                        .put("ID", 7)
                        .put("FLAG", true)
                        .put("PRICE", 12.34)
                        .put("DT", "2026-01-15")
                        .put("TM", "10:20:30")
                        .put("TS", "2026-01-15 10:20:30"));

        try (JDBCResultSet rs = new JDBCResultSet(rows, meta, "ADMIN")) {
            assertThrows(SQLException.class, () -> rs.getString("ID"));
            assertNull(rs.getObject("ID"));

            assertFalse(rs.absolute(0));
            assertFalse(rs.absolute(-1));
            assertTrue(rs.absolute(1));
            assertFalse(rs.relative(5));
            assertFalse(rs.relative(-5));

            assertNull(rs.getString("ID"));
            assertTrue(rs.wasNull());
            assertEquals(0, rs.getInt("ID"));
            assertFalse(rs.getBoolean("FLAG"));
            assertEquals(0.0, rs.getDouble("PRICE"));
            assertEquals(new BigDecimal("0.00"), rs.getBigDecimal("PRICE", 2));
            assertNull(rs.getObject("ID"));

            assertThrows(IllegalArgumentException.class, () -> rs.getDate("DT"));
            assertThrows(IllegalArgumentException.class, () -> rs.getTime("TM"));
            assertThrows(IllegalArgumentException.class, () -> rs.getTimestamp("TS"));

            assertTrue(rs.relative(1));
            assertEquals(2, rs.getRow());
            assertEquals(7, rs.getInt("ID"));
            assertEquals(Date.valueOf("2026-01-15"), rs.getDate("DT"));
            assertEquals(Time.valueOf("10:20:30"), rs.getTime("TM"));
            assertEquals(Timestamp.valueOf("2026-01-15 10:20:30"), rs.getTimestamp("TS"));
            assertTrue(rs.previous());
            assertEquals(1, rs.getRow());
        }
    }

    @Test
    void socketClientHandlesPostHandshakeRedirectInterruptAndCloseCallbacks() throws Exception {
        JDBCSocketClient directClient = new JDBCSocketClient("ws://localhost:8081/ws/jdbc?token=t&direct=true");
        Session session = mock(Session.class);
        RemoteEndpoint.Async async = mock(RemoteEndpoint.Async.class);
        when(session.isOpen()).thenReturn(true);
        when(session.getAsyncRemote()).thenReturn(async);

        directClient.onOpen(session);
        directClient.awaitConnection(1, TimeUnit.SECONDS);

        // Redirect message arriving after handshake does not break or enqueue
        directClient.onMessage("ws://localhost:8082/ws/jdbc");
        directClient.onClose(session, new CloseReason(CloseReason.CloseCodes.NORMAL_CLOSURE, "bye"));
        directClient.onError(session, new RuntimeException("post-handshake error"));

        // Interruption during sendQuery
        Thread.currentThread().interrupt();
        try {
            assertThrows(SQLException.class, () -> directClient.sendQuery("SELECT 1"));
        } finally {
            Thread.interrupted(); // clear interrupt flag
        }

        // Server error payload
        doAnswer(inv -> {
            directClient.onMessage("[{\"error\":\"boom\"}]");
            directClient.onMessage("END_OF_RESPONSE");
            return null;
        }).when(async).sendText(anyString());
        SQLException err = assertThrows(SQLException.class, () -> directClient.sendQuery("SELECT 1"));
        assertTrue(err.getMessage().contains("boom"));

        // Empty array payload
        doAnswer(inv -> {
            directClient.onMessage("[]");
            directClient.onMessage("END_OF_RESPONSE");
            return null;
        }).when(async).sendText(anyString());
        assertThrows(SQLException.class, () -> directClient.sendQuery("SELECT 1"));

        directClient.close();
        verify(session).close();

        // Pre-handshake close / error / redirect
        JDBCSocketClient redirectClient = new JDBCSocketClient("ws://localhost:8082/ws/jdbc?token=t");
        redirectClient.onMessage("ws://localhost:8081/ws/jdbc");
        assertThrows(JDBCRedirectException.class, () -> redirectClient.awaitConnection(1, TimeUnit.SECONDS));

        JDBCSocketClient closedClient = new JDBCSocketClient("ws://localhost:8081/ws/jdbc?token=t");
        closedClient.onClose(session, new CloseReason(CloseReason.CloseCodes.GOING_AWAY, "down"));
        assertThrows(Exception.class, () -> closedClient.awaitConnection(1, TimeUnit.SECONDS));

        JDBCSocketClient uninitClient = new JDBCSocketClient("ws://localhost:8081/ws/jdbc?token=t");
        assertThrows(SQLException.class, () -> uninitClient.sendQuery("SELECT 1"));
    }
}
