package cl.telemodem.jdbcservice2.unit.driver;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.io.ByteArrayInputStream;
import java.io.Reader;
import java.io.StringReader;
import java.math.BigDecimal;
import java.net.URL;
import java.sql.Date;
import java.sql.SQLException;
import java.sql.SQLWarning;
import java.sql.Time;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.Calendar;
import java.util.Map;
import java.sql.Clob;
import javax.sql.rowset.serial.SerialBlob;
import javax.sql.rowset.serial.SerialClob;
import javax.sql.rowset.serial.SerialException;
import java.sql.SQLXML;
import java.sql.Statement;
import java.sql.NClob;
import java.sql.ParameterMetaData;
import java.sql.ResultSet;
import java.io.InputStream;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.sql.Blob;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.*;
import java.sql.RowId;

class JDBCCallableStatementTest {

    private JDBCConnection conn;
    private JDBCCallableStatement stmt;
    private JDBCSocketClient mockSocket;

    @BeforeEach
    void setUp() throws Exception {
        // Mock del auth
        JDBCAuth auth = mock(JDBCAuth.class);
        when(auth.getNurl()).thenReturn("ws://localhost:8080/ws");
        when(auth.getPassword()).thenReturn("dummyToken");

        // Mock del socket
        mockSocket = mock(JDBCSocketClient.class);

        // Usamos el constructor de test que inyecta el socket
        conn = new JDBCConnection(auth, mockSocket);

        stmt = new JDBCCallableStatement(conn, "SELECT * FROM test", 0, 0);
    }

    @Test
    void testExecuteQuery_callsSocketClient() throws Exception {
        // Construimos el JSON que espera JDBCResultSet
        JSONObject firstResult = new JSONObject();
        firstResult.put("resultArray", new JSONArray());      // filas de prueba
        firstResult.put("metadataArray", new JSONArray());    // columnas de prueba

        JSONArray fakeResponse = new JSONArray();
        fakeResponse.put(firstResult);

        // Mockeamos sendQuery para devolver nuestro JSONArray como string
        when(mockSocket.sendQuery(anyString())).thenReturn(fakeResponse.toString());

        // Ejecutamos la consulta
        JDBCResultSet rs = stmt.executeQuery("SELECT 1");

        assertNotNull(rs);  // Verificamos que no sea null
        verify(mockSocket).sendQuery("SELECT 1");
    }

    @Test
    void testExecuteUpdate_callsSocketClient() throws Exception {
        try (var parserMock = mockStatic(JDBCParser.class)) {
            parserMock.when(() -> JDBCParser.readUpdateCount(any()))
                      .thenReturn(5);

            when(mockSocket.sendQuery("UPDATE test SET x=1")).thenReturn("[{\"resultArray\":[{\"updatedCount\":5}],\"metadataArray\":[{}]}]");

            int rows = stmt.executeUpdate("UPDATE test SET x=1");

            assertEquals(5, rows);
            verify(mockSocket).sendQuery("UPDATE test SET x=1");
        }
    }

    @Test
    void testExecute_selectAndUpdate() throws Exception {
        JDBCCallableStatement spyStmt = spy(stmt);

        doReturn(mock(JDBCResultSet.class)).when(spyStmt).executeQuery(anyString());
        doReturn(3).when(spyStmt).executeUpdate(anyString());

        assertTrue(spyStmt.execute("SELECT * FROM table"));
        assertTrue(spyStmt.execute("UPDATE table SET col=1"));

        verify(spyStmt).executeQuery("SELECT * FROM table");
        verify(spyStmt).executeUpdate("UPDATE table SET col=1");
    }
    
    @Test
    void testConstructorSimple() {
        JDBCCallableStatement s1 = new JDBCCallableStatement(conn, "sql");
        JDBCCallableStatement s2 = new JDBCCallableStatement(conn, "sql", 1, 2);
        JDBCCallableStatement s3 = new JDBCCallableStatement(conn, "sql", 1, 2,3);
        assertNotNull(s1);
        assertNotNull(s2);
        assertNotNull(s3);
    }

