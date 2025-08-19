package cl.telemodem.jdbcservice2.domain.services;

import java.util.Map;
import org.apache.calcite.schema.Function;
import org.apache.calcite.schema.impl.ScalarFunctionImpl;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.google.common.collect.Multimap;
import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;
import cl.telemodem.jdbcservice2.infraestructure.output.procedures.CustomProcedure;
import cl.telemodem.jdbcservice2.infraestructure.output.procedures.CustomProcedureWrapper;

@Service
public class ProceduresService {

	@Autowired
	private EngineService engine;

	public void createProcedure(String creator, String procName ,String procedureBody, Long offset ) throws Exception {
		this.createReplaceProcedure(engine.getAllSchemas(),creator, procName, procedureBody,offset);
	}

	private void createReplaceProcedure(Map<String, JdbcSchema> schemas,String owner,String name,String body, Long offset) throws NoSuchMethodException, SecurityException {
		var schema = schemas.get(owner.trim().toUpperCase());
		if(schema.getLastReadOffset()	< offset) {
			var functionMap = schema.getFunctionMap();
			CustomProcedure procedureInstance = new CustomProcedure();
			procedureInstance.setOwner(owner);
			procedureInstance.setName(name);
			procedureInstance.setBody(body);
			
			schema.getProcedures().put(owner.trim().toUpperCase()+"."+name.trim().toUpperCase(), procedureInstance);
			CustomProcedureWrapper.setInstance(owner.trim().toUpperCase()+"."+name.trim().toUpperCase(),procedureInstance);
	        functionMap.put(name.trim().toUpperCase(), ScalarFunctionImpl.create(CustomProcedureWrapper.class, "run"));
			schema.setFunctionMap(functionMap);
			schema.setLastReadOffset(offset);
			schemas.put(owner.trim().toUpperCase(), schema);
		}
	}
	public String getProcedure(Map<String, JdbcSchema> map, String owner, String procedureName) {
		JdbcSchema schema = map.get(owner.toUpperCase().trim());
	    if (schema == null) {
	    	throw new IllegalArgumentException("Schema not found: " + owner);
	    }
	    if (schema.getProcedures().containsKey(owner.toUpperCase().trim()+"."+procedureName.toUpperCase().trim())) {
	    	CustomProcedure sp = schema.getProcedures().get(owner.toUpperCase().trim()+"."+procedureName.toUpperCase().trim());
	    	var sqlStatements = engine.parseSQLStatements(sp.getBody());
	    	StringBuilder body = new StringBuilder();
	    	for (int i = 0; i < sqlStatements.length; i++) {
				String string = sqlStatements[i];
				body.append(string);
				body.append(";");
				body.append("\n");
			}
	    	return String.format("REPLACE PROCEDURE %s.%s %n AS %n BEGIN %n %s %n END", owner.toUpperCase().trim(),procedureName.toUpperCase().trim(),body.toString());
	    } else {
	    	throw new IllegalArgumentException("Custom Procedure not found: " + procedureName);
	    }
	}
	
	
	public Integer dropProcedure(String schemaName, String procedureName) {
		JdbcSchema schema = engine.getAllSchemas().get(schemaName);
		if (schema == null) {
		    	throw new IllegalArgumentException("Schema not found: " + schemaName);
		}
		Multimap<String, Function> functionMap = schema.getFunctionMap();
		if (functionMap.containsKey(procedureName)) {
		        functionMap.removeAll(procedureName);
		        return 1; // Indicar éxito en la eliminación
		}
		schema.getProcedures().remove(schemaName.trim().toUpperCase()+"."+procedureName.trim().toUpperCase());
		CustomProcedureWrapper.removeInstance(schemaName.trim().toUpperCase()+"."+procedureName.trim().toUpperCase());
		return 0; 
	    
	}
}
