package cl.telemodem.jdbcservice2.domain.statements;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.calcite.sql.type.SqlTypeName;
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
			net.sf.jsqlparser.statement.Statement statement = CCJSqlParserUtil.parse(query.getQuery());
	        returnable.setParsedStatement(statement);
			CreateTable create = (CreateTable) statement;
	        Map<String, SqlTypeName> columnSchema = new LinkedHashMap<>();
	        var defs = create.getColumnDefinitions();
	        var list = create.getTableOptionsStrings();
	        if(defs != null) {
	        	for (ColumnDefinition columnDefinition : defs) {
	                String datatype = columnDefinition.getColDataType().getDataType();
	                if (datatype.contains("(")) {
	                    datatype = datatype.substring(0, datatype.indexOf("(")).trim();
	                }
	                String name = columnDefinition.getColumnName();
	                var datatypeObj = this.mapSqlTypeToCalciteType(datatype.toUpperCase());
	                columnSchema.put(name, datatypeObj);
	            }	
	        	columnSchema.put("MVCC_VALID_TO", SqlTypeName.DECIMAL);
	            columnSchema.put("MVCC_VALID_FROM", SqlTypeName.DECIMAL);
	            columnSchema.put("MVCC_ROW_ID", SqlTypeName.VARCHAR);
	        } 
	        String tablename = create.getTable().getFullyQualifiedName().split("\\.")[1];
	        String owner1 = create.getTable().getFullyQualifiedName().split("\\.")[0];
	        returnable.setTable(tablename);
	        returnable.setSchema(owner1);
	        returnable.setColumnSchema(columnSchema);
	        returnable.setOptions(list);
	        return returnable;
	}

	@Override
	protected void run(StatementDTO query, ProviderStatementDTO statementDTO,QueryContextDTO context) {
        var schema = engine.getAllSchemas().get(statementDTO.getSchema().toUpperCase());
        if(schema.getLastReadOffset()	<= query.getOffset()) {        
	        if(!schema.getTableMap().containsKey(statementDTO.getTable().toUpperCase().trim())) {
	        	if(statementDTO.getOptions() == null) {
	        		var table = createDefaultTable(statementDTO, statementDTO.getTable().toUpperCase().trim(), statementDTO.getSchema().toUpperCase());
	        		schema.getTableMap().put(statementDTO.getTable().toUpperCase().trim(), table);
	            } else {
	            	Map<String, String> optionsMap = parseOptionsList(statementDTO.getOptions());
	             	String typet = optionsMap.get("TYPE").toUpperCase();
	             	schema.getTableMap().put(statementDTO.getTable().toUpperCase().trim(), this.createTable(typet, statementDTO,statementDTO.getSchema().toUpperCase(),optionsMap));
	            }
	        	schema.setLastReadOffset(query.getOffset());
	        	engine.getAllSchemas().put(statementDTO.getSchema().toUpperCase(), schema);
	        } else {
	        	throw new IllegalArgumentException("table already exists!");
	        }
        }
    }

	private SaveableMutableTable createDefaultTable(ProviderStatementDTO statementDTO, String tablename,
			String owner1) {
		var table = new SaveableMutableTable();
		table.setOwner1(owner1);
		table.setTablename(tablename.trim().toUpperCase());
		table.setColumnSchema(statementDTO.getColumnSchema());
		table.setProtoRowType(new SerializableProtoRowType(statementDTO.getColumnSchema()));
		table.attach(new BinDataProvider(tablename));
		createIndexes(new HashMap<>(),table,"BIN");
		return table;
	}

	private MutableTable createTable(String type,ProviderStatementDTO statementDTO,String owner1, Map<String, String> optionsMap) {
		CreateTable create = (CreateTable) statementDTO.getParsedStatement();
		String tablename = create.getTable().getFullyQualifiedName().split("\\.")[1];
		var table = new SaveableMutableTable();
		table.setOwner1(owner1);
		table.setTablename(tablename);
		table.setColumnSchema(statementDTO.getColumnSchema());
		table.setProtoRowType(new SerializableProtoRowType(statementDTO.getColumnSchema()));
		if(type.equals("HASHMAP")) {
			table.attach(new HashMapDataProvider());
		} else if(type.equals("BIN")) {
			table.attach(new BinDataProvider(tablename));
		} else if(type.equals("COLUMNS")) {
			table.attach(new ColumnarDataProvider());
		}
		createIndexes(optionsMap,table,type);
		return table;
	}
	
	 @SuppressWarnings({ "unchecked", "rawtypes" })
	    private void createIndexes(Map<String, String> optionsMap, SaveableMutableTable table, String tableType) {
	    	Index indexAlgoRowId = (tableType.equals("HASHMAP") || tableType.equals("BIN"))
	                ? new BPlusTree<>()
	                : new ClusteredColumnIndexLazy();

	    	indexAlgoRowId.setName("MVCC_ROW_ID_INDEX");
	    	indexAlgoRowId.setDatatype(SqlTypeName.VARCHAR);
	        IndexDTO indexdtoRowId = new IndexDTO();
	        indexdtoRowId.setKey("MVCC_ROW_ID_INDEX");
	        indexdtoRowId.setValue("MVCC_ROW_ID");
	        table.getIndexesList().add(indexdtoRowId);
	        table.getBox().put("MVCC_ROW_ID", indexAlgoRowId);
	        
	    	if (optionsMap.containsKey("PI")) {
	            String columname = optionsMap.get("PI");
	            var dtype = table.getColumnSchema().get(columname);
	            Index indexAlgo = (tableType.equals("HASHMAP") || tableType.equals("BIN"))
	                    ? new BPlusTree<>()
	                    : new ClusteredColumnIndexLazy();
	            indexAlgo.setName("PI");
	            indexAlgo.setDatatype(dtype);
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
        net.sf.jsqlparser.statement.Statement ctst = CCJSqlParserUtil.parse(query.getQuery());
    	CreateTable ct = (CreateTable) ctst;
    	var to = ct.getTable().getFullyQualifiedName().split("\\.")[0];
        return (pservice.isAbleTo("CREATE", to,  query.getOwner().toUpperCase().trim()));
    }
	
	
	private Map<String, String> parseOptionsList(List<String> options) {
	    Map<String, String> optionsMap = new HashMap<>();
	    if (options != null && !options.isEmpty()) {
	        for (int i = 0; i < options.size(); i += 3) {
	            String key = options.get(i).toUpperCase();
	            String value = options.get(i + 2).replace("'", ""); // Remover las comillas simples
	            optionsMap.put(key, value);
	        }
	    }
	    return optionsMap;
	}
}
