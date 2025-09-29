package cl.telemodem.jdbcservice2.domain.statements;

import java.util.HashMap;
import java.util.Map;
import cl.telemodem.jdbcservice2.domain.core.DroolsGlobal;
import cl.telemodem.jdbcservice2.domain.core.QueryResultIterator;
import cl.telemodem.jdbcservice2.domain.core.SqlStatementHandler;
import cl.telemodem.jdbcservice2.domain.model.ProviderStatementDTO;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.model.StatementDTO;

@DroolsGlobal
public class CallStatement extends SqlStatementHandler {

	@Override
	protected ProviderStatementDTO parse(StatementDTO query) throws Exception {
	    String sqlQuery = query.getQuery().trim();
	    if (!sqlQuery.toUpperCase().startsWith("CALL") && !sqlQuery.toUpperCase().startsWith("EXECUTE")) {
	        throw new IllegalArgumentException("Query must start with CALL or EXECUTE");
	    }
	    String body = sqlQuery.substring(sqlQuery.indexOf(" ")).trim(); // quitamos CALL
	    int parenIndex = body.indexOf("(");
	    if (parenIndex == -1 || !body.endsWith(")")) {
	        throw new IllegalArgumentException("Invalid CALL statement format");
	    }
	    // Parte antes del paréntesis → esquema y procedimiento
	    String schemaAndProc = body.substring(0, parenIndex).trim();
	    
	    String[] schemaSplit = schemaAndProc.split("\\.");
	    String schema = null;
	    String procName;

	    if (schemaSplit.length == 2) {
	        schema = schemaSplit[0].trim();
	        procName = schemaSplit[1].trim();
	    } else {
	        procName = schemaAndProc.trim();
	        schema = engine.getOwner().get().trim().toUpperCase();
	    }
	    // Parte dentro del paréntesis → parámetros
	    String paramsSection = body.substring(parenIndex + 1, body.length() - 1).trim();
	    Map<String, String> parameters = new HashMap<>();
	    if (!paramsSection.isEmpty()) {
	        // Split por comas considerando que pueden venir con espacios
	        String[] rawParams = paramsSection.split(",");
	        for (int i = 0; i < rawParams.length; i++) {
	            String raw = rawParams[i].trim();
	            // Quitamos comillas simples si las hay
	            if (raw.startsWith("'") && raw.endsWith("'") && raw.length() >= 2) {
	                raw = raw.substring(1, raw.length() - 1);
	            }
	            parameters.put("parametro" + (i + 1), raw);
	        }
	    }

	    // Construcción del DTO
	    ProviderStatementDTO dto = new ProviderStatementDTO();
	    dto.setSchema(schema);
	    dto.setProcName(procName);
	    dto.setParameters(parameters);
	    return dto;
	}

	
	@Override
	public void run(StatementDTO query, ProviderStatementDTO statementDTO,QueryContextDTO context) throws Exception {
		var schema = engine.getAllSchemas().get(statementDTO.getSchema().toUpperCase());
        QueryResultIterator returnable = procedures.execute(statementDTO.getSchema(), statementDTO.getProcName(), statementDTO.getParameters(),context.getSnapshotId(),query.getOffset());
        if(!query.getOffset().equals(0L)) {
        	schema.setLastReadOffset(query.getOffset());	
        }
        if(returnable != null) {
        	context.setHasResultSet(true);
        	context.setResultIterator(returnable);	
    	}	
        
	}

	@Override
	public Boolean isAbleTo(QueryContextDTO query) throws Exception {
		StatementDTO dto = modelMapper.map(query, StatementDTO.class);
		var rsp = this.parse(dto);
		return (pservice.isAbleTo("EXECUTE", rsp.getSchema(),  query.getOwner().toUpperCase().trim()));
	}


	public void call(QueryContextDTO query) throws Exception {
		StatementDTO dto = modelMapper.map(query, StatementDTO.class);
    	var statementDTO = this.parse(dto);
		var returnable = procedures.execute(statementDTO.getSchema(), statementDTO.getProcName(), statementDTO.getParameters(),query.getSnapshotId(),dto.getOffset());
		if(returnable != null) {
			query.setHasResultSet(true);
			query.setResultIterator(returnable);	
		}
	}

}