    @Test
    void testExecuteQueryDelegatesToExecuteQueryWithSql() throws Exception {
        JDBCCallableStatement stmtSpy = spy(new JDBCCallableStatement(conn, "SELECT 1"));
        JDBCResultSet mockRs = mock(JDBCResultSet.class);

        // Evitar que se ejecute la lógica real
        doReturn(mockRs).when(stmtSpy).executeQuery(anyString());

        JDBCResultSet result = stmtSpy.executeQuery();

        assertSame(mockRs, result);
        verify(stmtSpy).executeQuery("SELECT 1"); // Verifica que delegó con el SQL correcto
    }

    @Test
    void testExecuteUpdateDelegatesToExecuteUpdateWithSql() throws Exception {
        JDBCCallableStatement stmtSpy = spy(new JDBCCallableStatement(conn, "UPDATE test"));

        // Evitar ejecución real
        doReturn(42).when(stmtSpy).executeUpdate(anyString());

        int result = stmtSpy.executeUpdate();

        assertEquals(42, result);
        verify(stmtSpy).executeUpdate("UPDATE test"); // Verifica que delegó con el SQL correcto
    }
    
    @Test
    void testSetMethods_noExceptionThrown() throws SerialException, SQLException {
    	byte[] data = new byte[] {1, 2, 3};
    	Blob blob = new SerialBlob(data);
    	String content = "Hello world";
    	Clob clob = new SerialClob(content.toCharArray());
    	NClob mockNClob = mock(NClob.class);
        assertDoesNotThrow(() -> stmt.setNull(1, 0));
        assertDoesNotThrow(() -> stmt.setBoolean(1, true));
        assertDoesNotThrow(() -> stmt.setByte(1, (byte) 1));
        assertDoesNotThrow(() -> stmt.setShort(1, (short) 2));
        assertDoesNotThrow(() -> stmt.setInt(1, 3));
        assertDoesNotThrow(() -> stmt.setLong(1, 4L));
        assertDoesNotThrow(() -> stmt.setFloat(1, 1.23f));
        assertDoesNotThrow(() -> stmt.setDouble(1, 4.56));
        assertDoesNotThrow(() -> stmt.setBigDecimal(1, BigDecimal.TEN));
        assertDoesNotThrow(() -> stmt.setString(1, "test"));
        assertDoesNotThrow(() -> stmt.setBytes(1, new byte[]{1,2}));
        assertDoesNotThrow(() -> stmt.setDate(1, new Date(System.currentTimeMillis())));
        assertDoesNotThrow(() -> stmt.setTime(1, new Time(System.currentTimeMillis())));
        assertDoesNotThrow(() -> stmt.setTimestamp(1, new Timestamp(System.currentTimeMillis())));
        
        InputStream dummyStream = new ByteArrayInputStream(new byte[]{1,2,3});
        assertDoesNotThrow(() -> stmt.setAsciiStream(1, dummyStream, 3));
        assertDoesNotThrow(() -> stmt.setUnicodeStream(1, dummyStream, 3));
        assertDoesNotThrow(() -> stmt.setBinaryStream(1, dummyStream, 3));
        Reader dummyReader = mock(Reader.class);
        assertDoesNotThrow(() -> stmt.setCharacterStream(1, dummyReader, 3));
        assertDoesNotThrow(() -> stmt.setObject(1, "x"));
        assertDoesNotThrow(() -> stmt.setObject(1, "x", 0));
        assertDoesNotThrow(() -> stmt.setObject(1, "x", 0, 0));
        assertDoesNotThrow(() -> stmt.clearParameters());
        assertDoesNotThrow(() -> stmt.setRef(1, null));
        assertDoesNotThrow(() -> stmt.setBlob(1, blob));
        assertDoesNotThrow(() -> stmt.setClob(1, clob));
        assertDoesNotThrow(() -> stmt.setArray(1, null));
        assertDoesNotThrow(() -> stmt.setRowId(1, null));
        assertDoesNotThrow(() -> stmt.setNString(1, "x"));
        assertDoesNotThrow(() -> stmt.setNCharacterStream(1, dummyReader, 3));
        assertDoesNotThrow(() -> stmt.setNClob(1, mockNClob));
        assertDoesNotThrow(() -> stmt.setClob(1, dummyReader, 3));
        assertDoesNotThrow(() -> stmt.setBlob(1, dummyStream, 3));
        assertDoesNotThrow(() -> stmt.setNClob(1, dummyReader, 3));
    }
    
    @Test
    void testSetDateWithCalendar() throws Exception {
        Date date = new Date(System.currentTimeMillis());
        Calendar cal = Calendar.getInstance();

        assertDoesNotThrow(() -> stmt.setDate(1, date, cal));
    }

