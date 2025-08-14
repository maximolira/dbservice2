package cl.telemodem.jdbcservice2.domain.statements;

import java.sql.SQLException;
import org.springframework.beans.factory.annotation.Autowired;
import cl.telemodem.jdbcservice2.domain.core.DroolsGlobal;
import cl.telemodem.jdbcservice2.domain.core.SqlStatementHandler;
import cl.telemodem.jdbcservice2.domain.model.ProviderStatementDTO;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.services.ProfileService;
import cl.telemodem.jdbcservice2.domain.types.MutableTable;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.insert.Insert;

@DroolsGlobal
public class InsertSelectStatement extends SqlStatementHandler {

	@Autowired
	private EngineService engine;
	
	@Autowired
	private ProfileService pservice;
	
	@Override
	protected ProviderStatementDTO parse(QueryContextDTO query) throws Exception {
		ProviderStatementDTO dto = new ProviderStatementDTO();
		net.sf.jsqlparser.statement.Statement statement = CCJSqlParserUtil.parse(query.getQuery());
    	Insert insert = (Insert) statement;
    	String[] parts = insert.getTable().getFullyQualifiedName().split("\\.", 2);
	    String schema = parts.length > 1 ? parts[0] : null;
	    String table = parts.length > 1 ? parts[1] : parts[0];
    	String originalSql = insert.getSelect().toString();
    	dto.setRelatedSQL(originalSql);
    	dto.setSchema(schema.trim().toUpperCase());
    	dto.setTable(table.trim().toUpperCase());
		return dto;
	}

	@Override
	protected void run(QueryContextDTO query, ProviderStatementDTO statementDTO) throws SQLException {
		var dtocontext = engine.executeStatements(statementDTO.getRelatedSQL(),engine.getOwner().get());
		JdbcSchema schema = engine.getAllSchemas().get(statementDTO.getSchema());
		var table = (MutableTable) schema.getTableMap().get(statementDTO.getTable());
		table.insert(dtocontext.getResultArray());
		schema.getTableMap().put(statementDTO.getTable(), table);
		engine.getAllSchemas().put(statementDTO.getSchema(), schema);
	}

	@Override
	protected Boolean isAbleTo(QueryContextDTO query) throws JSQLParserException {
		net.sf.jsqlparser.statement.Statement ctst = CCJSqlParserUtil.parse(query.getQuery());
		Insert ct = (Insert) ctst;
		var to = ct.getTable().getFullyQualifiedName().split("\\.")[0];
    	return (pservice.isAbleTo("INSERT", to, engine.getOwner().get()));
	}

}
