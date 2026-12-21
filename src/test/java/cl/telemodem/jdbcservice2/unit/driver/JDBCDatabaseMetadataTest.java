package cl.telemodem.jdbcservice2.unit.driver;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.sql.SQLException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCAuth;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCConnection;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCDatabaseMetadata;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCResultSet;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCStatement;

class JDBCDatabaseMetadataTest {

    private JDBCConnection connection;
    private JDBCAuth auth;
    private JDBCDatabaseMetadata metadata;

    @BeforeEach
    void setUp() {
        auth = mock(JDBCAuth.class);
        when(auth.getUsername()).thenReturn("user");
        when(auth.getNurl()).thenReturn("jdbc:test://localhost");
        connection = mock(JDBCConnection.class);
        when(connection.getHandler()).thenReturn(auth);

        metadata = new JDBCDatabaseMetadata(connection);
    }

    @Test
    void testGetUserNameAndURL() throws SQLException {
        assertEquals("user", metadata.getUserName());
        assertEquals("jdbc:test://localhost", metadata.getURL());
    }

    @Test
    void testWrapperMethods() throws SQLException {
        assertThrows(java.sql.SQLFeatureNotSupportedException.class, () -> metadata.unwrap(JDBCDatabaseMetadata.class));
        assertTrue(metadata.isWrapperFor(JDBCDatabaseMetadata.class));
        assertFalse(metadata.isWrapperFor(String.class));
    }

    @Test
    void testBooleanProperties() throws SQLException {
        assertTrue(metadata.allProceduresAreCallable());
        assertTrue(metadata.allTablesAreSelectable());
        assertFalse(metadata.isReadOnly());
        assertFalse(metadata.nullsAreSortedHigh());
        assertFalse(metadata.nullsAreSortedLow());
        assertFalse(metadata.nullsAreSortedAtStart());
        assertFalse(metadata.nullsAreSortedAtEnd());
        assertTrue(metadata.supportsSchemasInDataManipulation());
    }

    @Test
    void testDatabaseInfo() throws SQLException {
        assertEquals("jdbcservice2", metadata.getDatabaseProductName());
        assertEquals("1.0", metadata.getDatabaseProductVersion());
        assertEquals("jdbcservice2-driver", metadata.getDriverName());
        assertEquals("1.0", metadata.getDriverVersion());
        assertEquals(1, metadata.getDriverMajorVersion());
        assertEquals(0, metadata.getDriverMinorVersion());
    }

    @Test
    void testSQLFunctions() throws SQLException {
        assertNotNull(metadata.getNumericFunctions());
        assertNotNull(metadata.getStringFunctions());
        assertNotNull(metadata.getSystemFunctions());
        assertNotNull(metadata.getTimeDateFunctions());
    }

    @Test
    void testGetConnection() throws SQLException {
        assertSame(connection, metadata.getConnection());
    }