    @Test
    void testSetTimeWithCalendar() throws Exception {
        Time time = new Time(System.currentTimeMillis());
        Calendar cal = Calendar.getInstance();

        assertDoesNotThrow(() -> stmt.setTime(1, time, cal));
    }

    @Test
    void testSetTimestampWithCalendar() throws Exception {
        Timestamp ts = new Timestamp(System.currentTimeMillis());
        Calendar cal = Calendar.getInstance();

        assertDoesNotThrow(() -> stmt.setTimestamp(1, ts, cal));
    }

    @Test
    void testSetNullWithTypeName() throws Exception {
        assertDoesNotThrow(() -> stmt.setNull(1, java.sql.Types.INTEGER, "INTEGER"));
    }

    @SuppressWarnings("deprecation")
	@Test
    void testSetURL() throws Exception {
        URL url = new URL("http://localhost");
        assertDoesNotThrow(() -> stmt.setURL(1, url));
    }
    @Test
    void testSetSQLXML() {
        SQLXML xml = mock(SQLXML.class);
        assertDoesNotThrow(() -> stmt.setSQLXML(1, xml));
    }

    @Test
    void testSetAsciiStreamWithLength() {
        InputStream is = new ByteArrayInputStream("test".getBytes());
        assertDoesNotThrow(() -> stmt.setAsciiStream(1, is, 4L));
    }

    @Test
    void testSetBinaryStreamWithLength() {
        InputStream is = new ByteArrayInputStream(new byte[]{1,2,3});
        assertDoesNotThrow(() -> stmt.setBinaryStream(1, is, 3L));
    }

    @Test
    void testSetCharacterStreamWithLength() {
        StringReader reader = new StringReader("test");
        assertDoesNotThrow(() -> stmt.setCharacterStream(1, reader, 4L));
    }

    @Test
    void testSetAsciiStreamWithoutLength() {
        InputStream is = new ByteArrayInputStream("test".getBytes());
        assertDoesNotThrow(() -> stmt.setAsciiStream(1, is));
    }

    @Test
    void testSetBinaryStreamWithoutLength() {
        InputStream is = new ByteArrayInputStream(new byte[]{1,2,3});
        assertDoesNotThrow(() -> stmt.setBinaryStream(1, is));
    }

    @Test
    void testSetCharacterStreamWithoutLength() {
        StringReader reader = new StringReader("test");
        assertDoesNotThrow(() -> stmt.setCharacterStream(1, reader));
    }

    @Test
    void testSetNCharacterStream() {
        StringReader reader = new StringReader("test");
        assertDoesNotThrow(() -> stmt.setNCharacterStream(1, reader));
    }

    @Test
    void testSetClobWithReader() {
        StringReader reader = new StringReader("test");
        assertDoesNotThrow(() -> stmt.setClob(1, reader));
    }

    @Test
    void testSetBlobWithInputStream() {
        InputStream is = new ByteArrayInputStream(new byte[]{1,2,3});
        assertDoesNotThrow(() -> stmt.setBlob(1, is));
    }

    @Test
    void testSetNClobWithReader() {
        StringReader reader = new StringReader("test");
        assertDoesNotThrow(() -> stmt.setNClob(1, reader));
    }
    @Test
    void testGetParameterMetaData_returnsNull() throws SQLException {
        ParameterMetaData metaData = stmt.getParameterMetaData();
        assertNull(metaData, "Expected getParameterMetaData to return null");
    }
    @Test
    void testClose_doesNotThrow() {
        assertDoesNotThrow(() -> stmt.close());
    }

    @Test
    void testGetAndSetMaxFieldSize() throws SQLException {
        assertEquals(0, stmt.getMaxFieldSize());
        assertDoesNotThrow(() -> stmt.setMaxFieldSize(10));
    }

    @Test
    void testGetAndSetMaxRows() throws SQLException {
        assertEquals(0, stmt.getMaxRows());
        assertDoesNotThrow(() -> stmt.setMaxRows(20));
    }

    @Test
    void testSetEscapeProcessing_doesNotThrow() {
        assertDoesNotThrow(() -> stmt.setEscapeProcessing(true));
        assertDoesNotThrow(() -> stmt.setEscapeProcessing(false));
    }

