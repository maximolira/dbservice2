package cl.telemodem.jdbcservice2.domain.statements;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.beans.factory.annotation.Autowired;
import cl.telemodem.jdbcservice2.domain.core.DroolsGlobal;
import cl.telemodem.jdbcservice2.domain.core.SqlStatementHandler;
import cl.telemodem.jdbcservice2.domain.model.ProviderStatementDTO;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.services.ProfileService;
import cl.telemodem.jdbcservice2.domain.types.MutableTable;
import cl.telemodem.jdbcservice2.infraestructure.output.tables.CollectionMutableTable;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.create.table.ColumnDefinition;
import net.sf.jsqlparser.statement.create.table.CreateTable;

@DroolsGlobal
public class CreateTableStatement extends SqlStatementHandler {

	@Autowired
	private EngineService engine;
	
	@Autowired
	private ProfileService pservice;
	
	
	@Override
	protected ProviderStatementDTO parse(QueryContextDTO query) throws JSQLParserException {
		
			ProviderStatementDTO returnable = new ProviderStatementDTO();
			net.sf.jsqlparser.statement.Statement statement = CCJSqlParserUtil.parse(query.getQuery());
	        returnable.setParsedStatement(statement);
			CreateTable insert = (CreateTable) statement;
	        Map<String, SqlTypeName> columnSchema = new HashMap<>();
	        var defs = insert.getColumnDefinitions();
	        Integer propagate = 0;
	        if(defs != null) {
	        	propagate = 1;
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
	        returnable.getOptions().put("propagate", propagate);
	        return returnable;
	}

	@Override
	protected void run(QueryContextDTO query, ProviderStatementDTO statementDTO) {
		CreateTable create = (CreateTable) statementDTO.getParsedStatement();
		String tablename = create.getTable().getFullyQualifiedName().split("\\.")[1];
        String owner1 = create.getTable().getFullyQualifiedName().split("\\.")[0];
        var schema = engine.getAllSchemas().get(owner1.toUpperCase());
        if(!schema.getTableMap().containsKey(tablename.toUpperCase().trim())) {
        	var list = create.getTableOptionsStrings();	
        	if(list == null) {
        		schema.getTableMap().put(tablename, new CollectionMutableTable(engine.getOwner().get(),tablename.trim().toUpperCase(),statementDTO.getColumnSchema()));
            } else {
            	Map<String, String> optionsMap = parseOptionsList(list);
             	String typet = optionsMap.get("TYPE").toUpperCase();
             	schema.getTableMap().put(tablename.trim().toUpperCase(), this.createTable(typet, statementDTO));
            }
        	engine.getAllSchemas().put(owner1.toUpperCase(), schema);
        } else {
        	throw new IllegalArgumentException("table already exists!");
        }	
    }

	private MutableTable createTable(String type,ProviderStatementDTO statementDTO) {
		CreateTable create = (CreateTable) statementDTO.getParsedStatement();
		String tablename = create.getTable().getFullyQualifiedName().split("\\.")[1];
		if(type.equals("HASHMAP")) {
			return new CollectionMutableTable(engine.getOwner().get(),tablename,statementDTO.getColumnSchema());	
		}
		return null;
	}
	
	@Override
	protected Boolean isAbleTo(QueryContextDTO query) throws JSQLParserException {
        net.sf.jsqlparser.statement.Statement ctst = CCJSqlParserUtil.parse(query.getQuery());
    	CreateTable ct = (CreateTable) ctst;
    	var to = ct.getTable().getFullyQualifiedName().split("\\.")[0];
        return (pservice.isAbleTo("CREATE", to, engine.getOwner().get()));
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
