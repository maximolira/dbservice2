package cl.telemodem.jdbcservice2.domain.statements;

import java.sql.SQLException;
import java.text.SimpleDateFormat;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;

import net.sf.jsqlparser.statement.select.Values;
import cl.telemodem.jdbcservice2.application.output.ResponseOutputPort;
import cl.telemodem.jdbcservice2.domain.core.DroolsGlobal;
import cl.telemodem.jdbcservice2.domain.core.SqlStatementHandler;
import cl.telemodem.jdbcservice2.domain.model.ProviderStatementDTO;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.model.StatementDTO;
import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;
import cl.telemodem.jdbcservice2.domain.types.MutableTable;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.expression.BooleanValue;
import net.sf.jsqlparser.expression.CastExpression;
import net.sf.jsqlparser.expression.DateValue;
import net.sf.jsqlparser.expression.DoubleValue;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.Function;
import net.sf.jsqlparser.expression.LongValue;
import net.sf.jsqlparser.expression.NullValue;
import net.sf.jsqlparser.expression.StringValue;
import net.sf.jsqlparser.expression.TimestampValue;
import net.sf.jsqlparser.expression.operators.relational.ExpressionList;
import net.sf.jsqlparser.expression.operators.relational.ParenthesedExpressionList;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.statement.insert.Insert;

@DroolsGlobal
public class InsertIntoStatement extends SqlStatementHandler {

	@Autowired
	private ResponseOutputPort serializer;
	
	@Override
	protected ProviderStatementDTO parse(StatementDTO query) throws JSQLParserException, SQLException {
	    ProviderStatementDTO dto = new ProviderStatementDTO();
	    net.sf.jsqlparser.statement.Statement st = CCJSqlParserUtil.parse(query.getQuery());
	    Insert ct = (Insert) st;
	    String[] parts = ct.getTable().getFullyQualifiedName().split("\\.", 2);
	    String schema = parts.length > 1 ? parts[0] : engine.getOwner().get().trim().toUpperCase();
	    String table = parts.length > 1 ? parts[1] : parts[0];
	    dto.setSchema(schema.trim().toUpperCase());
	    dto.setTable(table.trim().toUpperCase());
	    // v5: columnas como ExpressionList<Column>
	    ExpressionList<Column> cols = ct.getColumns();
	    if (cols == null || cols.isEmpty()) {
	        throw new IllegalArgumentException("invalid insert");
	    }
	    Values vals = ct.getValues(); 
	    if (vals == null) {
	        throw new UnsupportedOperationException("Unsupported Insert-select.");
	    }
	    ExpressionList<?> exprList = vals.getExpressions(); // lista de expresiones o de filas
	    List<?> row;
	    if (!exprList.isEmpty() && exprList.get(0) instanceof ParenthesedExpressionList) {
	        // Caso VALUES (..), (..): tomar la primera tupla
	        ParenthesedExpressionList<?> tuple = (ParenthesedExpressionList<?>) exprList.get(0);
	        row = tuple; 
	    } else {
	        row = exprList;
	    }
	    Map<String, Object> valuesParsed = new LinkedHashMap<>();
	    int n = Math.min(cols.size(), row.size());
	    for (int i = 0; i < n; i++) {
	        Column c = cols.get(i);
	        Expression e = (Expression) row.get(i);
	        if(e instanceof Function || (e.toString().startsWith("BASE") || e.toString().endsWith(")") )) {
	        	String sql = "select "+e.toString();
	        	var list = engine.executeStatements(sql, engine.getOwner().get()); 
	        	var resultarr = serializer.getResultArray(list.get(0).getResultIterator(),list.get(0).getHasResultSet());
	        	var value = resultarr.get(0).get("EXPR$0");
	        	valuesParsed.put(c.getColumnName().trim().toUpperCase(), toJavaValue(toExpression(value.toString())));
	        } else {
	        	valuesParsed.put(c.getColumnName().trim().toUpperCase(), toJavaValue(e));	
	        }
	        
	    }
	    dto.setValues(valuesParsed);
	    return dto;
	}

