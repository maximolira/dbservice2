package cl.telemodem.jdbcservice2.domain.statements;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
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
			List<String> autoincrementables = new ArrayList<>();
	        Map<String, SqlTypeName> columnSchema = new LinkedHashMap<>();
	        var defs = create.getColumnDefinitions();
	        var list = create.getTableOptionsStrings();
	        if(defs != null) {
	        	for (ColumnDefinition columnDefinition : defs) {
	                String datatype = columnDefinition.getColDataType().getDataType();
	                if (datatype.contains("(")) {
	                    datatype = datatype.substring(0, datatype.indexOf("(")).trim();
	                }
	                String name = columnDefinition.getColumnName().toUpperCase().trim();
	                var datatypeObj = this.mapSqlTypeToCalciteType(datatype.toUpperCase());
	                columnSchema.put(name, datatypeObj);
	                if(isAutoincrement(datatypeObj, columnDefinition)) {
	                	autoincrementables.add(name);
	                }
	            }	
	        	columnSchema.put("MVCC_VALID_TO", SqlTypeName.DECIMAL);
	            columnSchema.put("MVCC_VALID_FROM", SqlTypeName.DECIMAL);
	            columnSchema.put("MVCC_ROW_ID", SqlTypeName.VARCHAR);
	            columnSchema.put("MVCC_SOURCE", SqlTypeName.VARCHAR);
	            columnSchema.put("MPP_PARTITION", SqlTypeName.VARCHAR);
	        } 
	        if(create.getTable().getFullyQualifiedName().contains(".")) {
	        	String tablename = create.getTable().getFullyQualifiedName().split("\\.")[1];
		        String owner1 = create.getTable().getFullyQualifiedName().split("\\.")[0];
		        returnable.setTable(tablename.toUpperCase().trim());
		        returnable.setSchema(owner1);	
	        } else {
	        	String tablename = create.getTable().getFullyQualifiedName();
		        returnable.setTable(tablename.toUpperCase().trim());
		        returnable.setSchema(engine.getOwner().get().trim().toUpperCase());
	        }
	        returnable.setColumnSchema(columnSchema);
	        returnable.setAutoincrementables(autoincrementables);
	        returnable.setOptions(list);
	        return returnable;
	}

	private Boolean isAutoincrement(SqlTypeName datatypeObj,ColumnDefinition columnDefinition) {
		 boolean autoIncrement = false;
		 if (datatypeObj == SqlTypeName.INTEGER) {
		        var specs = columnDefinition.getColumnSpecs(); // puede ser null
		        if (specs != null) {
		            for (String spec : specs) {
		                if (spec.equalsIgnoreCase("AUTO_INCREMENT") || spec.equalsIgnoreCase("IDENTITY")) {
		                    autoIncrement = true;
		                    break;
		                }
		            }
		        }
		 }
		 return autoIncrement;
	}
	
	@Override
	protected void run(StatementDTO query, ProviderStatementDTO statementDTO,QueryContextDTO context) {
        var schema = engine.getAllSchemas().get(statementDTO.getSchema().toUpperCase());
               
	    if(!schema.getTableMap().containsKey(statementDTO.getTable().toUpperCase().trim())) {
	        	if(statementDTO.getOptions() == null) {
	        		var table = createDefaultTable(statementDTO, statementDTO.getTable().toUpperCase().trim(), statementDTO.getSchema().toUpperCase());
	        		schema.getTableMap().put(statementDTO.getTable().toUpperCase().trim(), table);
	            } else {
	            	Map<String, String> optionsMap = parseOptionsList(statementDTO.getOptions());
	             	String typet = optionsMap.getOrDefault("TYPE", "BIN").toUpperCase();
	             	schema.getTableMap().put(statementDTO.getTable().toUpperCase().trim(), this.createTable(typet, statementDTO,statementDTO.getSchema().toUpperCase(),optionsMap,statementDTO.getTable().toUpperCase().trim()));
	            }
	        	schema.setLastReadOffset(query.getOffset());
	        	engine.getAllSchemas().put(statementDTO.getSchema().toUpperCase(), schema);
	        } else {
	        	throw new IllegalArgumentException("table already exists!");
	        }
        
    }

	private SaveableMutableTable createDefaultTable(ProviderStatementDTO statementDTO, String tablename,String owner1) {
		var table = new SaveableMutableTable();
		table.setOwner1(owner1);
		table.setTablename(tablename.trim().toUpperCase());
		table.setColumnSchema(statementDTO.getColumnSchema());
		table.setProtoRowType(new SerializableProtoRowType(statementDTO.getColumnSchema()));
		table.attach(new BinDataProvider(tablename));
		createIndexes(new HashMap<>(),table,"BIN");
		var autos = statementDTO.getAutoincrementables();
		for (Iterator<String> iterator = autos.iterator(); iterator.hasNext();) {
			String colname = iterator.next();
			table.getAutonumbers().put(colname, 0);
		}
		return table;
	}

	private MutableTable createTable(String type,ProviderStatementDTO statementDTO,String owner1, Map<String, String> optionsMap,String tablename) {
		var table = new SaveableMutableTable();
		table.setOwner1(owner1);
		table.setTablename(tablename.trim().toUpperCase());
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
		var autos = statementDTO.getAutoincrementables();
		for (Iterator<String> iterator = autos.iterator(); iterator.hasNext();) {
			String colname = iterator.next();
			table.getAutonumbers().put(colname, 0);
		}
		return table;
	}
	
	 @SuppressWarnings({ "unchecked", "rawtypes" })
	    
	 private void createIndex(String tableType,String name,String colname, SqlTypeName type, SaveableMutableTable table) {
		Index indexAlgoRowId = (tableType.equals("HASHMAP") || tableType.equals("BIN"))
	                ? new BPlusTree<>()
	                : new ClusteredColumnIndexLazy();
		indexAlgoRowId.setName(name);
	    indexAlgoRowId.setDatatype(type);
	    IndexDTO indexdtoRowId = new IndexDTO();
        indexdtoRowId.setKey(name);
        indexdtoRowId.setValue(colname);
        if (!table.getBox().containsKey(colname)) {
        	table.getIndexesList().add(indexdtoRowId);
        	table.getBox().put(colname, indexAlgoRowId);    
        }
	 }
	 
	 
	 private void createIndexes(Map<String, String> optionsMap, SaveableMutableTable table, String tableType) {
	    this.createIndex(tableType, "MVCC_ROW_ID_INDEX", "MVCC_ROW_ID", SqlTypeName.VARCHAR, table);
	    this.createIndex(tableType, "MVCC_SOURCE_INDEX", "MVCC_SOURCE", SqlTypeName.VARCHAR, table);
		if (optionsMap.containsKey("PI") && optionsMap.containsKey("UPI")) {
			throw new IllegalArgumentException("Cannot specify both PI and UPI on the same table.");
		}
		if (optionsMap.containsKey("PI")) {
			String columname = optionsMap.get("PI").trim().toUpperCase();
			var dtype = table.getColumnSchema().get(columname);
			if (dtype == null) {
				throw new IllegalArgumentException("PI column does not exist: " + columname);
			}
			this.createIndex(tableType, "PI", columname, dtype, table);
		} else if (optionsMap.containsKey("UPI")) {
			String columname = optionsMap.get("UPI").trim().toUpperCase();
			var dtype = table.getColumnSchema().get(columname);
			if (dtype == null) {
				throw new IllegalArgumentException("UPI column does not exist: " + columname);
			}
			this.createIndex(tableType, "UPI", columname, dtype, table);
		}
	}

	@Override
	public Boolean isAbleTo(QueryContextDTO query) throws JSQLParserException {
        net.sf.jsqlparser.statement.Statement ctst = CCJSqlParserUtil.parse(query.getQuery());
    	CreateTable ct = (CreateTable) ctst;
    	if(ct.getTable().getFullyQualifiedName().contains(".")) {
    		var to = ct.getTable().getFullyQualifiedName().split("\\.")[0];
            return (pservice.isAbleTo("CREATE", to.toUpperCase().trim(),  query.getOwner().toUpperCase().trim()));	
    	} else {
            return (pservice.isAbleTo("CREATE", query.getOwner().toUpperCase().trim(),  query.getOwner().toUpperCase().trim()));
    	}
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
