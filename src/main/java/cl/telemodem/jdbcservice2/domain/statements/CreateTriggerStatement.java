package cl.telemodem.jdbcservice2.domain.statements;

import java.util.HashMap;
import java.util.Map;

import cl.telemodem.jdbcservice2.domain.core.DroolsGlobal;
import cl.telemodem.jdbcservice2.domain.core.SqlStatementHandler;
import cl.telemodem.jdbcservice2.domain.model.ProviderStatementDTO;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.model.StatementDTO;
import cl.telemodem.jdbcservice2.domain.types.SaveableMutableTable;

@DroolsGlobal
public class CreateTriggerStatement extends SqlStatementHandler {

	@Override
	protected ProviderStatementDTO parse(StatementDTO query) throws Exception {
	    String sql = query.getQuery().trim();
	    
	    // Normalizar espacios y mayúsculas
	    sql = sql.replaceAll("\\s+", " ").trim();

	    // Ejemplo esperado:
	    // CREATE TRIGGER trg_update_users
	    // AFTER UPDATE ON testuser.USERS
	    // FOR EACH ROW
	    // EXECUTE PROCEDURE testuser.AUDIT_UPDATE(NEW.name, OLD.age);

	    ProviderStatementDTO dto = new ProviderStatementDTO();

	    // 1. Extraer nombre del trigger
	    String triggerNameRegex = "(?i)^CREATE TRIGGER ([a-zA-Z0-9_]+) ";
	    java.util.regex.Matcher m = java.util.regex.Pattern.compile(triggerNameRegex).matcher(sql);
	    if (m.find()) {
	        dto.setTriggerName(m.group(1));
	    } else {
	        throw new Exception("No se pudo parsear el nombre del trigger");
	    }

	    // 2. Extraer evento y tabla
	    String eventRegex = "(?i)(AFTER|BEFORE)\\s+(INSERT|UPDATE|DELETE)\\s+ON\\s+([a-zA-Z0-9_\\.]+)";
	    m = java.util.regex.Pattern.compile(eventRegex).matcher(sql);
	    if (m.find()) {
	        dto.setTriggerEvent(m.group(2).toUpperCase());
	        String tablec = m.group(3);
	        String target = tablec.split("\\.")[0];
	        String tablename = tablec.split("\\.")[1];
	        dto.setSchema(target.trim().toUpperCase());
	        dto.setTableName(tablename.trim().toUpperCase());
	    } else {
	        throw new Exception("No se pudo parsear evento o tabla del trigger");
	    }

	    // 3. Extraer procedimiento y columnas
	    String procRegex = "(?i)EXECUTE PROCEDURE\\s+([a-zA-Z0-9_\\.]+)\\((.*)\\)";
	    m = java.util.regex.Pattern.compile(procRegex).matcher(sql);
	    if (m.find()) {
	        dto.setProcedureName(m.group(1));

	        String argsStr = m.group(2);
	        String[] args = argsStr.split(",");
	        for (String arg : args) {
	            dto.getProcedureArgs().add(arg.trim());
	        }
	    } else {
	        throw new Exception("No se pudo parsear procedimiento y columnas");
	    }
	    return dto;
	}


	@Override
	protected void run(StatementDTO query, ProviderStatementDTO statementDTO,QueryContextDTO context) throws Exception {
		var schema = engine.getAllSchemas().get(statementDTO.getSchema().toUpperCase());
        if(schema.getLastReadOffset()	<= query.getOffset()) {        
	        if(schema.getTableMap().containsKey(statementDTO.getTableName().toUpperCase().trim())) {
	        	
	        	Map<String,Object> trigger = new HashMap<>();
	        	trigger.put("EVENT", statementDTO.getTriggerEvent());
	        	trigger.put("PROCEDURE_NAME", statementDTO.getProcedureName().trim().toUpperCase());
	        	trigger.put("PROCEDURE_ARGS", statementDTO.getProcedureArgs());
	        	trigger.put("SCHEMA", statementDTO.getSchema());
	        	var table = (SaveableMutableTable) schema.getTableMap().get(statementDTO.getTableName().toUpperCase().trim());
	        	if(!table.getTriggers().containsKey(statementDTO.getTriggerName())) {
	        		table.getTriggers().put(statementDTO.getTriggerName().trim().toUpperCase(), trigger);	
	        	} else {
	        		throw new IllegalArgumentException("trigger already exists");	
	        	}
	        }
        }
	}

	@Override
	public Boolean isAbleTo(QueryContextDTO query) throws Exception {
		StatementDTO dto = modelMapper.map(query, StatementDTO.class);
		var rsp = this.parse(dto);
		return (pservice.isAbleTo("CREATE", rsp.getSchema(),  query.getOwner().toUpperCase().trim()));
	}

}
