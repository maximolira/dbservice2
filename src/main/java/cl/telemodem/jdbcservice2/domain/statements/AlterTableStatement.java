package cl.telemodem.jdbcservice2.domain.statements;

import java.sql.SQLException;
import cl.telemodem.jdbcservice2.domain.core.DroolsGlobal;
import cl.telemodem.jdbcservice2.domain.core.SqlStatementHandler;
import cl.telemodem.jdbcservice2.domain.model.ProviderStatementDTO;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.model.StatementDTO;
import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;
import cl.telemodem.jdbcservice2.domain.types.MutableTable;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.alter.Alter;
import net.sf.jsqlparser.statement.alter.AlterExpression;
import net.sf.jsqlparser.statement.alter.AlterOperation;

@DroolsGlobal
public class AlterTableStatement extends SqlStatementHandler{

	@Override
	protected ProviderStatementDTO parse(StatementDTO query) throws Exception {
		ProviderStatementDTO returnable = new ProviderStatementDTO();
		net.sf.jsqlparser.statement.Statement statement = CCJSqlParserUtil.parse(query.getQuery());
		Alter alter = (Alter) statement;
		returnable.setTable(alter.getTable().getName().toUpperCase().trim());
		returnable.setParsedStatement(statement);
		if(alter.getTable().getFullyQualifiedName().contains(".")) {
			JdbcSchema schema = engine.getAllSchemas().get(engine.getOwner().get().trim().toUpperCase());
		    returnable.setSchema(schema.getName());
		} else {
			JdbcSchema schema = engine.getAllSchemas().get(engine.getOwner().get().toUpperCase().trim());
		    returnable.setSchema(schema.getName());	
		}
	    return returnable;
	}

	@Override
	protected void run(StatementDTO query, ProviderStatementDTO statementDTO,QueryContextDTO context) throws SQLException {
		Alter alter = (Alter) statementDTO.getParsedStatement();
	    JdbcSchema schema = engine.getAllSchemas().get(statementDTO.getSchema());
	    var table = schema.getTable(statementDTO.getTable());
	    if(table instanceof MutableTable) {
	    	for (AlterExpression expr : alter.getAlterExpressions()) {
	    		var mtable = (MutableTable) table;
	    		mtable.getCache().clear();
	    		if (expr.getOperation() == AlterOperation.ADD) {
	    			mtable.alterAdd(expr);
		        } else if (expr.getOperation() == AlterOperation.DROP) {
		        	mtable.alterRemove(expr);
		        }
		    }
	    }
	    schema.getTableMap().put(statementDTO.getTable(), table);
	    schema.setLastReadOffset(query.getOffset());
		engine.getAllSchemas().put(statementDTO.getSchema(), schema);
	}

	@Override
	public Boolean isAbleTo(QueryContextDTO query) throws JSQLParserException {
		net.sf.jsqlparser.statement.Statement ctst = CCJSqlParserUtil.parse(query.getQuery());
		Alter alter = (Alter) ctst;
		if(alter.getTable().getFullyQualifiedName().contains(".")) {
			var to = alter.getTable().getFullyQualifiedName().split("\\.")[0];
			return (pservice.isAbleTo("ALTER", to, query.getOwner().toUpperCase().trim()));	
		} else {
			return (pservice.isAbleTo("ALTER", engine.getOwner().get().trim().toUpperCase(), query.getOwner().toUpperCase().trim()));
		}
	}


}
