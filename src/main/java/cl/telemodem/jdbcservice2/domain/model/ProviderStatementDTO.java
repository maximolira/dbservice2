package cl.telemodem.jdbcservice2.domain.model;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.calcite.sql.type.SqlTypeName;

import cl.telemodem.jdbcservice2.domain.core.Condition;
import lombok.Data;
import net.sf.jsqlparser.statement.Statement;

@Data
public class ProviderStatementDTO {
	private Statement parsedStatement;
	private Map<String, SqlTypeName> columnSchema;
	private Map<String, Object> options;
	private Map<String, Object> values;
	private List<Condition> conditions;
	private String table;
	private String schema;
	private Boolean existWhere;
	private String relatedSQL;
	
	public ProviderStatementDTO(){
		this.options = new HashMap<>();
	}
}
