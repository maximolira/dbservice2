package cl.telemodem.jdbcservice2.unit.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import org.apache.calcite.sql.type.SqlTypeName;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.ApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;

import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.services.ExternalService;
import cl.telemodem.jdbcservice2.domain.types.ExternalView;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;

class ExternalServiceTypeMappingTest {

    private ExternalService externalService;
    private EngineService engineService;

    @BeforeEach
    void setUp() {
        externalService = new ExternalService();
        engineService = mock(EngineService.class);
        when(engineService.supportedDataTypes()).thenReturn(List.of(
                Map.of("name", "VARCHAR"),
                Map.of("name", "INTEGER"),
                Map.of("name", "DECIMAL"),
                Map.of("name", "BOOLEAN"),
                Map.of("name", "DATE"),
                Map.of("name", "TIMESTAMP")
        ));
        when(engineService.getClusterID()).thenReturn("node-1");
        ReflectionTestUtils.setField(externalService, "engine", engineService);
    }

    @AfterEach
    void tearDown() {
        new ApplicationContextUtils().setApplicationContext(null);
    }

    @Test
    void mapsOracleNumberVariantsTransparentlyByPrecisionAndScale() {
        // NUMBER(5) -> INTEGER
        assertEquals(SqlTypeName.INTEGER,
                externalService.mapExternalTypeToInternal("NUMBER", Types.NUMERIC, 5, 0));
        // NUMBER(10) exceeds 32-bit int -> DECIMAL
        assertEquals(SqlTypeName.DECIMAL,
                externalService.mapExternalTypeToInternal("NUMBER", Types.NUMERIC, 10, 0));
        // NUMBER(18,2) -> DECIMAL
        assertEquals(SqlTypeName.DECIMAL,
                externalService.mapExternalTypeToInternal("NUMBER", Types.NUMERIC, 18, 2));
        // Unconstrained Oracle NUMBER (scale -127) -> DECIMAL
        assertEquals(SqlTypeName.DECIMAL,
                externalService.mapExternalTypeToInternal("NUMBER", Types.NUMERIC, 0, -127));
        // Legacy 1-arg call with NUMBER -> DECIMAL
        assertEquals(SqlTypeName.DECIMAL,
                externalService.mapExternalTypeToInternal("NUMBER"));
    }

    @Test
    void mapsDialectNamesAndFallsBackToJdbcTypes() {
        assertEquals(SqlTypeName.VARCHAR, externalService.mapExternalTypeToInternal("NVARCHAR2"));
        assertEquals(SqlTypeName.VARCHAR, externalService.mapExternalTypeToInternal("CHARACTER VARYING"));
        assertEquals(SqlTypeName.DECIMAL, externalService.mapExternalTypeToInternal("BINARY_DOUBLE"));
        assertEquals(SqlTypeName.DECIMAL, externalService.mapExternalTypeToInternal("DOUBLE PRECISION"));
        assertEquals(SqlTypeName.TIMESTAMP, externalService.mapExternalTypeToInternal("TIMESTAMPTZ"));

        // Unknown name, resolved via java.sql.Types fallback
        assertEquals(SqlTypeName.VARCHAR,
                externalService.mapExternalTypeToInternal("CUSTOM_ORACLE_TEXT", Types.NVARCHAR, 100, 0));
        assertEquals(SqlTypeName.INTEGER,
                externalService.mapExternalTypeToInternal("CUSTOM_SMALLINT", Types.SMALLINT, 5, 0));
        assertEquals(SqlTypeName.DECIMAL,
                externalService.mapExternalTypeToInternal("CUSTOM_BIGINT", Types.BIGINT, 19, 0));
        assertEquals(SqlTypeName.TIMESTAMP,
                externalService.mapExternalTypeToInternal("CUSTOM_TSTZ", Types.TIMESTAMP_WITH_TIMEZONE, 0, 0));

        assertThrows(IllegalArgumentException.class,
                () -> externalService.mapExternalTypeToInternal("TOTALLY_UNKNOWN", Types.OTHER, 0, 0));
    }

    @Test
    void extractsNumbersAndTemporalsUniformly() {
        assertEquals(42, externalService.extractValue(BigDecimal.valueOf(42), SqlTypeName.INTEGER));
        assertEquals(7, externalService.extractValue((short) 7, SqlTypeName.INTEGER));
        assertEquals(12.5d, externalService.extractValue(BigDecimal.valueOf(12.5), SqlTypeName.DECIMAL));
        assertEquals(3.5d, externalService.extractValue(3.5f, SqlTypeName.DECIMAL));
        assertEquals(99.0d, externalService.extractValue(99L, SqlTypeName.DECIMAL));

        LocalDateTime ldt = LocalDateTime.of(2026, 12, 21, 10, 30, 0);
        long expectedMs = ldt.toInstant(ZoneOffset.UTC).toEpochMilli();
        assertEquals(expectedMs, externalService.extractValue(ldt, SqlTypeName.TIMESTAMP));
        assertEquals(expectedMs, externalService.extractValue(OffsetDateTime.of(ldt, ZoneOffset.UTC), SqlTypeName.TIMESTAMP));
        assertEquals(expectedMs, externalService.extractValue(Instant.ofEpochMilli(expectedMs), SqlTypeName.TIMESTAMP));

        LocalDate ld = LocalDate.of(2026, 12, 21);
        long expectedDateMs = ld.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
        assertEquals(expectedDateMs, externalService.extractValue(ld, SqlTypeName.DATE));
        assertEquals(expectedMs, externalService.extractValue(new Timestamp(expectedMs), SqlTypeName.DATE));
    }

    @Test
    void externalViewInfersTypesAndReadsRowsFromJdbc(@TempDir Path tempDir) throws Exception {
        String jdbcUrl = "jdbc:sqlite:" + tempDir.resolve("ext_test.db").toAbsolutePath();
        try (Connection conn = DriverManager.getConnection(jdbcUrl);
             Statement stmt = conn.createStatement()) {
            stmt.execute("CREATE TABLE clientes_ext (id INTEGER, nombre VARCHAR(50), monto NUMERIC)");
            stmt.execute("INSERT INTO clientes_ext VALUES (1, 'Empresa Sur', 1250.75)");
        }

        ApplicationContext ctx = mock(ApplicationContext.class);
        when(ctx.getBean("externalService", ExternalService.class)).thenReturn(externalService);
        when(ctx.getBean("engineService", EngineService.class)).thenReturn(engineService);
        new ApplicationContextUtils().setApplicationContext(ctx);

        ExternalView view = new ExternalView(
                "VENTAS",
                "V_CLIENTES_EXT",
                jdbcUrl,
                "",
                "",
                "SELECT id, nombre, monto FROM clientes_ext"
        );

        Map<String, SqlTypeName> inferred = view.getTypes();
        assertEquals(SqlTypeName.INTEGER, inferred.get("id"));
        assertEquals(SqlTypeName.VARCHAR, inferred.get("nombre"));
        assertEquals(SqlTypeName.DECIMAL, inferred.get("monto"));
        assertEquals(SqlTypeName.VARCHAR, inferred.get("MPP_PARTITION"));

        List<Object[]> rows = view.select(null, List.of());
        assertEquals(1, rows.size());
        assertTrue(List.of(rows.get(0)).contains("Empresa Sur"));
        assertTrue(List.of(rows.get(0)).contains(1250.75d));
        assertTrue(List.of(rows.get(0)).contains("node-1"));
    }
}
