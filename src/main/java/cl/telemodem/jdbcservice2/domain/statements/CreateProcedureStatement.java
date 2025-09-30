package cl.telemodem.jdbcservice2.domain.statements;

import java.util.HashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import cl.telemodem.jdbcservice2.domain.core.DroolsGlobal;
import cl.telemodem.jdbcservice2.domain.core.SqlStatementHandler;
import cl.telemodem.jdbcservice2.domain.model.ProviderStatementDTO;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.model.StatementDTO;

@DroolsGlobal
public class CreateProcedureStatement extends SqlStatementHandler{

	@Override
	protected ProviderStatementDTO parse(StatementDTO query) throws Exception {
	    String procedureName = null;
	    String procedureBody = null;
	    ProviderStatementDTO dto = new ProviderStatementDTO();

	    // 1) Capturamos nombre de procedimiento y bloque de parámetros opcional
	    Pattern pattern = Pattern.compile(
	        "(CREATE|REPLACE) PROCEDURE\\s+([\\w\\.]+)\\s*(\\((.*?)\\))?",
	        Pattern.CASE_INSENSITIVE | Pattern.DOTALL
	    );
	    Matcher matcher = pattern.matcher(query.getQuery());

	    if (matcher.find()) {
	        procedureName = matcher.group(2); // "testuser.PRUEBA"
	        if(procedureName.contains(".")) {
	        	var targetn = procedureName.split("\\.")[0];
		        var procName = procedureName.split("\\.")[1];
		        dto.setCreator(targetn.trim().toUpperCase());
		        dto.setProcName(procName.trim().toUpperCase());	
	        } else {
	        	var procName = procedureName;
	        	dto.setCreator(engine.getOwner().get().trim().toUpperCase());
		        dto.setProcName(procName.trim().toUpperCase());
	        }
	        String paramsBlock = matcher.group(4); // "TableName VARCHAR, Id INTEGER"	        
	        var parameters = new HashMap<String,String>();
	        if (paramsBlock != null && !paramsBlock.isBlank()) {
	            // 2) Partir por comas y luego dividir nombre y tipo
	            String[] params = paramsBlock.split(",");
	            for (String param : params) {
	                String[] parts = param.trim().split("\\s+");
	                if (parts.length >= 2) {
	                    String paramName = parts[0].toUpperCase();
	                    String paramType = parts[1].toUpperCase();
	                    parameters.put(paramName, paramType);
	                }
	            }
	        }

	        

	        int beginIndex = query.getQuery().toUpperCase().indexOf("BEGIN");
	        int endIndex = query.getQuery().toUpperCase().lastIndexOf("END");

	        if (beginIndex > -1 && endIndex > beginIndex) {
	            procedureBody = query.getQuery().substring(beginIndex + 5, endIndex).trim();
	        } else {
	            throw new IllegalArgumentException("Invalid Procedure body");
	        }
	        dto.setProcBody(procedureBody);
	        dto.setParameters(parameters); // ✅ Ahora pasas parámetros
	        return dto;
	    }

	    throw new IllegalArgumentException("Invalid CREATE PROCEDURE statement");
	}


	@Override
	protected void run(StatementDTO query, ProviderStatementDTO statementDTO,QueryContextDTO context) throws Exception {
		procedures.createProcedure(statementDTO.getCreator(), statementDTO.getProcName(), statementDTO.getProcBody(),statementDTO.getParameters(),query.getOffset());
	}

	@Override
	public Boolean isAbleTo(QueryContextDTO query) throws Exception {
		StatementDTO dto = modelMapper.map(query, StatementDTO.class);
		var dto1 = this.parse(dto);
		return (pservice.isAbleTo("CREATE_PROCEDURE",dto1.getCreator().trim().toUpperCase(),engine.getOwner().get()));
	}

}