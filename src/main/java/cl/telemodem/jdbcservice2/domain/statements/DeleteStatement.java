package cl.telemodem.jdbcservice2.domain.statements;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import cl.telemodem.jdbcservice2.domain.core.Condition;
import cl.telemodem.jdbcservice2.domain.core.DroolsGlobal;
import cl.telemodem.jdbcservice2.domain.core.SqlStatementHandler;
import cl.telemodem.jdbcservice2.domain.model.ProviderStatementDTO;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.services.MetadataService;
import cl.telemodem.jdbcservice2.domain.services.ProfileService;
import cl.telemodem.jdbcservice2.domain.types.MutableTable;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.expression.BinaryExpression;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.delete.Delete;

@DroolsGlobal
public class DeleteStatement extends SqlStatementHandler {
	
	@Autowired
	private EngineService engine;
	
	@Autowired
	private ProfileService pservice;

	@Autowired 
	private MetadataService metadata;
	
	@Override
	protected ProviderStatementDTO parse(QueryContextDTO query) throws Exception {
		ProviderStatementDTO dto = new ProviderStatementDTO();
	    net.sf.jsqlparser.statement.Statement statement = CCJSqlParserUtil.parse(query.getQuery());
	    var delete = (Delete) statement;
	    String[] parts = delete.getTable().getFullyQualifiedName().split("\\.", 2);
	    String schema = parts.length > 1 ? parts[0] : null;
	    var columns = metadata.getAllColumns(engine.getAllSchemas());
	    var columnsAll = columns.stream()
	            .filter(ele -> ele[1].toString().equalsIgnoreCase(delete.getTable().getName()))
	            .collect(Collectors.toList());
	    List<Condition> conditions = new ArrayList<>();
	    if (delete.getWhere() != null) {
	    	dto.setExistWhere(true);
	        extractConditions(delete.getWhere(), columnsAll, conditions);
	    } else {
	    	dto.setExistWhere(false);
	    }
	    dto.setTable(delete.getTable().getName().trim().toUpperCase());
	    dto.setSchema(schema.trim().toUpperCase());
	    dto.setConditions(conditions);
	    return dto;
	}

	private void extractConditions(Expression expr, List<Object[]> columnsAll, List<Condition> conditions) {

	    if (expr instanceof BinaryExpression binExpr
	            && !(binExpr instanceof net.sf.jsqlparser.expression.operators.conditional.AndExpression)
	            && !(binExpr instanceof net.sf.jsqlparser.expression.operators.conditional.OrExpression)) {

	        String left = binExpr.getLeftExpression().toString();
	        String right = binExpr.getRightExpression().toString();
	        String operatorStr = binExpr.getStringExpression().trim().toUpperCase(); // '=', '>', '<', 'LIKE', etc.

	        Condition.Operator operator;
	        switch (operatorStr) {
	            case "=": operator = Condition.Operator.EQ; break;
	            case "<>":
	            case "!=": operator = Condition.Operator.NEQ; break;
	            case "<": operator = Condition.Operator.LT; break;
	            case "<=": operator = Condition.Operator.LTE; break;
	            case ">": operator = Condition.Operator.GT; break;
	            case ">=": operator = Condition.Operator.GTE; break;
	            case "LIKE": operator = Condition.Operator.LIKE; break;
	            case "ILIKE": operator = Condition.Operator.ILIKE; break;
	            default: throw new IllegalArgumentException("Operador no soportado: " + operatorStr);
	        }

	        // Caso columna a la izquierda
	        columnsAll.stream()
	            .filter(col -> col[3].toString().equalsIgnoreCase(left))
	            .findFirst()
	            .ifPresent(col -> {
	                Object value = convertValue(right, col[2].toString());
	                conditions.add(new Condition(col[3].toString(), operator, value));
	            });

	        // Caso columna a la derecha
	        columnsAll.stream()
	            .filter(col -> col[3].toString().equalsIgnoreCase(right))
	            .findFirst()
	            .ifPresent(col -> {
	                Object value = convertValue(left, col[2].toString());
	                conditions.add(new Condition(col[3].toString(), operator, value));
	            });

	    }
	    // Procesar AND recursivamente
	    else if (expr instanceof net.sf.jsqlparser.expression.operators.conditional.AndExpression andExpr) {
	        extractConditions(andExpr.getLeftExpression(), columnsAll, conditions);
	        extractConditions(andExpr.getRightExpression(), columnsAll, conditions);
	    }
	    // Procesar OR recursivamente
	    else if (expr instanceof net.sf.jsqlparser.expression.operators.conditional.OrExpression orExpr) {
	        extractConditions(orExpr.getLeftExpression(), columnsAll, conditions);
	        extractConditions(orExpr.getRightExpression(), columnsAll, conditions);
	    }
	}
	
	
	@SuppressWarnings("unchecked")
	private Object convertValue(String rawValue, String sqlTypeName) {
	    return ( (Function<String, Object>) engine.supportedDataTypes().stream()
	        .filter(t -> t.get("name").toString().equalsIgnoreCase(sqlTypeName))
	        .findFirst()
	        .orElseThrow(() -> new IllegalArgumentException("Tipo no soportado: " + sqlTypeName))
	        .get("converter") )
	        .apply(rawValue);
	}
	
	@Override
	protected void run(QueryContextDTO query, ProviderStatementDTO statementDTO) {
		JdbcSchema schema = engine.getAllSchemas().get(statementDTO.getSchema());
		var table1 = (MutableTable) schema.getTableMap().get(statementDTO.getTable());
		var data = statementDTO.getConditions();
		table1.delete(data,statementDTO.getExistWhere());
		schema.getTableMap().put(statementDTO.getTable(), table1);
		engine.getAllSchemas().put(statementDTO.getSchema(), schema);
	}

	@Override
	protected Boolean isAbleTo(QueryContextDTO query) throws JSQLParserException {
		net.sf.jsqlparser.statement.Statement ctst = CCJSqlParserUtil.parse(query.getQuery());
		Delete ct = (Delete) ctst;
		var to = ct.getTable().getFullyQualifiedName().split("\\.")[0];
    	return (pservice.isAbleTo("DELETE", to, engine.getOwner().get()));
	}
	
}
