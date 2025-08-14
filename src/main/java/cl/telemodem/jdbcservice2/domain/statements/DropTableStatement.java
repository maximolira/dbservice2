package cl.telemodem.jdbcservice2.domain.statements;

import org.springframework.beans.factory.annotation.Autowired;
import cl.telemodem.jdbcservice2.domain.core.DroolsGlobal;
import cl.telemodem.jdbcservice2.domain.core.SqlStatementHandler;
import cl.telemodem.jdbcservice2.domain.model.ProviderStatementDTO;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.services.ProfileService;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.drop.Drop;

@DroolsGlobal
public class DropTableStatement extends SqlStatementHandler  {

	@Autowired
	private EngineService engine;
	
	@Autowired
	private ProfileService pservice;
	
	@Override
	protected ProviderStatementDTO parse(QueryContextDTO query) throws JSQLParserException {
			net.sf.jsqlparser.statement.Statement statement = CCJSqlParserUtil.parse(query.getQuery());
	        Drop drop = (Drop) statement;
			ProviderStatementDTO provider = new ProviderStatementDTO();
			provider.setTable(drop.getName().getName().toUpperCase());
			provider.setSchema(drop.getName().getSchemaName().toUpperCase());
			return provider;	
	}

	@Override
	protected void run(QueryContextDTO query, ProviderStatementDTO statementDTO) {
		JdbcSchema schema = engine.getAllSchemas().get(statementDTO.getSchema());
		schema.getTableMap().remove(statementDTO.getTable());
		engine.getAllSchemas().put(statementDTO.getSchema(), schema);
	}

	@Override
	protected Boolean isAbleTo(QueryContextDTO query) {
		try {
        	net.sf.jsqlparser.statement.Statement ctst = CCJSqlParserUtil.parse(query.getQuery());
        	 Drop drop = (Drop) ctst;
             if ("TABLE".equalsIgnoreCase(drop.getType())) { 
            	 String fullName = drop.getName().getFullyQualifiedName(); 
            	 var to = fullName.split("\\.")[0];
             	return (pservice.isAbleTo("CREATE", to, engine.getOwner().get()));
             } else {
            	 throw new IllegalAccessError("Unauthorized");
             }
		} catch (Exception e) {
			throw new IllegalAccessError("User not autorized");
		}
	}

}
