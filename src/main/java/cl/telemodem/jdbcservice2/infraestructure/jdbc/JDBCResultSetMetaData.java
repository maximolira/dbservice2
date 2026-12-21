package cl.telemodem.jdbcservice2.infraestructure.jdbc;


import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.sql.Time;
import java.sql.Timestamp;
import java.sql.Types;
import org.json.JSONArray;
import org.json.JSONObject;

public class JDBCResultSetMetaData implements ResultSetMetaData {

	private JSONArray jsonArray;
	private String schemaName;
	
	public JDBCResultSetMetaData(JSONArray jsonArray,String schemaName) {
		this.jsonArray = jsonArray;
		this.schemaName = schemaName;
	}

	@Override
	public <T> T unwrap(Class<T> iface) throws SQLException {
		if (iface != null && iface.isInstance(this)) {
			return iface.cast(this);
		}
		throw new SQLFeatureNotSupportedException("Not a wrapper for " + iface);
	}

	@Override
	public boolean isWrapperFor(Class<?> iface) throws SQLException {
		return iface != null && iface.isInstance(this);
	}

	@Override
	public int getColumnCount() throws SQLException {
		return jsonArray.length();
	}

	@Override
	public boolean isAutoIncrement(int column) throws SQLException {
		
		return false;
	}

	@Override
	public boolean isCaseSensitive(int column) throws SQLException {
		
		return false;
	}

	@Override
	public boolean isSearchable(int column) throws SQLException {
		
		return false;
	}

	@Override
	public boolean isCurrency(int column) throws SQLException {
		
		return false;
	}

	@Override
	public int isNullable(int column) throws SQLException {
		if (column < 1 || column > jsonArray.length()) {
			return ResultSetMetaData.columnNullableUnknown;
		}
		JSONObject meta = jsonArray.getJSONObject(column - 1);
		if (meta.has("isNullable")) {
			return meta.optBoolean("isNullable", true) ? ResultSetMetaData.columnNullable : ResultSetMetaData.columnNoNulls;
		}
		return ResultSetMetaData.columnNullableUnknown;
	}

	@Override
	public boolean isSigned(int column) throws SQLException {
		
		return false;
	}

	@Override
	public int getColumnDisplaySize(int column) throws SQLException {
		if(column > jsonArray.length()) {
			throw new SQLException("no existe la columna ::"+jsonArray.toString());
		} else {
			return jsonArray.getJSONObject(column - 1).getInt("size");	
		}
	}

	@Override
	public String getColumnLabel(int column) throws SQLException {
		if(column > jsonArray.length()) {
			throw new SQLException("no existe la columna ::"+column+jsonArray.toString());
		} else {
			return jsonArray.getJSONObject(column - 1).getString("name");
		}
	}

	@Override
	public String getColumnName(int column) throws SQLException {
		if(column > jsonArray.length()) {
			throw new SQLException("no existe la columna ::"+column+jsonArray.toString());
		} else {
			return jsonArray.getJSONObject(column - 1).getString("name");
		}
	}

	@Override
	public String getSchemaName(int column) throws SQLException {
		return this.schemaName;
	}

	@Override
	public int getPrecision(int column) throws SQLException {
		if (column < 1 || column > jsonArray.length()) {
			return 0;
		}
		int size = jsonArray.getJSONObject(column - 1).optInt("size", 0);
		if (size > 0) {
			return size;
		}
		return switch (getColumnType(column)) {
			case Types.INTEGER, Types.SMALLINT, Types.TINYINT -> 10;
			case Types.BIGINT -> 19;
			case Types.DOUBLE, Types.FLOAT, Types.REAL -> 15;
			case Types.DECIMAL, Types.NUMERIC -> 38;
			case Types.BOOLEAN, Types.BIT -> 1;
			case Types.DATE -> 10;
			case Types.TIME -> 8;
			case Types.TIMESTAMP -> 26;
			default -> 255;
		};
	}

	@Override
	public int getScale(int column) throws SQLException {
		
		return 0;
	}

	@Override
	public String getTableName(int column) throws SQLException {
		return "";
	}

	@Override
	public String getCatalogName(int column) throws SQLException {
		return "";
	}

	@Override
	public int getColumnType(int column) throws SQLException {
		if (column < 1 || column > jsonArray.length()) {
			throw new SQLException("no existe la columna ::" + column + jsonArray.toString());
		}
		JSONObject meta = jsonArray.getJSONObject(column - 1);
		Object rawType = meta.opt("type");
		if (rawType instanceof Number n) {
			return n.intValue();
		}
		if (rawType != null) {
			return mapTypeNameToSqlType(rawType.toString());
		}
		return Types.VARCHAR;
	}

	@Override
	public String getColumnTypeName(int column) throws SQLException {
		if (column < 1 || column > jsonArray.length()) {
			throw new SQLException("no existe la columna ::" + column + jsonArray.toString());
		}
		JSONObject meta = jsonArray.getJSONObject(column - 1);
		Object rawType = meta.opt("type");
		if (rawType instanceof Number n) {
			return mapSqlTypeToName(n.intValue());
		}
		return rawType != null ? rawType.toString().toUpperCase() : "VARCHAR";
	}

	@Override
	public boolean isReadOnly(int column) throws SQLException {
		
		return false;
	}

	@Override
	public boolean isWritable(int column) throws SQLException {
		
		return false;
	}

	@Override
	public boolean isDefinitelyWritable(int column) throws SQLException {
		
		return false;
	}

	@Override
	public String getColumnClassName(int column) throws SQLException {
		return switch (getColumnType(column)) {
			case Types.INTEGER, Types.SMALLINT, Types.TINYINT -> Integer.class.getName();
			case Types.BIGINT -> Long.class.getName();
			case Types.DOUBLE, Types.FLOAT, Types.REAL -> Double.class.getName();
			case Types.DECIMAL, Types.NUMERIC -> BigDecimal.class.getName();
			case Types.BOOLEAN, Types.BIT -> Boolean.class.getName();
			case Types.DATE -> Date.class.getName();
			case Types.TIME -> Time.class.getName();
			case Types.TIMESTAMP -> Timestamp.class.getName();
			default -> String.class.getName();
		};
	}

	private static int mapTypeNameToSqlType(String name) {
		return switch (name.trim().toUpperCase()) {
			case "INTEGER", "INT" -> Types.INTEGER;
			case "BIGINT", "LONG" -> Types.BIGINT;
			case "DOUBLE", "FLOAT" -> Types.DOUBLE;
			case "DECIMAL", "NUMERIC" -> Types.DECIMAL;
			case "BOOLEAN", "BIT" -> Types.BOOLEAN;
			case "DATE" -> Types.DATE;
			case "TIME" -> Types.TIME;
			case "TIMESTAMP" -> Types.TIMESTAMP;
			default -> Types.VARCHAR;
		};
	}

	private static String mapSqlTypeToName(int sqlType) {
		return switch (sqlType) {
			case Types.INTEGER, Types.SMALLINT, Types.TINYINT -> "INTEGER";
			case Types.BIGINT -> "BIGINT";
			case Types.DOUBLE, Types.FLOAT, Types.REAL -> "DOUBLE";
			case Types.DECIMAL, Types.NUMERIC -> "DECIMAL";
			case Types.BOOLEAN, Types.BIT -> "BOOLEAN";
			case Types.DATE -> "DATE";
			case Types.TIME -> "TIME";
			case Types.TIMESTAMP -> "TIMESTAMP";
			default -> "VARCHAR";
		};
	}

}
