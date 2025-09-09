package cl.telemodem.jdbcservice2.domain.statements;

import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.calcite.sql.type.SqlTypeName;

import cl.telemodem.jdbcservice2.application.output.DataProviderOutputPort;
import cl.telemodem.jdbcservice2.domain.core.DroolsGlobal;
import cl.telemodem.jdbcservice2.domain.core.SerializableProtoRowType;
import cl.telemodem.jdbcservice2.domain.core.SqlStatementHandler;
import cl.telemodem.jdbcservice2.domain.index.Index;
import cl.telemodem.jdbcservice2.domain.index.bplustree.BPlusTree;
import cl.telemodem.jdbcservice2.domain.index.clustered.ClusteredColumnIndexLazy;
import cl.telemodem.jdbcservice2.domain.model.IndexDTO;
import cl.telemodem.jdbcservice2.domain.model.ProviderStatementDTO;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.model.StatementDTO;
import cl.telemodem.jdbcservice2.domain.types.MutableTable;
import cl.telemodem.jdbcservice2.domain.types.SaveableMutableTable;
import cl.telemodem.jdbcservice2.infraestructure.output.providers.BinDataProvider;
import cl.telemodem.jdbcservice2.infraestructure.output.providers.ColumnarDataProvider;
import cl.telemodem.jdbcservice2.infraestructure.output.providers.HashMapDataProvider;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.create.table.ColumnDefinition;
import net.sf.jsqlparser.statement.create.table.CreateTable;

@DroolsGlobal
public class CreateTableStatement extends SqlStatementHandler {

    @Override
    protected ProviderStatementDTO parse(StatementDTO query) throws JSQLParserException {
        ProviderStatementDTO returnable = new ProviderStatementDTO();
        var statement = CCJSqlParserUtil.parse(query.getQuery());
        returnable.setParsedStatement(statement);

        CreateTable create = (CreateTable) statement;
        Map<String, SqlTypeName> columnSchema = new LinkedHashMap<>();
        var defs = create.getColumnDefinitions();

        if (defs != null) {
            for (ColumnDefinition columnDefinition : defs) {
                String datatype = columnDefinition.getColDataType().getDataType();
                if (datatype.contains("(")) {
                    datatype = datatype.substring(0, datatype.indexOf("(")).trim();
                }
                String name = columnDefinition.getColumnName();
                columnSchema.put(name, mapSqlTypeToCalciteType(datatype.toUpperCase()));
            }
            columnSchema.put("MVCC_VALID_TO", SqlTypeName.DECIMAL);
            columnSchema.put("MVCC_VALID_FROM", SqlTypeName.DECIMAL);
            columnSchema.put("MVCC_ROW_ID", SqlTypeName.VARCHAR);
            columnSchema.put("PARTITION", SqlTypeName.INTEGER);
        }

        String tablename = create.getTable().getFullyQualifiedName().split("\\.")[1].toUpperCase();
        String owner = create.getTable().getFullyQualifiedName().split("\\.")[0].toUpperCase();

        returnable.setTable(tablename);
        returnable.setSchema(owner);
        returnable.setColumnSchema(columnSchema);
        returnable.setOptions(create.getTableOptionsStrings());

        return returnable;
    }

    @Override
    protected void run(StatementDTO query, ProviderStatementDTO statementDTO, QueryContextDTO context) {
        var schema = engine.getAllSchemas().get(statementDTO.getSchema());

        if (schema.getLastReadOffset() > query.getOffset()) return;

        String tableName = statementDTO.getTable();
        SaveableMutableTable table;

        if (!schema.getTableMap().containsKey(tableName)) {
            table = createTableWithAllPartitions(statementDTO);
            schema.getTableMap().put(tableName, table);
            schema.setLastReadOffset(query.getOffset());
            engine.getAllSchemas().put(statementDTO.getSchema(), schema);
            return;
        }

        table = (SaveableMutableTable) schema.getTableMap().get(tableName);

        // Verificar si el provider de la partición ya existe
        boolean found = table.getProviders().stream()
                .anyMatch(p -> p.getPartitionId().equals(context.getPartition()));

        if (!found) {
            // Agregar provider a la partición
            DataProviderOutputPort newProvider = createProviderForPartition(statementDTO, context.getPartition());
            table.attach(newProvider);
        }

        schema.setLastReadOffset(query.getOffset());
    }