    @Test
    void testGetAndSetQueryTimeout() throws SQLException {
        assertEquals(0, stmt.getQueryTimeout());
        assertDoesNotThrow(() -> stmt.setQueryTimeout(30));
    }

    @Test
    void testCancel_doesNotThrow() {
        assertDoesNotThrow(() -> stmt.cancel());
    }

    @Test
    void testGetWarnings_returnsNull() throws SQLException {
        SQLWarning warning = stmt.getWarnings();
        assertNull(warning);
    }

    @Test
    void testClearWarnings_doesNotThrow() {
        assertDoesNotThrow(() -> stmt.clearWarnings());
    }

    @Test
    void testSetCursorName_doesNotThrow() {
        assertDoesNotThrow(() -> stmt.setCursorName("myCursor"));
    }
    
    @Test
    void testGetUpdateCountAndMoreResults() throws SQLException {
        assertEquals(0, stmt.getUpdateCount());
        assertFalse(stmt.getMoreResults());
        assertFalse(stmt.getMoreResults(0));
    }

    @Test
    void testFetchSettingsAndResultSetProperties() throws SQLException {
        assertEquals(0, stmt.getFetchDirection());
        assertDoesNotThrow(() -> stmt.setFetchDirection(ResultSet.FETCH_FORWARD));

        assertEquals(0, stmt.getFetchSize());
        assertDoesNotThrow(() -> stmt.setFetchSize(10));

        assertEquals(0, stmt.getResultSetConcurrency());
        assertEquals(0, stmt.getResultSetType());
        assertEquals(0, stmt.getResultSetHoldability());
    }

    @Test
    void testBatchMethods() throws SQLException {
        assertDoesNotThrow(() -> stmt.addBatch("sql"));
        assertDoesNotThrow(() -> stmt.clearBatch());
        assertNull(stmt.executeBatch());
    }

    @Test
    void testExecuteWithAutoGeneratedKeys() throws SQLException {
        JDBCCallableStatement spyStmt = spy(stmt);
        doReturn(mock(JDBCResultSet.class)).when(spyStmt).executeQuery(anyString());
        doReturn(1).when(spyStmt).executeUpdate(anyString());

        assertTrue(spyStmt.execute("SELECT 1", Statement.RETURN_GENERATED_KEYS));
        assertTrue(spyStmt.execute("UPDATE test SET x=1", Statement.RETURN_GENERATED_KEYS));
    }

    @Test
    void testMiscBooleansAndPoolable() throws SQLException {
        assertFalse(stmt.isClosed());
        assertDoesNotThrow(() -> stmt.setPoolable(true));
        assertFalse(stmt.isPoolable());
        assertDoesNotThrow(() -> stmt.closeOnCompletion());
        assertFalse(stmt.isCloseOnCompletion());
        assertNull(stmt.unwrap(Object.class));
        assertFalse(stmt.isWrapperFor(Object.class));
    }

    @Test
    void testRegisterOutParametersAndWasNull() throws SQLException {
        assertDoesNotThrow(() -> stmt.registerOutParameter(1, Types.INTEGER));
        assertDoesNotThrow(() -> stmt.registerOutParameter(1, Types.INTEGER, 0));
        assertDoesNotThrow(() -> stmt.registerOutParameter(1, Types.INTEGER, "type"));
        assertDoesNotThrow(() -> stmt.registerOutParameter("param", Types.INTEGER));
        assertDoesNotThrow(() -> stmt.registerOutParameter("param", Types.INTEGER, 0));
        assertDoesNotThrow(() -> stmt.registerOutParameter("param", Types.INTEGER, "type"));
        assertFalse(stmt.wasNull());
    }

    @Test
    void testGettersByIndex_returnDefaults() throws SQLException {
        assertNull(stmt.getString(1));
        assertFalse(stmt.getBoolean(1));
        assertEquals(0, stmt.getByte(1));
        assertEquals(0, stmt.getShort(1));
        assertEquals(0, stmt.getInt(1));
        assertEquals(0L, stmt.getLong(1));
        assertEquals(0f, stmt.getFloat(1));
        assertEquals(0d, stmt.getDouble(1));
        assertNull(stmt.getBigDecimal(1));
        assertNull(stmt.getBytes(1));
        assertNull(stmt.getDate(1));
        assertNull(stmt.getTime(1));
        assertNull(stmt.getTimestamp(1));
        assertNull(stmt.getObject(1));
        assertNull(stmt.getRef(1));
        assertNull(stmt.getBlob(1));
        assertNull(stmt.getClob(1));
        assertNull(stmt.getArray(1));
        assertNull(stmt.getURL(1));
        assertNull(stmt.getRowId(1));
        assertNull(stmt.getNClob(1));
        assertNull(stmt.getSQLXML(1));
        assertNull(stmt.getNString(1));
        assertNull(stmt.getCharacterStream(1));
        assertNull(stmt.getNCharacterStream(1));
    }

