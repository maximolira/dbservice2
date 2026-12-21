package cl.telemodem.jdbcservice2.unit.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.apache.calcite.rel.type.RelDataType;
import org.apache.calcite.rel.type.RelDataTypeFactory;
import org.apache.calcite.schema.Table;
import org.apache.calcite.sql.type.SqlTypeName;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import cl.telemodem.jdbcservice2.application.input.EnginePort;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;
import cl.telemodem.jdbcservice2.infraestructure.input.mcp.JdbcMcpToolsService;
import cl.telemodem.jdbcservice2.infraestructure.serializers.ResponseSerializer;

class JdbcMcpToolsServiceTest {

	private EnginePort engine;
	private ResponseSerializer serializer;
	private JdbcMcpToolsService service;

	@BeforeEach
	void setUp() {
		engine = mock(EnginePort.class);
		serializer = new ResponseSerializer();
		service = new JdbcMcpToolsService(engine, serializer, "admin");
	}

	@Test
	void executeSqlUsesDefaultUsernameAndSerializesResults() {
		QueryContextDTO dto = new QueryContextDTO();
		dto.setQueryId("q-1");
		dto.setQuery("SELECT 1");
		dto.setOwner("admin");
		dto.setHasResultSet(false);
		dto.setHasError(false);

		when(engine.executeStatements("SELECT 1", "admin")).thenReturn(List.of(dto));

		String json = service.executeSql("SELECT 1", null);
		JSONArray arr = new JSONArray(json);
		assertEquals(1, arr.length());
		assertEquals("q-1", arr.getJSONObject(0).getString("queryId"));
		verify(engine).executeStatements("SELECT 1", "admin");
	}

	@Test
	void executeSqlReturnsErrorJsonWhenQueryFails() {
		QueryContextDTO dto = new QueryContextDTO();
		dto.setHasError(true);
		dto.setException(new IllegalArgumentException("Syntax error"));

		when(engine.executeStatements("BAD SQL", "alice")).thenReturn(List.of(dto));

		String json = service.executeSql("BAD SQL", "alice");
		JSONObject obj = new JSONObject(json);
		assertEquals("Syntax error", obj.getString("error"));
	}

	@Test
	void listSchemasReturnsSortedTablesPerSchema() {
		JdbcSchema base = new JdbcSchema();
		base.setTableMap(Map.of("USERS", mock(Table.class), "AUDIT", mock(Table.class)));
		when(engine.getAllSchemas()).thenReturn(Map.of("BASE", base));

		JSONObject result = new JSONObject(service.listSchemas());
		JSONArray tables = result.getJSONArray("BASE");
		assertEquals(List.of("AUDIT", "USERS"), List.of(tables.getString(0), tables.getString(1)));
	}

	@Test
	void describeTableReturnsColumnsAndHandlesMissingTable() {
		Table table = mock(Table.class);
		when(table.getRowType(org.mockito.ArgumentMatchers.any(RelDataTypeFactory.class))).thenAnswer(inv -> {
			RelDataTypeFactory tf = inv.getArgument(0);
			RelDataType idType = tf.createSqlType(SqlTypeName.INTEGER);
			RelDataType nameType = tf.createTypeWithNullability(tf.createSqlType(SqlTypeName.VARCHAR), true);
			return tf.builder().add("ID", idType).add("NAME", nameType).build();
		});

		JdbcSchema schema = new JdbcSchema();
		schema.setTableMap(Map.of("USERS", table));
		when(engine.getAllSchemas()).thenReturn(Map.of("PUBLIC", schema));

		JSONObject desc = new JSONObject(service.describeTable("public", "users"));
		JSONArray cols = desc.getJSONArray("columns");
		assertEquals(2, cols.length());
		assertEquals("ID", cols.getJSONObject(0).getString("name"));
		assertEquals("INTEGER", cols.getJSONObject(0).getString("type"));

		JSONObject missing = new JSONObject(service.describeTable("public", "unknown"));
		assertTrue(missing.getString("error").contains("Table not found"));
	}
}
