package cl.telemodem.jdbcservice2.infraestructure.input.mcp;

import java.util.List;
import java.util.Map;

import org.apache.calcite.jdbc.JavaTypeFactoryImpl;
import org.apache.calcite.rel.type.RelDataType;
import org.apache.calcite.rel.type.RelDataTypeField;
import org.apache.calcite.schema.Table;
import org.json.JSONArray;
import org.json.JSONObject;
import org.springaicommunity.mcp.annotation.McpTool;
import org.springaicommunity.mcp.annotation.McpToolParam;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import cl.telemodem.jdbcservice2.application.input.EnginePort;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;
import cl.telemodem.jdbcservice2.infraestructure.serializers.ResponseSerializer;
import lombok.extern.log4j.Log4j2;

/**
 * Exposes database query execution and schema inspection as MCP tools over Streamable HTTP.
 */
@Log4j2
@Service
public class JdbcMcpToolsService {

	private final EnginePort engine;
	private final ResponseSerializer serializer;
	private final String defaultUsername;

	public JdbcMcpToolsService(
			EnginePort engine,
			ResponseSerializer serializer,
			@Value("${default.credentials.username:admin}") String defaultUsername) {
		this.engine = engine;
		this.serializer = serializer;
		this.defaultUsername = defaultUsername;
	}

	/**
	 * Executes one or more SQL statements against jdbcservice2 and returns JSON results.
	 */
	@McpTool(
			name = "execute_sql",
			description = "Executes one or more SQL statements (SELECT, INSERT, UPDATE, DELETE, CREATE, etc.) on jdbcservice2 and returns the result set or execution summary as JSON.")
	public String executeSql(
			@McpToolParam(description = "SQL statement or semicolon-separated statements to execute", required = true) String sql,
			@McpToolParam(description = "Optional database username/owner; defaults to the configured admin user", required = false) String username) {
		String effectiveUser = (username != null && !username.isBlank()) ? username.trim() : defaultUsername;
		try {
			JSONArray results = new JSONArray();
			List<QueryContextDTO> contexts = engine.executeStatements(sql, effectiveUser);
			for (QueryContextDTO dto : contexts) {
				if (Boolean.TRUE.equals(dto.getHasError())) {
					Exception ex = dto.getException();
					String msg = (ex != null && ex.getMessage() != null) ? ex.getMessage() : "Unknown SQL error";
					return new JSONObject().put("error", msg).toString();
				}
				results.put(serializer.build(dto));
			}
			return results.toString();
		} catch (Exception e) {
			log.error("MCP execute_sql failed for user {}", effectiveUser, e);
			String msg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
			return new JSONObject().put("error", msg).toString();
		}
	}

	/**
	 * Lists all available schemas and their tables.
	 */
	@McpTool(
			name = "list_schemas",
			description = "Lists all schemas and table names currently registered in jdbcservice2.")
	public String listSchemas() {
		JSONObject out = new JSONObject();
		Map<String, JdbcSchema> schemas = engine.getAllSchemas();
		for (Map.Entry<String, JdbcSchema> entry : schemas.entrySet()) {
			JSONArray tables = new JSONArray();
			if (entry.getValue() != null && entry.getValue().getTableMap() != null) {
				entry.getValue().getTableMap().keySet().stream().sorted().forEach(tables::put);
			}
			out.put(entry.getKey(), tables);
		}
		return out.toString();
	}

	/**
	 * Describes the columns and SQL types of a given table.
	 */
	@McpTool(
			name = "describe_table",
			description = "Returns column names, SQL types, and nullability for a specific table in a schema.")
	public String describeTable(
			@McpToolParam(description = "Schema name (e.g. BASE or PUBLIC)", required = true) String schemaName,
			@McpToolParam(description = "Table name", required = true) String tableName) {
		Map<String, JdbcSchema> schemas = engine.getAllSchemas();
		JdbcSchema schema = findIgnoreCase(schemas, schemaName);
		if (schema == null) {
			return new JSONObject().put("error", "Schema not found: " + schemaName).toString();
		}
		Table table = findIgnoreCase(schema.getTableMap(), tableName);
		if (table == null) {
			return new JSONObject().put("error", "Table not found: " + tableName + " in schema " + schemaName).toString();
		}

		RelDataType rowType = table.getRowType(new JavaTypeFactoryImpl());
		JSONArray columns = new JSONArray();
		for (RelDataTypeField field : rowType.getFieldList()) {
			JSONObject col = new JSONObject();
			col.put("name", field.getName());
			col.put("type", field.getType().getSqlTypeName().getName());
			col.put("nullable", field.getType().isNullable());
			columns.put(col);
		}
		return new JSONObject()
				.put("schema", schemaName)
				.put("table", tableName)
				.put("columns", columns)
				.toString();
	}

	private static <T> T findIgnoreCase(Map<String, T> map, String key) {
		if (map == null || key == null) {
			return null;
		}
		T exact = map.get(key);
		if (exact != null) {
			return exact;
		}
		for (Map.Entry<String, T> entry : map.entrySet()) {
			if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(key)) {
				return entry.getValue();
			}
		}
		return null;
	}
}
