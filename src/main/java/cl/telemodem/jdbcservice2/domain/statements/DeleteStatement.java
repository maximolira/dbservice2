package cl.telemodem.jdbcservice2.domain.statements;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.Multimap;
import cl.telemodem.jdbcservice2.domain.core.Condition;
import cl.telemodem.jdbcservice2.domain.core.DroolsGlobal;
import cl.telemodem.jdbcservice2.domain.core.QueryResultIterator;
import cl.telemodem.jdbcservice2.domain.core.SqlStatementHandler;
import cl.telemodem.jdbcservice2.domain.model.ProviderStatementDTO;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.model.StatementDTO;
import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;
import cl.telemodem.jdbcservice2.domain.types.MutableTable;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.delete.Delete;

@DroolsGlobal
public class DeleteStatement extends SqlStatementHandler {
	
	@Override
	protected ProviderStatementDTO parse(StatementDTO query) throws Exception {
		ProviderStatementDTO dto = new ProviderStatementDTO();
	    net.sf.jsqlparser.statement.Statement statement = CCJSqlParserUtil.parse(query.getQuery());
	    var delete = (Delete) statement;
	    String[] parts = delete.getTable().getFullyQualifiedName().split("\\.", 2);
	    String schema = parts.length > 1 ? parts[0] : engine.getOwner().get().trim().toUpperCase();
	    var schemaObj = engine.getAllSchemas().get(schema.trim().toUpperCase());
	    var columns = metadata.getColumns(schemaObj);
	    var columnsAll = columns.stream()
	            .filter(ele -> ele[1].toString().equalsIgnoreCase(delete.getTable().getName()))
	            .collect(Collectors.toList());
	    Multimap<Condition.Operator,Condition> conditions = ArrayListMultimap.create();
	    if (delete.getWhere() != null) {
	        extractConditions(delete.getWhere(), columnsAll, conditions);
	        dto.setConditions(conditions);
	    } 
	    dto.setTable(delete.getTable().getName().trim().toUpperCase());
	    dto.setSchema(schema.trim().toUpperCase());
	    
	    return dto;
	}

	
	@Override
	protected void run(StatementDTO query, ProviderStatementDTO statementDTO,QueryContextDTO context) {
		JdbcSchema schema = engine.getAllSchemas().get(statementDTO.getSchema());
		var table1 = (MutableTable) schema.getTableMap().get(statementDTO.getTable());
		var data = statementDTO.getConditions();
		table1.getCache().clear();
		Integer affectedRows = table1.delete(data);
		schema.getTableMap().put(statementDTO.getTable(), table1);
		schema.setLastReadOffset(query.getOffset());
		engine.getAllSchemas().put(statementDTO.getSchema(), schema);
		context.setHasResultSet(true);
		context.setResultIterator(new QueryResultIterator(
			    List.of(Map.of("AFFECTED_ROWS", affectedRows)),
			    List.of(new QueryResultIterator.ColumnMeta("AFFECTED_ROWS", "INTEGER", 11, false))
		));
	}

	@Override
	public Boolean isAbleTo(QueryContextDTO query) throws JSQLParserException {
		net.sf.jsqlparser.statement.Statement ctst = CCJSqlParserUtil.parse(query.getQuery());
		Delete dele = (Delete) ctst;
		if(dele.getTable().getFullyQualifiedName().contains(".")) {
			var to = dele.getTable().getFullyQualifiedName().split("\\.")[0];
	    	return (pservice.isAbleTo("DELETE", to,  query.getOwner().toUpperCase().trim()));	
		} else {
	    	return (pservice.isAbleTo("DELETE", query.getOwner().toUpperCase().trim(),  query.getOwner().toUpperCase().trim()));
		}
	}
	
}