    @Test
    void testResultSetsAreReturned() throws SQLException {
        // ResultSet returning methods
        assertNotNull(metadata.getColumnPrivileges(null, null, null, null));
        assertNotNull(metadata.getTablePrivileges(null, null, null));
        assertNotNull(metadata.getBestRowIdentifier(null, null, null, 0, true));
        assertNotNull(metadata.getVersionColumns(null, null, null));
        assertNotNull(metadata.getPrimaryKeys(null, null, null));
        assertNotNull(metadata.getImportedKeys(null, null, null));
        assertNotNull(metadata.getExportedKeys(null, null, null));
        assertNotNull(metadata.getCrossReference(null, null, null, null, null, null));
        assertNotNull(metadata.getUDTs(null, null, null, null));
        assertNotNull(metadata.getSuperTypes(null, null, null));
        assertNotNull(metadata.getSuperTables(null, null, null));
        assertNotNull(metadata.getAttributes(null, null, null, null));
        assertNotNull(metadata.getClientInfoProperties());
        assertNotNull(metadata.getFunctions(null, null, null));
        assertNotNull(metadata.getFunctionColumns(null, null, null, null));
        assertNotNull(metadata.getPseudoColumns(null, null, null, null));

        // Boolean methods
        assertFalse(metadata.usesLocalFiles());
        assertFalse(metadata.usesLocalFilePerTable());
        assertFalse(metadata.supportsMixedCaseIdentifiers());
        assertFalse(metadata.storesUpperCaseIdentifiers());
        assertFalse(metadata.storesLowerCaseIdentifiers());
        assertFalse(metadata.storesMixedCaseIdentifiers());
        assertFalse(metadata.supportsMixedCaseQuotedIdentifiers());
        assertFalse(metadata.storesUpperCaseQuotedIdentifiers());
        assertFalse(metadata.storesLowerCaseQuotedIdentifiers());
        assertFalse(metadata.storesMixedCaseQuotedIdentifiers());
        assertFalse(metadata.supportsAlterTableWithAddColumn());
        assertFalse(metadata.supportsAlterTableWithDropColumn());
        assertFalse(metadata.supportsColumnAliasing());
        assertFalse(metadata.nullPlusNonNullIsNull());
        assertFalse(metadata.supportsConvert());
        assertFalse(metadata.supportsConvert(0, 0));
        assertFalse(metadata.supportsTableCorrelationNames());
        assertFalse(metadata.supportsDifferentTableCorrelationNames());
        assertFalse(metadata.supportsExpressionsInOrderBy());
        assertFalse(metadata.supportsOrderByUnrelated());
        assertFalse(metadata.supportsGroupBy());
        assertFalse(metadata.supportsGroupByUnrelated());
        assertFalse(metadata.supportsGroupByBeyondSelect());
        assertFalse(metadata.supportsLikeEscapeClause());
        assertFalse(metadata.supportsMultipleResultSets());
        assertFalse(metadata.supportsMultipleTransactions());
        assertFalse(metadata.supportsNonNullableColumns());
        assertFalse(metadata.supportsMinimumSQLGrammar());
        assertFalse(metadata.supportsCoreSQLGrammar());
        assertFalse(metadata.supportsExtendedSQLGrammar());
        assertFalse(metadata.supportsANSI92EntryLevelSQL());
        assertFalse(metadata.supportsANSI92IntermediateSQL());
        assertFalse(metadata.supportsANSI92FullSQL());
        assertFalse(metadata.supportsIntegrityEnhancementFacility());
        assertFalse(metadata.supportsOuterJoins());
        assertFalse(metadata.supportsFullOuterJoins());
        assertFalse(metadata.supportsLimitedOuterJoins());
        assertFalse(metadata.isCatalogAtStart());
        assertFalse(metadata.supportsSchemasInIndexDefinitions());
        assertFalse(metadata.supportsSchemasInPrivilegeDefinitions());
        assertFalse(metadata.supportsCatalogsInDataManipulation());
        assertFalse(metadata.supportsCatalogsInProcedureCalls());
        assertFalse(metadata.supportsCatalogsInTableDefinitions());
        assertFalse(metadata.supportsCatalogsInIndexDefinitions());
        assertFalse(metadata.supportsCatalogsInPrivilegeDefinitions());
        assertFalse(metadata.supportsPositionedDelete());
        assertFalse(metadata.supportsPositionedUpdate());
        assertFalse(metadata.supportsSelectForUpdate());
        assertFalse(metadata.supportsStoredProcedures());
        assertFalse(metadata.supportsSubqueriesInComparisons());
        assertFalse(metadata.supportsSubqueriesInExists());
        assertFalse(metadata.supportsSubqueriesInIns());
        assertFalse(metadata.supportsSubqueriesInQuantifieds());
        assertFalse(metadata.supportsCorrelatedSubqueries());
        assertFalse(metadata.supportsUnion());
        assertFalse(metadata.supportsUnionAll());
        assertFalse(metadata.supportsOpenCursorsAcrossCommit());
        assertFalse(metadata.supportsOpenCursorsAcrossRollback());
        assertFalse(metadata.supportsOpenStatementsAcrossCommit());
        assertFalse(metadata.supportsOpenStatementsAcrossRollback());
        assertFalse(metadata.supportsTransactions());
        assertFalse(metadata.supportsTransactionIsolationLevel(0));
        assertFalse(metadata.supportsDataDefinitionAndDataManipulationTransactions());
        assertFalse(metadata.supportsDataManipulationTransactionsOnly());
        assertFalse(metadata.dataDefinitionCausesTransactionCommit());
        assertFalse(metadata.dataDefinitionIgnoredInTransactions());
        assertFalse(metadata.doesMaxRowSizeIncludeBlobs());
        assertFalse(metadata.supportsResultSetType(0));
        assertFalse(metadata.supportsResultSetConcurrency(0, 0));
        assertFalse(metadata.ownUpdatesAreVisible(0));
        assertFalse(metadata.ownDeletesAreVisible(0));
        assertFalse(metadata.ownInsertsAreVisible(0));
        assertFalse(metadata.othersUpdatesAreVisible(0));
        assertFalse(metadata.othersDeletesAreVisible(0));
        assertFalse(metadata.othersInsertsAreVisible(0));
        assertFalse(metadata.updatesAreDetected(0));
        assertFalse(metadata.deletesAreDetected(0));
        assertFalse(metadata.insertsAreDetected(0));
        assertFalse(metadata.supportsBatchUpdates());
        assertFalse(metadata.supportsSavepoints());
        assertFalse(metadata.supportsNamedParameters());
        assertFalse(metadata.supportsMultipleOpenResults());
        assertFalse(metadata.supportsGetGeneratedKeys());
        assertFalse(metadata.supportsResultSetHoldability(0));
        assertFalse(metadata.locatorsUpdateCopy());
        assertFalse(metadata.supportsStatementPooling());
        assertFalse(metadata.supportsStoredFunctionsUsingCallSyntax());
        assertFalse(metadata.autoCommitFailureClosesAllResultSets());
        assertFalse(metadata.generatedKeyAlwaysReturned());

        // True methods
        assertTrue(metadata.supportsSchemasInDataManipulation());
        assertTrue(metadata.supportsSchemasInProcedureCalls());
        assertTrue(metadata.supportsSchemasInTableDefinitions());

        // Null methods
        assertEquals("\"", metadata.getIdentifierQuoteString());
        assertEquals("\\", metadata.getSearchStringEscape());
        assertEquals("", metadata.getExtraNameCharacters());
        assertNull(metadata.getSchemaTerm());
        assertNull(metadata.getProcedureTerm());
        assertNull(metadata.getCatalogTerm());
        assertNull(metadata.getCatalogSeparator());
        assertEquals(java.sql.RowIdLifetime.ROWID_UNSUPPORTED, metadata.getRowIdLifetime());

        // String methods
        assertEquals("", metadata.getSQLKeywords());

        // Integer methods
        assertEquals(0, metadata.getMaxBinaryLiteralLength());
        assertEquals(0, metadata.getMaxCharLiteralLength());
        assertEquals(0, metadata.getMaxColumnNameLength());
        assertEquals(0, metadata.getMaxColumnsInGroupBy());
        assertEquals(0, metadata.getMaxColumnsInIndex());
        assertEquals(0, metadata.getMaxColumnsInOrderBy());
        assertEquals(0, metadata.getMaxColumnsInSelect());
        assertEquals(0, metadata.getMaxColumnsInTable());
        assertEquals(0, metadata.getMaxConnections());
        assertEquals(0, metadata.getMaxCursorNameLength());
        assertEquals(0, metadata.getMaxIndexLength());
        assertEquals(0, metadata.getMaxSchemaNameLength());
        assertEquals(0, metadata.getMaxProcedureNameLength());
        assertEquals(0, metadata.getMaxCatalogNameLength());
        assertEquals(0, metadata.getMaxRowSize());
        assertEquals(0, metadata.getMaxStatementLength());
        assertEquals(0, metadata.getMaxStatements());
        assertEquals(0, metadata.getMaxTableNameLength());
        assertEquals(0, metadata.getMaxTablesInSelect());
        assertEquals(0, metadata.getMaxUserNameLength());
        assertEquals(0, metadata.getDefaultTransactionIsolation());
        assertEquals(0, metadata.getResultSetHoldability());
        assertEquals(1, metadata.getDatabaseMajorVersion());
        assertEquals(0, metadata.getDatabaseMinorVersion());
        assertEquals(4, metadata.getJDBCMajorVersion());
        assertEquals(2, metadata.getJDBCMinorVersion());
        assertEquals(java.sql.DatabaseMetaData.sqlStateSQL, metadata.getSQLStateType());
    }
    @Test
    void testGetSchemasWithCatalog() throws Exception {
        JDBCConnection mockConnection = mock(JDBCConnection.class);
        JDBCAuth mockHandler = mock(JDBCAuth.class);
        when(mockConnection.getHandler()).thenReturn(mockHandler);
        when(mockHandler.getUsername()).thenReturn("user");
        JDBCResultSet mockResultSet = mock(JDBCResultSet.class);
        try (MockedConstruction<JDBCStatement> mockedStmt = mockConstruction(JDBCStatement.class,
                (mockStmt, context) -> {
                    when(mockStmt.executeQuery(anyString())).thenReturn(mockResultSet);
                })) {
            JDBCDatabaseMetadata metadata = new JDBCDatabaseMetadata(mockConnection);
            JDBCResultSet rs = metadata.getSchemas("MYCATALOG", null);
            assertNotNull(rs);
            JDBCStatement constructedStmt = mockedStmt.constructed().get(0);
            verify(constructedStmt).executeQuery(
                    "SELECT * FROM BASE.SCHEMAS WHERE TABLE_CAT = 'MYCATALOG'");
            verify(constructedStmt).close();
        }
    }
    @Test
    void testGetTypeInfo() throws Exception {
        JDBCConnection mockConnection = mock(JDBCConnection.class);
        JDBCAuth mockHandler = mock(JDBCAuth.class);
        when(mockConnection.getHandler()).thenReturn(mockHandler);
        when(mockHandler.getUsername()).thenReturn("user");
        JDBCResultSet mockResultSet = mock(JDBCResultSet.class);
        try (MockedConstruction<JDBCStatement> mockedStmt = mockConstruction(JDBCStatement.class,
                (mockStmt, context) -> {
                    when(mockStmt.executeQuery(anyString())).thenReturn(mockResultSet);
                })) {
            JDBCDatabaseMetadata metadata = new JDBCDatabaseMetadata(mockConnection);
            JDBCResultSet rs = metadata.getTypeInfo();
            assertNotNull(rs);
            JDBCStatement constructedStmt = mockedStmt.constructed().get(0);
            verify(constructedStmt).executeQuery("SELECT * FROM BASE.DATATYPES");
            verify(constructedStmt).close();
        }
    }
    
