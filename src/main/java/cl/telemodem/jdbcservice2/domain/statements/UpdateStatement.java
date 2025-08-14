package cl.telemodem.jdbcservice2.domain.statements;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.function.Function;
import java.util.HashMap;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;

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
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.operators.conditional.AndExpression;
import net.sf.jsqlparser.expression.operators.relational.EqualsTo;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.update.Update;
import net.sf.jsqlparser.statement.update.UpdateSet;

@DroolsGlobal
public class UpdateStatement extends SqlStatementHandler {

    @Autowired
    private EngineService engine;

    @Autowired
    private ProfileService pservice;

    @Autowired
    private MetadataService metadata;

    @Override
    protected ProviderStatementDTO parse(QueryContextDTO query) throws Exception {
        ProviderStatementDTO dto = new ProviderStatementDTO();
        Update update = (Update) CCJSqlParserUtil.parse(query.getQuery());

        String[] parts = update.getTable().getFullyQualifiedName().split("\\.", 2);
        String schema = parts.length > 1 ? parts[0] : null;

        // Columnas (catálogo) de la tabla objetivo
        var columns = metadata.getAllColumns(engine.getAllSchemas());
        List<Object[]> columnsAll = columns.stream()
                .filter(ele -> ele[1].toString().equalsIgnoreCase(update.getTable().getName()))
                .collect(Collectors.toList());

        // --- SET: columnas y valores a actualizar ---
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

                Object convertedValue = convertValue(valueExpr.toString(), sqlType);
                rowMap.put(columnName, convertedValue);
                if (!updatedColumns.contains(columnName)) {
                    updatedColumns.add(columnName);
                }
            }
        }

        // --- WHERE: columnas y valores usados para filtrar ---
        List<String> findedColumns = new ArrayList<>();
        if (update.getWhere() != null) {
            extractWhereToRowMap(update.getWhere(), columnsAll, rowMap, findedColumns);
        }

        // Armado del DTO
        List<Map<String, Object>> updateRows = new ArrayList<>();
        updateRows.add(rowMap);

        dto.setTable(update.getTable().getName().trim().toUpperCase());
        dto.setSchema(schema != null ? schema.trim().toUpperCase() : null);
        dto.setRowsToUpdate(updateRows);     // mapa con SET + pares del WHERE
        dto.setFindedColumns(findedColumns); // solo nombres de columnas del WHERE
        dto.setUpdatedColumns(updatedColumns); // <-- necesitas este campo en el DTO

        return dto;
    }

    // Soporta WHERE con igualdad y AND (col = literal) o (literal = col)
    private void extractWhereToRowMap(Expression expr,
                                      List<Object[]> columnsAll,
                                      Map<String, Object> rowMap,
                                      List<String> findedColumns) {
        if (expr instanceof AndExpression andExpr) {
            extractWhereToRowMap(andExpr.getLeftExpression(), columnsAll, rowMap, findedColumns);
            extractWhereToRowMap(andExpr.getRightExpression(), columnsAll, rowMap, findedColumns);
            return;
        }

        if (expr instanceof EqualsTo eq) {
            String leftStr = eq.getLeftExpression().toString();
            String rightStr = eq.getRightExpression().toString();

            Optional<Object[]> leftCol = columnsAll.stream()
                    .filter(c -> c[3].toString().equalsIgnoreCase(leftStr))
                    .findFirst();
            Optional<Object[]> rightCol = columnsAll.stream()
                    .filter(c -> c[3].toString().equalsIgnoreCase(rightStr))
                    .findFirst();

            if (leftCol.isPresent() && rightCol.isEmpty()) {
                String colName = leftCol.get()[3].toString().toUpperCase();
                String sqlType = leftCol.get()[2].toString();
                Object val = convertValue(rightStr, sqlType);
                rowMap.put(colName, val);
                if (!findedColumns.contains(colName)) findedColumns.add(colName);
                return;
            }

            if (rightCol.isPresent() && leftCol.isEmpty()) {
                String colName = rightCol.get()[3].toString().toUpperCase();
                String sqlType = rightCol.get()[2].toString();
                Object val = convertValue(leftStr, sqlType);
                rowMap.put(colName, val);
                if (!findedColumns.contains(colName)) findedColumns.add(colName);
                return;
            }

            throw new IllegalArgumentException(
                    "WHERE no soportado: ambos lados columnas o ambos literales (" + leftStr + " = " + rightStr + ")");
        }

        // Si necesitas LIKE/>, etc., extiéndelo aquí.
        throw new IllegalArgumentException("Solo se soporta WHERE con igualdad (y AND) en UPDATE.");
    }

    @SuppressWarnings("unchecked")
    private Object convertValue(String rawValue, String sqlTypeName) {
        return ((Function<String, Object>) engine.supportedDataTypes().stream()
                .filter(t -> t.get("name").toString().equalsIgnoreCase(sqlTypeName))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Tipo no soportado: " + sqlTypeName))
                .get("converter"))
                .apply(rawValue);
    }

    @Override
    protected void run(QueryContextDTO query, ProviderStatementDTO statementDTO) {
        JdbcSchema schema = engine.getAllSchemas().get(statementDTO.getSchema());
        var table = (MutableTable) schema.getTableMap().get(statementDTO.getTable());

        // ¡OJO! Aquí usamos solo las columnas del SET para actualizar,
        // y las columnas del WHERE para filtrar.
        table.update(
            statementDTO.getRowsToUpdate(),                  // mapa con SET + WHERE values
            statementDTO.getUpdatedColumns(),                // solo columnas del SET
            statementDTO.getFindedColumns()                  // columnas usadas en WHERE
        );

        schema.getTableMap().put(statementDTO.getTable(), table);
        engine.getAllSchemas().put(statementDTO.getSchema(), schema);
    }

    @Override
    protected Boolean isAbleTo(QueryContextDTO query) throws JSQLParserException {
        Update ct = (Update) CCJSqlParserUtil.parse(query.getQuery());
        var to = ct.getTable().getFullyQualifiedName().split("\\.")[0];
        return (pservice.isAbleTo("UPDATE", to, engine.getOwner().get()));
    }
}