    private SaveableMutableTable createTableWithAllPartitions(ProviderStatementDTO statementDTO) {
        SaveableMutableTable table = new SaveableMutableTable();
        table.setOwner1(statementDTO.getSchema());
        table.setTablename(statementDTO.getTable());
        table.setColumnSchema(statementDTO.getColumnSchema());
        table.setProtoRowType(new SerializableProtoRowType(statementDTO.getColumnSchema()));

        // Crear provider para todas las particiones
        int numPartitions = engine.getPartitions();
        for (int partitionId = 0; partitionId < numPartitions; partitionId++) {
            DataProviderOutputPort provider = createProviderForPartition(statementDTO, partitionId);
            table.attach(provider);
        }

        // Crear índices si hay
        Map<String, String> optionsMap = parseOptionsList(statementDTO.getOptions());
        createIndexes(optionsMap, table, optionsMap.getOrDefault("TYPE", "BIN"));

        return table;
    }

    private DataProviderOutputPort createProviderForPartition(ProviderStatementDTO statementDTO, int partition) {
        Map<String, String> optionsMap = parseOptionsList(statementDTO.getOptions());
        String type = optionsMap.getOrDefault("TYPE", "BIN").toUpperCase();

        return switch (type) {
            case "HASHMAP" -> new HashMapDataProvider();
            case "COLUMNS" -> new ColumnarDataProvider();
            case "BIN" -> new BinDataProvider(statementDTO.getTable(), statementDTO.getSchema(), partition);
            default -> new BinDataProvider(statementDTO.getTable(), statementDTO.getSchema(), partition);
        };
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private void createIndexes(Map<String, String> optionsMap, SaveableMutableTable table, String tableType) {
    	Index indexAlgoRowId = (tableType.equals("HASHMAP") || tableType.equals("BIN"))
                ? new BPlusTree<>()
                : new ClusteredColumnIndexLazy();

    	indexAlgoRowId.setName("MVCC_ROW_ID_INDEX");
        IndexDTO indexdtoRowId = new IndexDTO();
        indexdtoRowId.setKey("MVCC_ROW_ID_INDEX");
        indexdtoRowId.setValue("MVCC_ROW_ID");
    	
        table.getIndexesList().add(indexdtoRowId);
        table.getBox().put("MVCC_ROW_ID", indexAlgoRowId);
        
    	if (optionsMap.containsKey("PI")) {
            String columname = optionsMap.get("PI");
            Index indexAlgo = (tableType.equals("HASHMAP") || tableType.equals("BIN"))
                    ? new BPlusTree<>()
                    : new ClusteredColumnIndexLazy();
            indexAlgo.setName("PI");
            IndexDTO indexdto = new IndexDTO();
            indexdto.setKey("PI");
            indexdto.setValue(columname);

            if (!table.getBox().containsKey(columname)) {
                table.getIndexesList().add(indexdto);
                table.getBox().put(columname, indexAlgo);
            }
        }
    }

    @Override
    public Boolean isAbleTo(QueryContextDTO query) throws JSQLParserException {
        var ctst = CCJSqlParserUtil.parse(query.getQuery());
        var ct = (CreateTable) ctst;
        String owner = ct.getTable().getFullyQualifiedName().split("\\.")[0];
        return pservice.isAbleTo("CREATE", owner, query.getOwner().toUpperCase().trim());
    }

    private Map<String, String> parseOptionsList(List<String> options) {
        Map<String, String> optionsMap = new HashMap<>();
        if (options != null && !options.isEmpty()) {
            for (int i = 0; i < options.size(); i += 3) {
                String key = options.get(i).toUpperCase();
                String value = options.get(i + 2).replace("'", "");
                optionsMap.put(key, value);
            }
        }
        return optionsMap;
    }
}
