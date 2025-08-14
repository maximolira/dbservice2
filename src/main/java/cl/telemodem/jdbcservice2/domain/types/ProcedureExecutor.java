package cl.telemodem.jdbcservice2.domain.types;

import java.util.Map;

import org.apache.calcite.sql.type.SqlTypeName;

public abstract class ProcedureExecutor {

	public abstract String getComments();
	public abstract Map<String,SqlTypeName> getTypes();
}