    @Test
    void testGetTableTypes() throws SQLException {
        JDBCConnection mockConnection = mock(JDBCConnection.class);
        JDBCAuth mockHandler = mock(JDBCAuth.class);
        when(mockConnection.getHandler()).thenReturn(mockHandler);
        when(mockHandler.getUsername()).thenReturn("user");

        JDBCResultSet mockResultSet = mock(JDBCResultSet.class);

        try (MockedConstruction<JDBCStatement> mockedStmt = mockConstruction(JDBCStatement.class,
                (mockStmt, context) -> {
                    when(mockStmt.executeQuery(anyString())).thenReturn(mockResultSet);
                })) {

            JDBCDatabaseMetadata metadata = new JDBCDatabaseMetadata(mockConnection);

            JDBCResultSet rs = metadata.getTableTypes();

            assertNotNull(rs);

            JDBCStatement constructedStmt = mockedStmt.constructed().get(0);
            verify(constructedStmt).executeQuery("SELECT DISTINCT TABLE_TYPE FROM BASE.TABLES");
            verify(constructedStmt).close();
        }
    }

    @Test
    void testGetColumns() throws SQLException {
        JDBCConnection mockConnection = mock(JDBCConnection.class);
        JDBCAuth mockHandler = mock(JDBCAuth.class);
        when(mockConnection.getHandler()).thenReturn(mockHandler);
        when(mockHandler.getUsername()).thenReturn("user");

        JDBCResultSet mockResultSet = mock(JDBCResultSet.class);

        try (MockedConstruction<JDBCStatement> mockedStmt = mockConstruction(JDBCStatement.class,
                (mockStmt, context) -> {
                    when(mockStmt.executeQuery(anyString())).thenReturn(mockResultSet);
                })) {

            JDBCDatabaseMetadata metadata = new JDBCDatabaseMetadata(mockConnection);

            String tableName = "MY_TABLE";
            JDBCResultSet rs = metadata.getColumns(null, null, tableName, null);

            assertNotNull(rs);

            JDBCStatement constructedStmt = mockedStmt.constructed().get(0);
            verify(constructedStmt).executeQuery("SELECT * FROM BASE.COLUMNS WHERE TABLE_NAME = '"+tableName+"'");
            verify(constructedStmt).close();
        }
    }

