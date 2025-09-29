package cl.telemodem.jdbcservice2.domain.statements;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.calcite.schema.Table;

import cl.telemodem.jdbcservice2.domain.core.DroolsGlobal;
import cl.telemodem.jdbcservice2.domain.core.SqlStatementHandler;
import cl.telemodem.jdbcservice2.domain.model.IndexDTO;
import cl.telemodem.jdbcservice2.domain.model.ProviderStatementDTO;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.model.StatementDTO;
import cl.telemodem.jdbcservice2.domain.types.SaveableMutableTable;

@DroolsGlobal
public class DropIndexStatement extends SqlStatementHandler{

	@Override
	protected ProviderStatementDTO parse(StatementDTO query) throws Exception {
	    String sql = query.getQuery().trim();
	    Pattern pattern = Pattern.compile("^DROP\\s+INDEX\\s+(\\w+)\\s+ON\\s+([\\w\\.]+)\\s*;?$",Pattern.CASE_INSENSITIVE);
	    Matcher matcher = pattern.matcher(sql);
	    if (!matcher.matches()) {
	        throw new IllegalArgumentException("Invalid DROP INDEX statement: " + sql);
	    }
	    String indexName = matcher.group(1);
	    String fullTableName = matcher.group(2);
	    String schema;
	    String tableName;
	    if (fullTableName.contains(".")) {
	        String[] parts = fullTableName.split("\\.");
	        schema = parts[0];
	        tableName = parts[1];
	    } else {
	        schema = engine.getOwner().get().trim().toUpperCase();
	        tableName = fullTableName;
	    }
	    ProviderStatementDTO dto = new ProviderStatementDTO();
	    dto.setIndexName(indexName);
	    dto.setSchema(schema);
	    dto.setTableName(tableName); // asegúrate de tener setTableName() en tu DTO
	    return dto;
	}

	@Override
	protected void run(StatementDTO query, ProviderStatementDTO statementDTO, QueryContextDTO context)
			throws Exception {
		var schema = engine.getAllSchemas().get(statementDTO.getSchema().toUpperCase());
        if(schema.getLastReadOffset()	<= query.getOffset()) {        
	        if(schema.getTableMap().containsKey(statementDTO.getTableName().toUpperCase().trim())) {
	        	var table = (SaveableMutableTable) schema.getTableMap().get(statementDTO.getTableName().toUpperCase().trim());
	        	var colsIndices = new ArrayList<>(table.getBox().keySet());
	        	for (Iterator<String> iterator = colsIndices.iterator(); iterator.hasNext();) {
					 String colname =  iterator.next();
					 var index = table.getBox().get(colname);
					 for (Iterator<IndexDTO> iterator2 = table.getIndexesList().iterator(); iterator2.hasNext();) {
						var dto = iterator2.next();
						if(dto.getKey().equals(index.getName())) {
							iterator2.remove();
							break;
						}
					 }
					 if(index.getName().equals(statementDTO.getIndexName())) {
						 table.getBox().remove(colname);
						 break;
					 }
				}
	        	
	        	schema.getTableMap().put(statementDTO.getTableName().toUpperCase().trim(), (Table) table);
				schema.setLastReadOffset(query.getOffset());
				engine.getAllSchemas().put(statementDTO.getSchema().toUpperCase(), schema);
	        } else {
	        	throw new IllegalArgumentException("tabla not exists");
	        }
        }
	}

	@Override
	public Boolean isAbleTo(QueryContextDTO query) throws Exception {
		StatementDTO dto = modelMapper.map(query, StatementDTO.class);
		var rsp = this.parse(dto);
		return (pservice.isAbleTo("DROP", rsp.getSchema().trim().toUpperCase(),  query.getOwner().toUpperCase().trim()));
	}

}
