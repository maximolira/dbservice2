package cl.telemodem.jdbcservice2.unit.driver;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.sql.Time;
import java.sql.Timestamp;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCAuth;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCConnection;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCRedirectException;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCResultSet;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCSocketClient;

class DriverJdbcHardeningTest {

    @Test
    void resultSetCoversAllTypedGettersNullsAndOutOfRangeColumns() throws Exception {
        JSONArray meta = new JSONArray()
                .put(new JSONObject().put("name", "B").put("type", "TINYINT").put("size", 1).put("isNullable", false))
                .put(new JSONObject().put("name", "S").put("type", "SMALLINT").put("size", 5).put("isNullable", false))
                .put(new JSONObject().put("name", "F").put("type", "FLOAT").put("size", 10).put("isNullable", false))
                .put(new JSONObject().put("name", "BD").put("type", "DECIMAL").put("size", 10).put("isNullable", false))
                .put(new JSONObject().put("name", "BIN").put("type", "VARBINARY").put("size", 50).put("isNullable", true))
                .put(new JSONObject().put("name", "DT").put("type", "DATE").put("size", 10).put("isNullable", true))
                .put(new JSONObject().put("name", "TM").put("type", "TIME").put("size", 8).put("isNullable", true))
                .put(new JSONObject().put("name", "TS").put("type", "TIMESTAMP").put("size", 20).put("isNullable", true));

        JSONArray rows = new JSONArray()
                .put(new JSONObject()
                        .put("B", 3)
                        .put("S", 12)
                        .put("F", 1.5)
                        .put("BD", 12.34)
                        .put("BIN", "abc")
                        .put("DT", "2026-01-15")
                        .put("TM", "10:20:30")
                        .put("TS", "2026-01-15 10:20:30"))
                .put(new JSONObject()
                        .put("B", 0));

        JDBCResultSet rs = new JDBCResultSet(rows, meta, "ADMIN");
        assertTrue(rs.next());
        assertEquals((byte) 3, rs.getByte(1));
        assertEquals((short) 12, rs.getShort(2));
        assertEquals(1.5f, rs.getFloat(3), 0.01f);
        assertEquals(new BigDecimal("12.34"), rs.getBigDecimal(4, 2));
        assertArrayEquals("abc".getBytes(), rs.getBytes(5));
        assertEquals(Date.valueOf("2026-01-15"), rs.getDate(6));
        assertEquals(Time.valueOf("10:20:30"), rs.getTime(7));
        assertEquals(Timestamp.valueOf("2026-01-15 10:20:30"), rs.getTimestamp(8));

        assertThrows(SQLException.class, () -> rs.getColumnLabel(0));
        assertThrows(SQLException.class, () -> rs.getColumnLabel(99));

        // Second row with missing optional columns
        assertTrue(rs.next());
        assertNull(rs.getBytes(5));
        assertNull(rs.getDate(6));
        assertNull(rs.getTime(7));
        assertNull(rs.getTimestamp(8));
        assertFalse(rs.next());
        rs.close();
    }

    @Test
    void connectionHandlesQueryErrorsWrapperAndUnreachableEndpoint() throws Exception {
        JDBCAuth auth = new JDBCAuth("jdbc:service:localhost:65432", "admin", "admin", false);
        assertThrows(SQLException.class, () -> new JDBCConnection(auth));

        JDBCSocketClient clientMock = mock(JDBCSocketClient.class);
        JDBCConnection conn = new JDBCConnection(auth, clientMock);
        assertTrue(conn.isWrapperFor(JDBCConnection.class));
        assertThrows(SQLFeatureNotSupportedException.class, () -> conn.unwrap(String.class));
        assertNotNull(conn.createStatement());
        assertNotNull(conn.prepareStatement("SELECT 1"));
        assertNotNull(conn.prepareCall("CALL P()"));
        assertEquals(auth, conn.getHandler());

        when(clientMock.sendQuery("SELECT 1")).thenThrow(new RuntimeException("closed"));
        assertThrows(SQLException.class, () -> conn.sendQuery("SELECT 1"));

        conn.close();
    }

    @Test
    void redirectExceptionStoresLeaderUrl() {
        JDBCRedirectException ex = new JDBCRedirectException("ws://leader:8080/ws/jdbc");
        assertEquals("ws://leader:8080/ws/jdbc", ex.getLeaderUrl());
    }
}