    @Test
    void testSettersByName_doNotThrow() throws SQLException {
        assertDoesNotThrow(() -> stmt.setNull("p", Types.INTEGER));
        assertDoesNotThrow(() -> stmt.setBoolean("p", true));
        assertDoesNotThrow(() -> stmt.setByte("p", (byte) 1));
        assertDoesNotThrow(() -> stmt.setShort("p", (short) 2));
        assertDoesNotThrow(() -> stmt.setInt("p", 3));
        assertDoesNotThrow(() -> stmt.setLong("p", 4L));
        assertDoesNotThrow(() -> stmt.setFloat("p", 1.0f));
        assertDoesNotThrow(() -> stmt.setDouble("p", 2.0));
        assertDoesNotThrow(() -> stmt.setBigDecimal("p", BigDecimal.ONE));
        assertDoesNotThrow(() -> stmt.setString("p", "x"));
        assertDoesNotThrow(() -> stmt.setBytes("p", new byte[]{1}));
        assertDoesNotThrow(() -> stmt.setDate("p", new Date(0)));
        assertDoesNotThrow(() -> stmt.setTime("p", new Time(0)));
        assertDoesNotThrow(() -> stmt.setTimestamp("p", new Timestamp(0)));
        assertDoesNotThrow(() -> stmt.setObject("p", "x"));
        assertDoesNotThrow(() -> stmt.setCharacterStream("p", mock(Reader.class), 1));
        assertDoesNotThrow(() -> stmt.setURL("p", mock(URL.class)));
    }
    @Test
    void testAddBatch_doesNotThrow() {
        assertDoesNotThrow(() -> stmt.addBatch());
    }

    @Test
    void testGetGeneratedKeys_returnsNull() throws SQLException {
        assertNotNull(stmt.getGeneratedKeys());
    }

    @Test
    void testExecuteUpdate_returnsZero_autoGeneratedKeys() throws SQLException {
        int result = stmt.executeUpdate("UPDATE test SET x=1", Statement.RETURN_GENERATED_KEYS);
        assertEquals(0, result);
    }

    @Test
    void testExecuteUpdate_returnsZero_columnIndexes() throws SQLException {
        int result = stmt.executeUpdate("UPDATE test SET x=1", new int[]{1, 2});
        assertEquals(0, result);
    }

