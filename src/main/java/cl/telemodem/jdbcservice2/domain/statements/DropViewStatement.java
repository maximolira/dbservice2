package cl.telemodem.jdbcservice2.domain.statements;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import cl.telemodem.jdbcservice2.domain.core.DroolsGlobal;
import cl.telemodem.jdbcservice2.domain.core.SqlStatementHandler;
import cl.telemodem.jdbcservice2.domain.model.ProviderStatementDTO;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.model.StatementDTO;

@DroolsGlobal
public class DropViewStatement extends SqlStatementHandler {

	@Override
	protected ProviderStatementDTO parse(StatementDTO query) throws Exception {
	    String sql = query.getQuery().trim();
	    Pattern pattern = Pattern.compile("^DROP\\s+VIEW\\s+([\\w\\.]+)\\s*;?$",Pattern.CASE_INSENSITIVE);
	    Matcher matcher = pattern.matcher(sql);
	    if (!matcher.matches()) {
	        throw new IllegalArgumentException("Invalid DROP VIEW statement: " + sql);
	    }
	    String fullViewName = matcher.group(1);
	    String schema;
	    String viewName;
	    if (fullViewName.contains(".")) {
	        String[] parts = fullViewName.split("\\.");
	        schema = parts[0];
	        viewName = parts[1];
	    } else {
	        schema = engine.getOwner().get().trim().toUpperCase();
	        viewName = fullViewName;
	    }
	    ProviderStatementDTO dto = new ProviderStatementDTO();
	    dto.setViewname(viewName);
	    dto.setSchema(schema);
	    return dto;
	}


	@Override
	protected void run(StatementDTO query, ProviderStatementDTO statementDTO, QueryContextDTO context)
			throws Exception {
		var schema = engine.getAllSchemas().get(statementDTO.getSchema().toUpperCase());
        if(schema.getLastReadOffset()	<= query.getOffset()) {        
	        if(schema.getTableMap().containsKey(statementDTO.getViewname().toUpperCase().trim())) {
	        	schema.getTableMap().remove(statementDTO.getViewname().toUpperCase().trim());
        		schema.setLastReadOffset(query.getOffset());
        		engine.getAllSchemas().put(statementDTO.getSchema().toUpperCase(), schema);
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
