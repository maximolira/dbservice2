package cl.telemodem.jdbcservice2.domain.core;

import java.util.Map;

import org.apache.calcite.sql.type.SqlTypeName;

public interface CustomTable {
	public String getComments();
	public Map<String,SqlTypeName> getTypes();
}
