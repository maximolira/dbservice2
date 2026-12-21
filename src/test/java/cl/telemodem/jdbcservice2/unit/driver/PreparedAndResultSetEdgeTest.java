package cl.telemodem.jdbcservice2.unit.driver;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.sql.Date;
import java.sql.SQLException;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCAuth;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCConnection;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCPreparedStatement;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCResultSet;

class PreparedAndResultSetEdgeTest {

    @Test
    void preparedStatementBindsParametersEscapesQuotesAndWrapsErrors() throws Exception {
        JDBCConnection conn = mock(JDBCConnection.class);
        JDBCAuth auth = mock(JDBCAuth.class);
        when(auth.getUsername()).thenReturn("ADMIN");
        when(conn.getHandler()).thenReturn(auth);
        String sql = "SELECT * FROM T WHERE A = ? AND B = ? AND C = ? AND D = ? AND E = ? AND F = ? AND G = '?'";
        JDBCPreparedStatement ps = new JDBCPreparedStatement(conn, sql);

        ps.setString(1, "O'Reilly");
        ps.setBoolean(2, true);
        ps.setInt(3, 42);
        ps.setNull(4, java.sql.Types.VARCHAR);
        ps.setBytes(5, new byte[0]);
        ps.setDate(6, Date.valueOf("2026-01-01"));

        String emptyResponse = "[{\"owner\":\"ADMIN\",\"hasResultSet\":true,\"resultArray\":[],\"metadataArray\":[]}]";
        when(conn.sendQuery(anyString())).thenReturn(emptyResponse);

        var rs = ps.executeQuery();
        assertNotNull(rs);
        verify(conn).sendQuery(argThat(q ->
                q.contains("'O''Reilly'")
                        && q.contains("TRUE")
                        && q.contains("42")
                        && q.contains("NULL")
                        && q.contains("G = '?'")));

        // Reusable PreparedStatement keeps template across executions
        JDBCPreparedStatement reusable = new JDBCPreparedStatement(conn, "SELECT * FROM T WHERE ID = ?");
        reusable.setInt(1, 10);
        reusable.executeQuery();
        reusable.setInt(1, 20);
        reusable.executeQuery();
        verify(conn).sendQuery("SELECT * FROM T WHERE ID = 10");
        verify(conn).sendQuery("SELECT * FROM T WHERE ID = 20");

        // Error from connection is wrapped in SQLException
        JDBCPreparedStatement psErr = new JDBCPreparedStatement(conn, "INSERT INTO T VALUES (?)");
        psErr.setLong(1, 99L);
        when(conn.sendQuery(anyString())).thenThrow(new RuntimeException("ws down"));
        assertThrows(SQLException.class, psErr::executeUpdate);

        psErr.clearParameters();
        psErr.close();
        ps.close();
        reusable.close();
    }

    @Test
    void resultSetReadsTypedColumnsAndHandlesEmpty() throws Exception {
        JSONArray meta = new JSONArray()
                .put(new JSONObject().put("name", "ID").put("type", "INTEGER").put("size", 10).put("isNullable", false))
                .put(new JSONObject().put("name", "NAME").put("type", "VARCHAR").put("size", 50).put("isNullable", true))
                .put(new JSONObject().put("name", "ACTIVE").put("type", "BOOLEAN").put("size", 1).put("isNullable", false))
                .put(new JSONObject().put("name", "SCORE").put("type", "DOUBLE").put("size", 10).put("isNullable", false));

        JSONArray rows = new JSONArray()
                .put(new JSONObject().put("ID", 7).put("NAME", JSONObject.NULL).put("ACTIVE", true).put("SCORE", 9.5));

        JDBCResultSet rs = new JDBCResultSet(rows, meta, "ADMIN");
        assertTrue(rs.wasNull()); // before first row, currentRow is null
        assertThrows(SQLException.class, () -> rs.getString(1));
        assertTrue(rs.next());
        assertFalse(rs.wasNull());

        assertEquals(7, rs.getInt(1));
        assertEquals(7L, rs.getLong("ID"));
        assertNull(rs.getString(2));
        assertTrue(rs.wasNull());
        assertNull(rs.getString("MISSING_COL"));
        assertTrue(rs.wasNull());
        assertEquals("7", rs.getString(1));
        assertFalse(rs.wasNull());
        assertTrue(rs.getBoolean(3));
        assertEquals(9.5, rs.getDouble("SCORE"), 0.001);

        assertFalse(rs.next());
        rs.close();
    }
}
