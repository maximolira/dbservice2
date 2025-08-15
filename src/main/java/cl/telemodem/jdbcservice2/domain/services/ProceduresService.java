package cl.telemodem.jdbcservice2.domain.services;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.calcite.schema.Function;
import org.apache.calcite.schema.impl.ScalarFunctionImpl;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.google.common.collect.Multimap;

import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;
import cl.telemodem.jdbcservice2.infraestructure.output.procedures.CustomProcedure;
import cl.telemodem.jdbcservice2.infraestructure.output.procedures.CustomProcedureWrapper;

@Service
public class ProceduresService {

	@Autowired
	private EngineService engine;
	
	@Autowired
	private ProfileService pservice;
	
	private Map<String,CustomProcedure> procedures = new HashMap<>();
	
	public void createProcedure(QueryContextDTO query) throws Exception {
		String upperCaseSql = query.getQuery();
		String procedureName = null;
		String procedureBody = null;
        Pattern pattern = Pattern.compile("(CREATE|REPLACE) PROCEDURE\\s+([\\w\\.]+)", Pattern.CASE_INSENSITIVE);
        Matcher matcher = pattern.matcher(upperCaseSql);
        if (matcher.find()) {
            procedureName = matcher.group(2);
        }
        var targetn = procedureName.split("\\.")[0];
        var procName = procedureName.split("\\.")[1];
        int beginIndex = upperCaseSql.indexOf("BEGIN");
        int endIndex = upperCaseSql.lastIndexOf("END");
        if (beginIndex > -1 && endIndex > beginIndex) {
            procedureBody = upperCaseSql.substring(beginIndex + 5, endIndex).trim();
        } else {
        	throw new IllegalArgumentException("Invalid Procedure");
        }
        if(pservice.isAbleTo("CREATE",targetn,engine.getOwner().get())) {
            this.createReplaceProcedure(engine.getAllSchemas(),targetn, procName, procedureBody);	
        } else {
        	throw new IllegalArgumentException("UNAUTHORIZED");
        }
	}

	private void createReplaceProcedure(Map<String, JdbcSchema> schemas,String owner,String name,String body) throws NoSuchMethodException, SecurityException {
		var schema = schemas.get(owner.trim().toUpperCase());
		var functionMap = schema.getFunctionMap();
		CustomProcedure procedureInstance = new CustomProcedure(owner, name, body);
		this.procedures.put(owner.trim().toUpperCase()+"."+name.trim().toUpperCase(), procedureInstance);
		CustomProcedureWrapper.setInstance(owner.trim().toUpperCase()+"."+name.trim().toUpperCase(),procedureInstance);
        functionMap.put(name.trim().toUpperCase(), ScalarFunctionImpl.create(CustomProcedureWrapper.class, "run"));
		schema.setFunctionMap(functionMap);
		schemas.put(owner.trim().toUpperCase(), schema);
		
	}
	public String getProcedure(Map<String, JdbcSchema> map, String owner, String procedureName) {
		JdbcSchema schema = map.get(owner.toUpperCase().trim());
	    if (schema == null) {
	    	throw new IllegalArgumentException("Schema not found: " + owner);
	    }
	    if (procedures.containsKey(owner.toUpperCase().trim()+"."+procedureName.toUpperCase().trim())) {
	    	CustomProcedure sp = procedures.get(owner.toUpperCase().trim()+"."+procedureName.toUpperCase().trim());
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
	    if(pservice.isAbleTo("DROP",schemaName,engine.getOwner().get())) {
	    	// Buscar el esquema en allSchemas
		    JdbcSchema schema = engine.getAllSchemas().get(schemaName);
		    if (schema == null) {
		    	throw new IllegalArgumentException("Schema not found: " + schemaName);
		    }
		    // Obtener el mapa de funciones y eliminar el procedimiento
		    Multimap<String, Function> functionMap = schema.getFunctionMap();
		    if (functionMap.containsKey(procedureName)) {
		        functionMap.removeAll(procedureName);
		        return 1; // Indicar éxito en la eliminación
		    }
		    this.procedures.remove(schemaName.trim().toUpperCase()+"."+procedureName.trim().toUpperCase());
		    CustomProcedureWrapper.removeInstance(schemaName.trim().toUpperCase()+"."+procedureName.trim().toUpperCase());
		    return 0; 
	    } else {
        	throw new IllegalArgumentException("Unauthorized");
        }
	}
}
