package cl.telemodem.jdbcservice2.domain.statements;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.HashMap;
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
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.update.Update;
import net.sf.jsqlparser.statement.update.UpdateSet;

@DroolsGlobal
public class UpdateStatement extends SqlStatementHandler {

    @Override
    protected ProviderStatementDTO parse(StatementDTO query) throws Exception {
        ProviderStatementDTO dto = new ProviderStatementDTO();
        Update update = (Update) CCJSqlParserUtil.parse(query.getQuery());
        String[] parts = update.getTable().getFullyQualifiedName().split("\\.", 2);
        String schema = parts.length > 1 ? parts[0] : engine.getOwner().get().trim().toUpperCase();
        var schemaobj = engine.getAllSchemas().get(schema.trim().toUpperCase());
        var columns = metadata.getColumns(schemaobj);
        List<Object[]> columnsAll = columns.stream()
                .filter(ele -> ele[1].toString().equalsIgnoreCase(update.getTable().getName()))
                .collect(Collectors.toList());
        Map<String, Object> rowMap = new HashMap<>();
        List<String> updatedColumns = new ArrayList<>();
        for (UpdateSet updateSet : update.getUpdateSets()) {
            for (int i = 0; i < updateSet.getColumns().size(); i++) {
                String columnName = updateSet.getColumns().get(i).getColumnName().toUpperCase();
                Expression valueExpr = updateSet.getValue(i);
                String sqlType = columnsAll.stream()
                        .filter(c -> c[3].toString().equalsIgnoreCase(columnName))
                        .findFirst()
                        .orElseThrow(() -> new IllegalArgumentException("Columna no encontrada: " + columnName))[2]
                        .toString();
                String valueStr = "";
                if(valueExpr.toString().startsWith("'") && valueExpr.toString().endsWith("'")) {
                	valueStr = valueExpr.toString().substring(1,valueExpr.toString().length()-1);
                } else {
                	valueStr = valueExpr.toString();
                }
                Object convertedValue = convertValue(valueStr, sqlType);
                rowMap.put(columnName, convertedValue);
                if (!updatedColumns.contains(columnName)) {
                    updatedColumns.add(columnName);
                }
            }
        }
        Multimap<Condition.Operator,Condition> conditions = ArrayListMultimap.create();
        if (update.getWhere() != null) {
	        extractConditions(update.getWhere(), columnsAll, conditions);
        }

        dto.setTable(update.getTable().getName().trim().toUpperCase());
        dto.setSchema(schema.trim().toUpperCase());
        dto.setRowsToUpdate(List.of (rowMap));     // mapa con SET + pares del WHERE
        dto.setConditions(conditions);
        return dto;
    }

    
    @Override
    protected void run(StatementDTO query, ProviderStatementDTO statementDTO,QueryContextDTO context) {
        JdbcSchema schema = engine.getAllSchemas().get(statementDTO.getSchema());
        var table = (MutableTable) schema.getTableMap().get(statementDTO.getTable());
        table.getCache().clear();
        Integer affectedRows = table.update(statementDTO.getConditions(),statementDTO.getRowsToUpdate());
        schema.getTableMap().put(statementDTO.getTable(), table);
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
        Update ct = (Update) CCJSqlParserUtil.parse(query.getQuery());
        if(ct.getTable().getFullyQualifiedName().contains(".")) {
        	var to = ct.getTable().getFullyQualifiedName().split("\\.")[0];
            return (pservice.isAbleTo("UPDATE", to,  query.getOwner().toUpperCase().trim()));	
        } else {
            return (pservice.isAbleTo("UPDATE", query.getOwner().toUpperCase().trim(),  query.getOwner().toUpperCase().trim()));
        }
    }
}
