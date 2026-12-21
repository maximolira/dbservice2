package cl.telemodem.jdbcservice2.unit.driver;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCResultSetMetaData;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;

class JDBCResultSetMetaDataTest {

    private JDBCResultSetMetaData metaData;
    private JSONArray jsonArray;

    @BeforeEach
    void setUp() throws JSONException {
        jsonArray = new JSONArray();
        jsonArray.put(new JSONObject().put("name", "id").put("size", 10));
        jsonArray.put(new JSONObject().put("name", "name").put("size", 255));

        metaData = new JDBCResultSetMetaData(jsonArray, "myschema");
    }

    @Test
    void testGetColumnCount() throws SQLException {
        assertEquals(2, metaData.getColumnCount());
    }

    @Test
    void testGetColumnDisplaySize_validColumn() throws SQLException {
        assertEquals(10, metaData.getColumnDisplaySize(1));
        assertEquals(255, metaData.getColumnDisplaySize(2));
    }

    @Test
    void testGetColumnDisplaySize_invalidColumn() {
        SQLException ex = assertThrows(SQLException.class,
                () -> metaData.getColumnDisplaySize(3));
        assertTrue(ex.getMessage().contains("no existe la columna"));
    }

    @Test
    void testGetColumnLabel_validColumn() throws SQLException {
        assertEquals("id", metaData.getColumnLabel(1));
        assertEquals("name", metaData.getColumnLabel(2));
    }

    @Test
    void testGetColumnLabel_invalidColumn() {
        SQLException ex = assertThrows(SQLException.class,
                () -> metaData.getColumnLabel(5));
        assertTrue(ex.getMessage().contains("no existe la columna"));
    }

    @Test
    void testGetColumnName_validColumn() throws SQLException {
        assertEquals("id", metaData.getColumnName(1));
        assertEquals("name", metaData.getColumnName(2));
    }

    @Test
    void testGetColumnName_invalidColumn() {
        assertThrows(SQLException.class, () -> metaData.getColumnName(10));
    }

    @Test
    void testGetSchemaName() throws SQLException {
        assertEquals("myschema", metaData.getSchemaName(1));
        assertEquals("myschema", metaData.getSchemaName(2));
    }

    @Test
    void testDefaults_returnExpectedValues() throws SQLException {
        assertFalse(metaData.isAutoIncrement(1));
        assertFalse(metaData.isCaseSensitive(1));
        assertFalse(metaData.isSearchable(1));
        assertFalse(metaData.isCurrency(1));
        assertEquals(java.sql.ResultSetMetaData.columnNullableUnknown, metaData.isNullable(1));
        assertFalse(metaData.isSigned(1));
        assertTrue(metaData.getPrecision(1) > 0);
        assertEquals(0, metaData.getScale(1));
        assertEquals("", metaData.getTableName(1));
        assertEquals("", metaData.getCatalogName(1));
        assertEquals(java.sql.Types.VARCHAR, metaData.getColumnType(1));
        assertEquals("VARCHAR", metaData.getColumnTypeName(1));
        assertFalse(metaData.isReadOnly(1));
        assertFalse(metaData.isWritable(1));
        assertFalse(metaData.isDefinitelyWritable(1));
        assertEquals(String.class.getName(), metaData.getColumnClassName(1));
    }

    @Test
    void testUnwrapAndIsWrapper() throws SQLException {
        assertThrows(java.sql.SQLFeatureNotSupportedException.class, () -> metaData.unwrap(String.class));
        assertFalse(metaData.isWrapperFor(String.class));
        assertTrue(metaData.isWrapperFor(java.sql.ResultSetMetaData.class));
        assertSame(metaData, metaData.unwrap(java.sql.ResultSetMetaData.class));
    }

    @Test
    void testGetPrecisionAndTypeMappingAcrossSqlTypes() throws SQLException {
        org.json.JSONArray cols = new org.json.JSONArray()
                .put(new org.json.JSONObject().put("name", "c_int").put("type", "INTEGER").put("size", 0))
                .put(new org.json.JSONObject().put("name", "c_big").put("type", "BIGINT").put("size", 0))
                .put(new org.json.JSONObject().put("name", "c_dbl").put("type", "DOUBLE").put("size", 0))
                .put(new org.json.JSONObject().put("name", "c_dec").put("type", "DECIMAL").put("size", 0))
                .put(new org.json.JSONObject().put("name", "c_bool").put("type", "BOOLEAN").put("size", 0))
                .put(new org.json.JSONObject().put("name", "c_date").put("type", "DATE").put("size", 0))
                .put(new org.json.JSONObject().put("name", "c_time").put("type", "TIME").put("size", 0))
                .put(new org.json.JSONObject().put("name", "c_ts").put("type", "TIMESTAMP").put("size", 0))
                .put(new org.json.JSONObject().put("name", "c_var").put("type", "VARCHAR").put("size", 120));

        cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCResultSetMetaData md =
                new cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCResultSetMetaData(cols, "ADMIN");

        assertEquals(10, md.getPrecision(1));
        assertEquals(19, md.getPrecision(2));
        assertEquals(15, md.getPrecision(3));
        assertEquals(38, md.getPrecision(4));
        assertEquals(1, md.getPrecision(5));
        assertEquals(10, md.getPrecision(6));
        assertEquals(8, md.getPrecision(7));
        assertEquals(26, md.getPrecision(8));
        assertEquals(120, md.getPrecision(9));
        assertEquals(0, md.getPrecision(99));
    }
}