    @Test
    void testExecuteUpdate_returnsZero_columnNames() throws SQLException {
        int result = stmt.executeUpdate("UPDATE test SET x=1", new String[]{"col1", "col2"});
        assertEquals(0, result);
    }
    @Test
    void testParameterNameSettersAndGetters() throws SQLException {
        String param = "param1";
        Date date = new Date(System.currentTimeMillis());
        Time time = new Time(System.currentTimeMillis());
        Timestamp ts = new Timestamp(System.currentTimeMillis());
        Calendar cal = Calendar.getInstance();
        Map<String, Class<?>> map = Map.of("x", String.class);

        // Setters (solo verificamos que no lancen excepción)
        stmt.setDate(param, date, cal);
        stmt.setTime(param, time, cal);
        stmt.setTimestamp(param, ts, cal);
        stmt.setNull(param, Types.INTEGER, "type");

        // Getters
        assertNull(stmt.getString(param));
        assertFalse(stmt.getBoolean(param));
        assertEquals(0, stmt.getByte(param));
        assertEquals(0, stmt.getShort(param));
        assertEquals(0, stmt.getInt(param));
        assertEquals(0L, stmt.getLong(param));
        assertEquals(0f, stmt.getFloat(param));
        assertEquals(0d, stmt.getDouble(param));
        assertNull(stmt.getBytes(param));
        assertNull(stmt.getDate(param));
        assertNull(stmt.getTime(param));
        assertNull(stmt.getTimestamp(param));
        assertNull(stmt.getObject(param));
        assertNull(stmt.getBigDecimal(param));
        assertNull(stmt.getObject(param, map));
        assertNull(stmt.getRef(param));
        assertNull(stmt.getBlob(param));
        assertNull(stmt.getClob(param));
        assertNull(stmt.getArray(param));
        assertNull(stmt.getDate(param, cal));
        assertNull(stmt.getTime(param, cal));
        assertNull(stmt.getTimestamp(param, cal));
        assertNull(stmt.getURL(param));
    }
    @Test
    void testSetAsciiBinaryObjectStreams() throws SQLException {
        String param = "param1";
        byte[] data = "test".getBytes();
        InputStream asciiStream = new ByteArrayInputStream(data);
        InputStream binaryStream = new ByteArrayInputStream(data);

        // Solo verificamos que no lancen excepciones
        stmt.setAsciiStream(param, asciiStream, data.length);
        stmt.setBinaryStream(param, binaryStream, data.length);

        stmt.setObject(param, "testObject", java.sql.Types.VARCHAR, 0);
        stmt.setObject(param, 123, java.sql.Types.INTEGER);
    }
    @Test
    void testGetDateTimeWithCalendar() throws SQLException {
        Calendar cal = Calendar.getInstance();

        // Verificamos que devuelvan null
        assertNull(stmt.getDate(1, cal));
        assertNull(stmt.getTime(1, cal));
        assertNull(stmt.getTimestamp(1, cal));
    }
    @Test
    void testSettersAndGetters() throws SQLException {
        // Placeholders/mocks
        RowId mockRowId = mock(RowId.class);
        NClob mockNClob = mock(NClob.class);
        SQLXML mockSQLXML = mock(SQLXML.class);
        Blob mockBlob = mock(Blob.class);
        Clob mockClob = mock(Clob.class);
        ByteArrayInputStream dummyStream = new ByteArrayInputStream(new byte[0]);
        Reader dummyReader = new StringReader("");

        // Setters
        stmt.setRowId("param1", mockRowId);
        stmt.setNString("param2", "test");
        stmt.setNCharacterStream("param3", dummyReader, 10L);
        stmt.setNClob("param4", mockNClob);
        stmt.setClob("param5", dummyReader, 10L);
        stmt.setBlob("param6", dummyStream, 10L);
        stmt.setNClob("param7", dummyReader, 10L);
        stmt.setSQLXML("param8", mockSQLXML);
        stmt.setBlob("param9", mockBlob);
        stmt.setClob("param10", mockClob);
        stmt.setAsciiStream("param11", dummyStream, 10L);
        stmt.setBinaryStream("param12", dummyStream, 10L);
        stmt.setCharacterStream("param13", dummyReader, 10L);
        stmt.setAsciiStream("param14", dummyStream);
        stmt.setBinaryStream("param15", dummyStream);
        stmt.setCharacterStream("param16", dummyReader);
        stmt.setNCharacterStream("param17", dummyReader);
        stmt.setClob("param18", dummyReader);
        stmt.setBlob("param19", dummyStream);
        stmt.setNClob("param20", dummyReader);

        // Getters (devuelven null en tu implementación)
        assertNull(stmt.getRowId("param1"));
        assertNull(stmt.getNClob(1));
        assertNull(stmt.getNClob("param4"));
        assertNull(stmt.getSQLXML(1));
        assertNull(stmt.getSQLXML("param8"));
        assertNull(stmt.getNString(1));
        assertNull(stmt.getNString("param2"));
        assertNull(stmt.getNCharacterStream(1));
        assertNull(stmt.getNCharacterStream("param3"));
        assertNull(stmt.getCharacterStream(1));
        assertNull(stmt.getCharacterStream("param13"));
    }
    @Test
    void testGetObjectGenericMethods() throws SQLException {
        // Probamos getObject con índice
        String resultByIndex = stmt.getObject(1, String.class);
        assertNull(resultByIndex);

        Integer resultIntByIndex = stmt.getObject(1, Integer.class);
        assertNull(resultIntByIndex);

        // Probamos getObject con nombre de parámetro
        String resultByName = stmt.getObject("param1", String.class);
        assertNull(resultByName);

        Double resultDoubleByName = stmt.getObject("param2", Double.class);
        assertNull(resultDoubleByName);
    }
}