    @Test
    void testGetProcedures() throws SQLException {
        JDBCConnection mockConnection = mock(JDBCConnection.class);
        JDBCAuth mockHandler = mock(JDBCAuth.class);
        when(mockConnection.getHandler()).thenReturn(mockHandler);
        when(mockHandler.getUsername()).thenReturn("user");

        JDBCResultSet mockResultSet = mock(JDBCResultSet.class);

        try (MockedConstruction<JDBCStatement> mockedStmt = mockConstruction(JDBCStatement.class,
                (mockStmt, context) -> when(mockStmt.executeQuery(anyString())).thenReturn(mockResultSet))) {

            JDBCDatabaseMetadata metadata = new JDBCDatabaseMetadata(mockConnection);

            String catalog = "CAT";
            String schema = "SCHEMA";

            JDBCResultSet rs = metadata.getProcedures(catalog, schema, null);
            assertNotNull(rs);

            JDBCStatement stmt = mockedStmt.constructed().get(0);
            verify(stmt).executeQuery("SELECT * FROM BASE.PROCEDURES WHERE TABLE_CAT = '"+catalog+"' AND TABLE_SCHEM = '"+schema+"'");
            verify(stmt).close();
        }
    }
    @Test
    void testGetProcedureColumns() throws SQLException {
        JDBCConnection mockConnection = mock(JDBCConnection.class);
        JDBCAuth mockHandler = mock(JDBCAuth.class);
        when(mockConnection.getHandler()).thenReturn(mockHandler);
        when(mockHandler.getUsername()).thenReturn("user");

        JDBCResultSet mockResultSet = mock(JDBCResultSet.class);

        try (MockedConstruction<JDBCStatement> mockedStmt = mockConstruction(JDBCStatement.class,
                (mockStmt, context) -> when(mockStmt.executeQuery(anyString())).thenReturn(mockResultSet))) {

            JDBCDatabaseMetadata metadata = new JDBCDatabaseMetadata(mockConnection);

            String procedureName = "PROC";

            JDBCResultSet rs = metadata.getProcedureColumns(null, null, procedureName, null);
            assertNotNull(rs);

            JDBCStatement stmt = mockedStmt.constructed().get(0);
            verify(stmt).executeQuery("SELECT * FROM BASE.COLUMNS WHERE TABLE_NAME = '"+procedureName+"'");
            verify(stmt).close();
        }
    }

