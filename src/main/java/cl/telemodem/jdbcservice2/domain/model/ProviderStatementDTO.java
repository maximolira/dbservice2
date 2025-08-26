package cl.telemodem.jdbcservice2.domain.model;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.calcite.sql.type.SqlTypeName;

import com.google.common.collect.Multimap;

import cl.telemodem.jdbcservice2.domain.core.Condition;
import lombok.Data;
import net.sf.jsqlparser.statement.Statement;

@Data
public class ProviderStatementDTO {
	private Statement parsedStatement;
	private Map<String, SqlTypeName> columnSchema;
	private Map<String, Object> options = new HashMap<>();
	private Map<String, Object> values;
	private Multimap<Condition.Operator,Condition> conditions;
	private List<Map<String, Object>> rowsToUpdate;
	private List<String> findedColumns; 
	private String table;
	private String schema;
	private String relatedSQL;
	private List<Condition> updateConditions;
	private List<Condition> whereConditions;
	private List<String> updatedColumns; 
	private String privilege;
	private String object;
	private String grantee;
	private String objectType; 
	private String target;
	private String comment;
	private String columname;
	private String username;
	private String pwd;
	private String creator;
	private String procName;
	private String procBody;
	private Map<String, String> parameters;
}
