package cl.telemodem.jdbcservice2.domain.statements;

import java.sql.SQLException;

import org.springframework.beans.factory.annotation.Autowired;

import cl.telemodem.jdbcservice2.application.output.ResponseOutputPort;
import cl.telemodem.jdbcservice2.domain.core.DroolsGlobal;
import cl.telemodem.jdbcservice2.domain.core.SqlStatementHandler;
import cl.telemodem.jdbcservice2.domain.model.ProviderStatementDTO;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.model.StatementDTO;
import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;
import cl.telemodem.jdbcservice2.domain.types.MutableTable;
import lombok.extern.log4j.Log4j2;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.insert.Insert;

@DroolsGlobal
@Log4j2
public class InsertSelectStatement extends SqlStatementHandler {
	
	@Autowired
	private ResponseOutputPort serializer;
	
	@Override
	protected ProviderStatementDTO parse(StatementDTO query) throws Exception {
		ProviderStatementDTO dto = new ProviderStatementDTO();
		net.sf.jsqlparser.statement.Statement statement = CCJSqlParserUtil.parse(query.getQuery());
    	Insert insert = (Insert) statement;
    	String[] parts = insert.getTable().getFullyQualifiedName().split("\\.", 2);
	    String schema = parts.length > 1 ? parts[0] : engine.getOwner().get().trim().toUpperCase();
	    String table = parts.length > 1 ? parts[1] : parts[0];
    	String originalSql = insert.getSelect().toString();
    	dto.setRelatedSQL(originalSql);
    	dto.setSchema(schema.trim().toUpperCase());
    	dto.setTable(table.trim().toUpperCase());
		return dto;
	}

	@Override
	protected void run(StatementDTO query, ProviderStatementDTO statementDTO,QueryContextDTO context) throws SQLException {
		var list = engine.executeStatements(statementDTO.getRelatedSQL(), query.getOwner().toUpperCase().trim());
		if(list.isEmpty()) {
			throw new IllegalArgumentException("select is empty!");
		}
		var dtocontext = list.get(0);
		JdbcSchema schema = engine.getAllSchemas().get(statementDTO.getSchema());
		var table = (MutableTable) schema.getTableMap().get(statementDTO.getTable());
		table.getCache().clear();
		var resultarr = serializer.getResultArray(dtocontext.getResultIterator(),dtocontext.getHasResultSet());
		log.info("size of insert...select  bulk: {}",resultarr.size());
		var newvalues = table.insert(resultarr);
		context.setAutonumbers(newvalues);
		schema.getTableMap().put(statementDTO.getTable(), table);
		schema.setLastReadOffset(query.getOffset());
		engine.getAllSchemas().put(statementDTO.getSchema(), schema);
	}

	@Override
	public Boolean isAbleTo(QueryContextDTO query) throws JSQLParserException {
		net.sf.jsqlparser.statement.Statement ctst = CCJSqlParserUtil.parse(query.getQuery());
		Insert ct = (Insert) ctst;
		if(ct.getTable().getFullyQualifiedName().contains(".")) {
			var to = ct.getTable().getFullyQualifiedName().split("\\.")[0];
	    	return (pservice.isAbleTo("INSERT", to,  query.getOwner().toUpperCase().trim()));	
		} else {
	    	return (pservice.isAbleTo("INSERT", query.getOwner().toUpperCase().trim(),  query.getOwner().toUpperCase().trim()));
		}
		
	}

}
