package cl.telemodem.jdbcservice2.domain.statements;

import java.sql.SQLException;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.Multimap;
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
import net.sf.jsqlparser.expression.operators.conditional.AndExpression;
import net.sf.jsqlparser.expression.operators.conditional.OrExpression;
import net.sf.jsqlparser.expression.operators.relational.ExpressionList;
import net.sf.jsqlparser.expression.operators.relational.InExpression;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.delete.Delete;
import net.sf.jsqlparser.statement.select.Select;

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
	    Multimap<Condition.Operator,Condition> conditions = ArrayListMultimap.create();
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

	@SuppressWarnings("deprecation")
	private void extractConditions(Expression expr, List<Object[]> columnsAll, Multimap<Condition.Operator,Condition> conditions) throws SQLException {
	    // Manejo de IN
	    if (expr instanceof InExpression inExpr) {
	        String columnName = inExpr.getLeftExpression().toString().toUpperCase();
	        var rightExpr = inExpr.getRightExpression();
	        // Lista de valores IN (...)
	        if (rightExpr instanceof ExpressionList exprList) {
	            for (Object obj : exprList.getExpressions()) {
	                Expression e = (Expression) obj;  // cast explícito
	                columnsAll.stream()
	                    .filter(col -> col[3].toString().equalsIgnoreCase(columnName))
	                    .findFirst()
	                    .ifPresent(col -> {
	                        Object value = convertValue(e.toString(), col[2].toString());
	                        conditions.put(Condition.Operator.OR,new Condition(col[3].toString(), Condition.Operator.EQ, value));
	                    });
	            }
	        } 
	        // Subconsulta IN (SELECT ...)
	        else if (rightExpr instanceof Select select) {
	            String subquery = select.toString();
	            subquery = subquery.substring(1, subquery.length() - 1).trim();
	            var resucontext = engine.executeStatements(subquery, engine.getOwner().get());
	            var list = resucontext.getResultArray();
	            for (Iterator<Map<String, Object>> iterator = list.iterator(); iterator.hasNext();) {
					Map<String, Object> map = iterator.next();
					String subCol = map.keySet().iterator().next();
				    Object value = map.get(subCol);
				    conditions.put(Condition.Operator.OR,new Condition(columnName, Condition.Operator.EQ, value));
				}
	        }
	    }

	    // AND recursivo
	    else if (expr instanceof AndExpression andExpr) {
	        extractConditions(andExpr.getLeftExpression(), columnsAll, conditions);
	        extractConditions(andExpr.getRightExpression(), columnsAll, conditions);
	    }

	    // OR recursivo
	    else if (expr instanceof OrExpression orExpr) {
	        extractConditions(orExpr.getLeftExpression(), columnsAll, conditions);
	        extractConditions(orExpr.getRightExpression(), columnsAll, conditions);
	    }

	    // Expresiones binarias normales (=, <>, >, <, etc.)
	    else if (expr instanceof BinaryExpression binExpr) {
	        String left = binExpr.getLeftExpression().toString();
	        String right = binExpr.getRightExpression().toString();
	        String operatorStr = binExpr.getStringExpression().trim().toUpperCase();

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

	        // Columna a la izquierda
	        columnsAll.stream()
	            .filter(col -> col[3].toString().equalsIgnoreCase(left))
	            .findFirst()
	            .ifPresent(col -> {
	                Object value = convertValue(right, col[2].toString());
	                conditions.put(Condition.Operator.AND ,new Condition(col[3].toString(), operator, value));
	            });

	        // Columna a la derecha
	        columnsAll.stream()
	            .filter(col -> col[3].toString().equalsIgnoreCase(right))
	            .findFirst()
	            .ifPresent(col -> {
	                Object value = convertValue(left, col[2].toString());
	                conditions.put(Condition.Operator.AND ,new Condition(col[3].toString(), operator, value));
	            });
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
