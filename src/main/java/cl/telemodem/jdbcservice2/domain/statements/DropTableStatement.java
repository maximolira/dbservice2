package cl.telemodem.jdbcservice2.domain.statements;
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
import net.sf.jsqlparser.statement.drop.Drop;

@Log4j2
@DroolsGlobal
public class DropTableStatement extends SqlStatementHandler  {

	
	@Override
	protected ProviderStatementDTO parse(StatementDTO query) throws JSQLParserException {
			net.sf.jsqlparser.statement.Statement statement = CCJSqlParserUtil.parse(query.getQuery());
	        Drop drop = (Drop) statement;
			ProviderStatementDTO provider = new ProviderStatementDTO();
			if(drop.getName().getFullyQualifiedName().contains(".")) {
				provider.setTable(drop.getName().getName().toUpperCase());
				provider.setSchema(drop.getName().getSchemaName().toUpperCase());
					
			} else {
				provider.setTable(drop.getName().getName().toUpperCase());
				provider.setSchema(engine.getOwner().get().trim().toUpperCase());
			}
			return provider;
	}

	@Override
	protected void run(StatementDTO query, ProviderStatementDTO statementDTO,QueryContextDTO context) {
		JdbcSchema schema = engine.getAllSchemas().get(statementDTO.getSchema());
		if(schema.getLastReadOffset()	< query.getOffset()) {
			schema.setLastReadOffset(query.getOffset());
			String tablename = statementDTO.getTable();
			schema.getTableMap().remove(tablename);
			schema.setLastReadOffset(query.getOffset());
			try {
				((MutableTable) schema.getTableMap().get(tablename.trim().toUpperCase())).unattach();	
			}catch (Exception e) {
				log.info("drop error::{}",e.getMessage());
			}
			engine.getAllSchemas().put(statementDTO.getSchema(), schema);
		}
	}

	@Override
	public Boolean isAbleTo(QueryContextDTO query) {
		try {
        	net.sf.jsqlparser.statement.Statement ctst = CCJSqlParserUtil.parse(query.getQuery());
        	 Drop drop = (Drop) ctst;
             if ("TABLE".equalsIgnoreCase(drop.getType())) { 
            	 String fullName = drop.getName().getFullyQualifiedName();
            	 if(fullName.contains(".")) {
            		var to = fullName.split("\\.")[0];
                  	return (pservice.isAbleTo("DROP", to,  query.getOwner().toUpperCase().trim()));	 
            	 } else {
                  	return (pservice.isAbleTo("DROP", query.getOwner().toUpperCase().trim(),  query.getOwner().toUpperCase().trim()));
            	 }
             } else {
            	 throw new IllegalAccessError("Unauthorized");
             }
		} catch (Exception e) {
			throw new IllegalAccessError("User not autorized");
		}
	}

}