    @Test
    void testGetTables() throws SQLException {
        JDBCConnection mockConnection = mock(JDBCConnection.class);
        JDBCAuth mockHandler = mock(JDBCAuth.class);
        when(mockConnection.getHandler()).thenReturn(mockHandler);
        when(mockHandler.getUsername()).thenReturn("user");

        JDBCResultSet mockResultSet = mock(JDBCResultSet.class);

        try (MockedConstruction<JDBCStatement> mockedStmt = mockConstruction(JDBCStatement.class,
                (mockStmt, context) -> when(mockStmt.executeQuery(anyString())).thenReturn(mockResultSet))) {

            JDBCDatabaseMetadata metadata = new JDBCDatabaseMetadata(mockConnection);

            String schema = "SCHEMA";
            String[] types = new String[] {"TABLE", "VIEW"};

            JDBCResultSet rs = metadata.getTables(null, schema, null, types);
            assertNotNull(rs);

            String expectedQuery = "SELECT * FROM BASE.TABLES WHERE TABLE_SCHEM = '"+schema+"' AND TABLE_TYPE IN ('TABLE', 'VIEW')";

            JDBCStatement stmt = mockedStmt.constructed().get(0);
            verify(stmt).executeQuery(expectedQuery);
            verify(stmt).close();
        }
    }

    @Test
    void testGetSchemas() throws SQLException {
        JDBCConnection mockConnection = mock(JDBCConnection.class);
        JDBCAuth mockHandler = mock(JDBCAuth.class);
        when(mockConnection.getHandler()).thenReturn(mockHandler);
        when(mockHandler.getUsername()).thenReturn("user");

        JDBCResultSet mockResultSet = mock(JDBCResultSet.class);

        try (MockedConstruction<JDBCStatement> mockedStmt = mockConstruction(JDBCStatement.class,
                (mockStmt, context) -> when(mockStmt.executeQuery(anyString())).thenReturn(mockResultSet))) {

            JDBCDatabaseMetadata metadata = new JDBCDatabaseMetadata(mockConnection);

            JDBCResultSet rs = metadata.getSchemas();
            assertNotNull(rs);

            JDBCStatement stmt = mockedStmt.constructed().get(0);
            verify(stmt).executeQuery("SELECT * FROM BASE.SCHEMAS");
            verify(stmt).close();
        }
    }