	private Expression toExpression(String input) {
	    if (input == null) {
	        return new NullValue();
	    }

	    // Boolean
	    if ("true".equalsIgnoreCase(input) || "false".equalsIgnoreCase(input)) {
	        return new BooleanValue(input);
	    }

	    // Long (Integer)
	    try {
	        long l = Long.parseLong(input);
	        return new LongValue(l);
	    } catch (NumberFormatException ignore) {}

	    // Double
	    try {
	        double d = Double.parseDouble(input);
	        return new DoubleValue(Double.toString(d));
	    } catch (NumberFormatException ignore) {}

	    // Date (formato yyyy-MM-dd)
	    if(!input.trim().contains(" ")) {
	    	try {
		        new SimpleDateFormat("yyyy-MM-dd").parse(input);
		        return new DateValue("'" + input + "'");
		    } catch (java.text.ParseException ignore) {}	
	    }
	    

	    // Timestamp (formato yyyy-MM-dd HH:mm:ss)
	    try {
	        new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").parse(input);
	        return new TimestampValue("'" + input + "'");
	    } catch ( java.text.ParseException ignore) {}

	    // Default: String literal
	    return new StringValue("'" + input + "'");
	}


	private Object toJavaValue(Object e) throws JSQLParserException {
		//falta mapear aqui los numeros con signo "SignedExpression"
	    if (e instanceof net.sf.jsqlparser.expression.NullValue) return null;
	    if (e instanceof net.sf.jsqlparser.expression.JdbcParameter) return "?";
	    if (e instanceof CastExpression) {
	    	CastExpression cast1 = (CastExpression) e;
	        String targetType1 = cast1.getColDataType().toString();   // ej: DATE
	        String literal = cast1.getLeftExpression().toString().replace("'", "");   // ej: '2025-01-01'
	        if(targetType1.equals("DATE")) {
	        	var dateObj = java.sql.Date.valueOf(literal);
	        	Long days = dateObj.toLocalDate().toEpochDay();
	        	return days.intValue();
	        } else if(targetType1.equals("TIMESTAMP")) {
	        	LocalDateTime ldt = LocalDateTime.parse(literal, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
	            Instant instant = ldt.toInstant(ZoneOffset.UTC); // forzar UTC
	            return Long.valueOf(instant.toEpochMilli());
	        } else {
	        	throw new RuntimeException("unsupported cast");
	        }
	    }
	    if (e instanceof net.sf.jsqlparser.expression.SignedExpression) {
	        var signed = (net.sf.jsqlparser.expression.SignedExpression) e;
	        Object innerValue = toJavaValue(signed.getExpression());
	        if (innerValue instanceof Number) {
	            Number num = (Number) innerValue;
	            return signed.getSign() == '-' ? -num.doubleValue() : num.doubleValue();
	        }
	        return (signed.getSign() == '-') ? ("-" + innerValue) : innerValue;
	    }
	    for (Map<String, Object> typeDef : engine.supportedDataTypes()) {
	        Class<?> exprClass = (Class<?>) typeDef.get("expressionClass");
	        if (exprClass.isInstance(e)) {
	            try {
	                return exprClass.getMethod("getValue").invoke(e);
	            } catch (Exception ex) {
	                return e.toString();
	            }
	        }
	    }
	    throw new JSQLParserException("column not found");
	}

	@Override
	protected void run(StatementDTO query, ProviderStatementDTO statementDTO,QueryContextDTO context) {
		JdbcSchema schema = engine.getAllSchemas().get(statementDTO.getSchema());
		var table = (MutableTable) schema.getTableMap().get(statementDTO.getTable());
		table.getCache().clear();
		var row = statementDTO.getValues();
		try {
			var newvalues = table.insert(List.of(row));
			context.setAutonumbers(newvalues);
			schema.getTableMap().put(statementDTO.getTable(), table);
			schema.setLastReadOffset(query.getOffset());
			engine.getAllSchemas().put(statementDTO.getSchema(), schema);	
		} catch (Exception e) {
			context.setHasError(true);
			context.setException(e);
		}
	}

	@Override
	public Boolean isAbleTo(QueryContextDTO query) throws JSQLParserException {
		net.sf.jsqlparser.statement.Statement ctst = CCJSqlParserUtil.parse(query.getQuery());
		Insert ins = (Insert) ctst;
		if(ins.getTable().getFullyQualifiedName().contains(".")) {
			var to = ins.getTable().getFullyQualifiedName().split("\\.")[0];
	    	return (pservice.isAbleTo("INSERT", to, query.getOwner().toUpperCase().trim()));	
		} else {
			return (pservice.isAbleTo("INSERT", query.getOwner().toUpperCase().trim(), query.getOwner().toUpperCase().trim()));
		}
	}
	

}
