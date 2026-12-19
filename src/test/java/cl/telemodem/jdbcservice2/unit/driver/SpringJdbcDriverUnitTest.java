package cl.telemodem.jdbcservice2.unit.driver;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import java.sql.ParameterMetaData;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Types;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCAuth;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCConnection;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCDriver;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCPreparedStatement;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCResultSetMetaData;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCSocketClient;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCStatement;

class SpringJdbcDriverUnitTest {

    @Test
    void driverValidatesCredentialsAndAcceptsNullProperties() throws SQLException {
        JDBCDriver driver = new JDBCDriver();
        assertNull(driver.connect("jdbc:mysql://localhost:3306/db", null));

        SQLException missingCreds = assertThrows(SQLException.class,
                () -> driver.connect("jdbc:service:localhost:8080", null));
        assertEquals("08001", missingCreds.getSQLState());
    }

    @Test
    void connectionIsValidAndUnwrapBehaveCorrectly() throws Exception {
        JDBCAuth auth = new JDBCAuth("jdbc:service:localhost:8080", "admin", "admin", false);
        JDBCSocketClient client = mock(JDBCSocketClient.class);
        when(client.isOpen()).thenReturn(true);
        when(client.sendQuery("SELECT 1")).thenReturn("[{\"resultArray\":[{}],\"metadataArray\":[]}]");

        try (JDBCConnection conn = new JDBCConnection(auth, client)) {
            assertTrue(conn.isValid(2));
            assertSame(conn, conn.unwrap(JDBCConnection.class));
            assertThrows(SQLException.class, () -> conn.unwrap(String.class));
            assertThrows(SQLException.class, () -> conn.isValid(-1));

            when(client.sendQuery("SELECT 1")).thenThrow(new SQLException("closed", "08003"));
            assertFalse(conn.isValid(2));
        }
    }

    @Test
    void preparedStatementSupportsBatchParameterMetaDataFourArgSetObjectAndStatementUpdateCount() throws Exception {
        JDBCAuth auth = new JDBCAuth("jdbc:service:localhost:8080", "admin", "admin", false);
        JDBCSocketClient client = mock(JDBCSocketClient.class);
        when(client.sendQuery(anyString()))
                .thenReturn("[{\"resultArray\":[{\"AFFECTED_ROWS\":1}],\"metadataArray\":[]}]");

        try (JDBCConnection conn = new JDBCConnection(auth, client);
             JDBCPreparedStatement ps = conn.prepareStatement("INSERT INTO T (A, B) VALUES (?, '?')")) {
            ParameterMetaData pmd = ps.getParameterMetaData();
            assertNotNull(pmd);
            assertEquals(1, pmd.getParameterCount());
            assertEquals(Types.VARCHAR, pmd.getParameterType(1));

            ps.setObject(1, 42, Types.DECIMAL, 2);
            ps.addBatch();
            ps.setNString(1, "hello");
            ps.addBatch();
            int[] counts = ps.executeBatch();
            assertArrayEquals(new int[]{1, 1}, counts);
            assertEquals(1, ps.getUpdateCount());
        }

        try (JDBCConnection conn = new JDBCConnection(auth, client);
             JDBCStatement st = conn.createStatement()) {
            assertEquals(1, st.executeUpdate("DELETE FROM T"));
            assertEquals(1, st.getUpdateCount());
        }
    }

    @Test
    void resultSetMetaDataResolvesSqlTypesAndJavaClasses() throws SQLException {
        JSONArray meta = new JSONArray()
                .put(new JSONObject().put("name", "ID").put("type", "INTEGER").put("size", 10).put("isNullable", false))
                .put(new JSONObject().put("name", "TOTAL").put("type", Types.BIGINT).put("size", 19).put("isNullable", true))
                .put(new JSONObject().put("name", "NAME").put("type", "VARCHAR").put("size", 100));

        JDBCResultSetMetaData rsmd = new JDBCResultSetMetaData(meta, "ADMIN");
        assertEquals(Types.INTEGER, rsmd.getColumnType(1));
        assertEquals("INTEGER", rsmd.getColumnTypeName(1));
        assertEquals(Integer.class.getName(), rsmd.getColumnClassName(1));
        assertEquals(ResultSetMetaData.columnNoNulls, rsmd.isNullable(1));

        assertEquals(Types.BIGINT, rsmd.getColumnType(2));
        assertEquals("BIGINT", rsmd.getColumnTypeName(2));
        assertEquals(Long.class.getName(), rsmd.getColumnClassName(2));
        assertEquals(ResultSetMetaData.columnNullable, rsmd.isNullable(2));

        assertEquals(Types.VARCHAR, rsmd.getColumnType(3));
        assertEquals(String.class.getName(), rsmd.getColumnClassName(3));
    }
}
