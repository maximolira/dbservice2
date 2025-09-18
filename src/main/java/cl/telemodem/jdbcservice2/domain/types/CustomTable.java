package cl.telemodem.jdbcservice2.domain.types;

import java.util.Map;

import org.apache.calcite.sql.type.SqlTypeName;

public interface CustomTable {
	public String getComments();
	public String getTablename();
	public void setComments(String comments);
	public String getTableType();
	public Map<String,SqlTypeName> getTypes();
}
