package cl.telemodem.jdbcservice2.domain.core;

import java.sql.SQLException;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

import org.apache.calcite.sql.type.SqlTypeName;
import org.modelmapper.ModelMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import com.google.common.collect.Multimap;

import cl.telemodem.jdbcservice2.application.output.ResponseOutputPort;
import cl.telemodem.jdbcservice2.domain.model.ProviderStatementDTO;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.model.StatementDTO;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.services.MetadataService;
import cl.telemodem.jdbcservice2.domain.services.ProceduresService;
import cl.telemodem.jdbcservice2.domain.services.ProfileService;
import cl.telemodem.jdbcservice2.domain.services.SessionService;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;
import net.sf.jsqlparser.expression.BinaryExpression;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.operators.conditional.AndExpression;
import net.sf.jsqlparser.expression.operators.conditional.OrExpression;
import net.sf.jsqlparser.expression.operators.relational.ExpressionList;
import net.sf.jsqlparser.expression.operators.relational.InExpression;
import net.sf.jsqlparser.statement.select.Select;

@Component
public abstract class SqlStatementHandler {
	
	@Autowired
	protected EngineService engine;
	
	@Autowired
	protected ProfileService pservice;
	
	@Autowired 
	protected MetadataService metadata;
	
	@Autowired
	protected SessionService session;
	
	@Autowired
	protected ProceduresService procedures;
	
	@Autowired
	protected ResponseOutputPort responser;
	
	protected ModelMapper modelMapper = new ModelMapper();
    protected abstract ProviderStatementDTO parse(StatementDTO query) throws Exception;
    protected abstract void run(StatementDTO query, ProviderStatementDTO statementDTO,QueryContextDTO context) throws Exception;
    public abstract Boolean isAbleTo(QueryContextDTO query) throws Exception;
    
    public void execute(QueryContextDTO query,Long offset) {
        try {
        	StatementDTO dto = modelMapper.map(query, StatementDTO.class);
        	dto.setOffset(offset);
        	var statementDTO = this.parse(dto);
            this.run(dto,statementDTO,query);	
            CompletableFuture<QueryContextDTO> futurewal = engine.getPending().get(query.getQueryId()+"toWAL");
	        if(futurewal != null) {
	        	if(!futurewal.isDone()) {
	        		futurewal.complete(query);	
	        	}
	        }
		} catch (Exception e) {
			query.setHasError(true);
			query.setException(e);
		}
    	
    }
    protected SqlTypeName mapSqlTypeToCalciteType(String sqlType) {
        ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
        EngineService engine = appCtx.getBean("engineService", EngineService.class);
        return engine.supportedDataTypes().stream()
            .filter(i -> sqlType.trim().equalsIgnoreCase((String) i.get("name")))
            .findFirst()
            .map(i -> {
                String typeName = (String) i.get("name");
                return SqlTypeName.valueOf(typeName);
            })
            .orElseThrow(() -> new IllegalArgumentException("Unsupported SQL type: " + sqlType));
    }
    
    @SuppressWarnings("unchecked")
	protected Object convertValue(String rawValue, String sqlTypeName) {
	    return ( (Function<String, Object>) engine.supportedDataTypes().stream()
	        .filter(t -> t.get("name").toString().equalsIgnoreCase(sqlTypeName))
	        .findFirst()
	        .orElseThrow(() -> new IllegalArgumentException("Tipo no soportado: " + sqlTypeName))
	        .get("converter") )
	        .apply(rawValue);
	}
    
    @SuppressWarnings("deprecation")
	protected void extractConditions(Expression expr, List<Object[]> columnsAll, Multimap<Condition.Operator,Condition> conditions) throws SQLException {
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
	            var list1 = engine.executeStatements(subquery, engine.getOwner().get());
	            if(!list1.isEmpty()) {
	            	var resucontext = list1.get(0);
		            var list = responser.getResultArray(resucontext.getResultIterator(),resucontext.getHasResultSet());
		            for (Iterator<Map<String, Object>> iterator = list.iterator(); iterator.hasNext();) {
						Map<String, Object> map = iterator.next();
						String subCol = map.keySet().iterator().next();
					    Object value = map.get(subCol);
					    conditions.put(Condition.Operator.OR,new Condition(columnName, Condition.Operator.EQ, value));
					}	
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
}
