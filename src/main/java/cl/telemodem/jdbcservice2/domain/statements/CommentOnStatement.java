package cl.telemodem.jdbcservice2.domain.statements;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.calcite.schema.Table;
import cl.telemodem.jdbcservice2.domain.core.DroolsGlobal;
import cl.telemodem.jdbcservice2.domain.core.SqlStatementHandler;
import cl.telemodem.jdbcservice2.domain.model.ProviderStatementDTO;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.model.StatementDTO;
import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;
import cl.telemodem.jdbcservice2.domain.types.MutableTable;

@DroolsGlobal
public class CommentOnStatement extends SqlStatementHandler{

	@Override
	protected ProviderStatementDTO parse(StatementDTO query) throws Exception {
		ProviderStatementDTO dto = new ProviderStatementDTO();
		Pattern pattern = Pattern.compile(
	        "COMMENT\\s+ON\\s+(COLUMN|TABLE)\\s+([\\w\\.]+)\\s+IS\\s+'((?:[^']|'')*)'", 
	        Pattern.CASE_INSENSITIVE | Pattern.DOTALL
	    );
	    Matcher matcher = pattern.matcher(query.getQuery().trim());
	    if (matcher.matches()) {
	        String objectType = matcher.group(1).toUpperCase(); // "COLUMN" o "TABLE"
	        String objectName = matcher.group(2).toUpperCase(); // "SCHEMA.TABLE.COLUMN" o "SCHEMA.TABLE"
	        String target = objectName.split("\\.")[0];
	        String tablename = objectName.split("\\.")[1];
	        String comment = matcher.group(3).replace("''", "'"); // Reemplazar '' por ' para escapar comillas
	       
	        
	        dto.setObjectType(objectType);
	        dto.setSchema(target.trim().toUpperCase());
	        dto.setTable(tablename.trim().toUpperCase());
	        dto.setTarget(target);
	        dto.setComment(comment);
	        if(objectType.equals("COLUMN")) {
	        	String columnname = objectName.split("\\.")[2];
	        	dto.setColumname(columnname.trim().toUpperCase());
	        }
	        return dto;
	    } else {
	    	throw new IllegalArgumentException("Invalid Comment syntax: " + query.getQuery());
	    }
	}

	@Override
	protected void run(StatementDTO query, ProviderStatementDTO statementDTO,QueryContextDTO context) throws Exception {
		JdbcSchema schema = engine.getAllSchemas().get(statementDTO.getSchema());
	    var table = (MutableTable) schema.getTableMap().get(statementDTO.getTable());
	    if(statementDTO.getObjectType().equals("TABLE")) {
	    	table.setTableComments(statementDTO.getComment());
	    	schema.setLastReadOffset(query.getOffset());
	    	schema.getTableMap().put(statementDTO.getTable(), (Table) table);
	    } else {
	    	schema.getColumnComments().put(statementDTO.getTable()+"."+statementDTO.getColumname(),statementDTO.getComment());
	    }
	    engine.getAllSchemas().put(statementDTO.getSchema(), schema);
	}

	@Override
	public Boolean isAbleTo(QueryContextDTO query) throws Exception {
		StatementDTO dto = modelMapper.map(query, StatementDTO.class);
		var rsp = this.parse(dto);
		return (pservice.isAbleTo("DESCRIBE", rsp.getSchema(),  query.getOwner().toUpperCase().trim()));
	}

}
