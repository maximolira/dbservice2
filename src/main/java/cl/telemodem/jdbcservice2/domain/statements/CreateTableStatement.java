package cl.telemodem.jdbcservice2.domain.statements;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.calcite.sql.type.SqlTypeName;
import cl.telemodem.jdbcservice2.domain.core.DroolsGlobal;
import cl.telemodem.jdbcservice2.domain.core.SerializableProtoRowType;
import cl.telemodem.jdbcservice2.domain.core.SqlStatementHandler;
import cl.telemodem.jdbcservice2.domain.model.ProviderStatementDTO;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.model.StatementDTO;
import cl.telemodem.jdbcservice2.domain.types.MutableTable;
import cl.telemodem.jdbcservice2.domain.types.SaveableMutableTable;
import cl.telemodem.jdbcservice2.infraestructure.output.providers.BinDataProvider;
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
			CreateTable insert = (CreateTable) statement;
	        Map<String, SqlTypeName> columnSchema = new HashMap<>();
	        var defs = insert.getColumnDefinitions();
	        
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
	        } 
	        returnable.setColumnSchema(columnSchema);
	        returnable.getOptions();
	        return returnable;
	}

	@Override
	protected void run(StatementDTO query, ProviderStatementDTO statementDTO) {
		CreateTable create = (CreateTable) statementDTO.getParsedStatement();
		String tablename = create.getTable().getFullyQualifiedName().split("\\.")[1];
        String owner1 = create.getTable().getFullyQualifiedName().split("\\.")[0];
        var schema = engine.getAllSchemas().get(owner1.toUpperCase());
        if(schema.getLastReadOffset()	< query.getOffset()) {        
	        if(!schema.getTableMap().containsKey(tablename.toUpperCase().trim())) {
	        	var list = create.getTableOptionsStrings();	
	        	if(list == null) {
	        		var table = createDefaultTable(statementDTO, tablename, owner1);
	        		schema.getTableMap().put(tablename, table);
	            } else {
	            	Map<String, String> optionsMap = parseOptionsList(list);
	             	String typet = optionsMap.get("TYPE").toUpperCase();
	             	schema.getTableMap().put(tablename.trim().toUpperCase(), this.createTable(typet, statementDTO,owner1));
	            }
	        	schema.setLastReadOffset(query.getOffset());
	        	engine.getAllSchemas().put(owner1.toUpperCase(), schema);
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
		return table;
	}

	private MutableTable createTable(String type,ProviderStatementDTO statementDTO,String owner1) {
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
		}
		return table;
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