    @Test
    void testGetCatalogs() throws SQLException {
        JDBCConnection mockConnection = mock(JDBCConnection.class);
        JDBCAuth mockHandler = mock(JDBCAuth.class);
        when(mockConnection.getHandler()).thenReturn(mockHandler);
        when(mockHandler.getUsername()).thenReturn("user");

        JDBCResultSet mockResultSet = mock(JDBCResultSet.class);

        try (MockedConstruction<JDBCStatement> mockedStmt = mockConstruction(JDBCStatement.class,
                (mockStmt, context) -> when(mockStmt.executeQuery(anyString())).thenReturn(mockResultSet))) {

            JDBCDatabaseMetadata metadata = new JDBCDatabaseMetadata(mockConnection);

            JDBCResultSet rs = metadata.getCatalogs();
            assertNotNull(rs);

            JDBCStatement stmt = mockedStmt.constructed().get(0);
            verify(stmt).executeQuery("SELECT * FROM BASE.CATALOG");
            verify(stmt).close();
        }
    }

    @Test
    void testGetTablesWithNullsAndWildcards() throws SQLException {
        JDBCConnection mockConnection = mock(JDBCConnection.class);
        JDBCAuth mockHandler = mock(JDBCAuth.class);
        when(mockConnection.getHandler()).thenReturn(mockHandler);
        when(mockHandler.getUsername()).thenReturn("user");
        JDBCResultSet mockResultSet = mock(JDBCResultSet.class);

        try (MockedConstruction<JDBCStatement> mockedStmt = mockConstruction(JDBCStatement.class,
                (mockStmt, context) -> when(mockStmt.executeQuery(anyString())).thenReturn(mockResultSet))) {

            JDBCDatabaseMetadata md = new JDBCDatabaseMetadata(mockConnection);
            assertNotNull(md.getTables(null, null, null, null));
            assertNotNull(md.getTables(null, "%", "%", null));
            assertNotNull(md.getTables(null, "ADM%", "O'Reilly%", new String[] { "TABLE" }));

            verify(mockedStmt.constructed().get(0)).executeQuery("SELECT * FROM BASE.TABLES");
            verify(mockedStmt.constructed().get(1)).executeQuery("SELECT * FROM BASE.TABLES");
            verify(mockedStmt.constructed().get(2)).executeQuery(
                    "SELECT * FROM BASE.TABLES WHERE TABLE_SCHEM LIKE 'ADM%' AND TABLE_NAME LIKE 'O''Reilly%' AND TABLE_TYPE IN ('TABLE')");
        }
    }

    @Test
    void testGetColumnsWithNullsAndWildcards() throws SQLException {
        JDBCConnection mockConnection = mock(JDBCConnection.class);
        JDBCAuth mockHandler = mock(JDBCAuth.class);
        when(mockConnection.getHandler()).thenReturn(mockHandler);
        when(mockHandler.getUsername()).thenReturn("user");
        JDBCResultSet mockResultSet = mock(JDBCResultSet.class);

        try (MockedConstruction<JDBCStatement> mockedStmt = mockConstruction(JDBCStatement.class,
                (mockStmt, context) -> when(mockStmt.executeQuery(anyString())).thenReturn(mockResultSet))) {

            JDBCDatabaseMetadata md = new JDBCDatabaseMetadata(mockConnection);
            assertNotNull(md.getColumns(null, null, null, null));
            assertNotNull(md.getColumns(null, null, "USR%", "ID%"));

            verify(mockedStmt.constructed().get(0)).executeQuery("SELECT * FROM BASE.COLUMNS");
            verify(mockedStmt.constructed().get(1)).executeQuery(
                    "SELECT * FROM BASE.COLUMNS WHERE TABLE_NAME LIKE 'USR%' AND COLUMN_NAME LIKE 'ID%'");
        }
    }

    @Test
    void testMetadataClosesStatementOnException() throws SQLException {
        JDBCConnection mockConnection = mock(JDBCConnection.class);
        JDBCAuth mockHandler = mock(JDBCAuth.class);
        when(mockConnection.getHandler()).thenReturn(mockHandler);
        when(mockHandler.getUsername()).thenReturn("user");

        try (MockedConstruction<JDBCStatement> mockedStmt = mockConstruction(JDBCStatement.class,
                (mockStmt, context) -> when(mockStmt.executeQuery(anyString())).thenThrow(new SQLException("boom")))) {

            JDBCDatabaseMetadata md = new JDBCDatabaseMetadata(mockConnection);
            assertThrows(SQLException.class, () -> md.getTables(null, null, null, null));
            verify(mockedStmt.constructed().get(0)).close();
        }
    }

 }
