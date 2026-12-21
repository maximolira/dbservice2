package cl.telemodem.jdbcservice2.domain.services;

import java.util.Map;
import org.apache.calcite.schema.Function;
import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.google.common.collect.Multimap;

import cl.telemodem.jdbcservice2.domain.core.GenericConverter;
import cl.telemodem.jdbcservice2.domain.core.QueryResultIterator;
import cl.telemodem.jdbcservice2.domain.procedures.LogeableProcedure;
import cl.telemodem.jdbcservice2.domain.procedures.VolatileProcedure;
import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;
import cl.telemodem.jdbcservice2.domain.types.ProcedureExecutor;
import cl.telemodem.jdbcservice2.infraestructure.output.procedures.CustomProcedure;
import cl.telemodem.jdbcservice2.infraestructure.output.procedures.CustomProcedureWrapper;
import lombok.extern.log4j.Log4j2;

@Log4j2
@Service
public class ProceduresService {

	@Autowired
	private EngineService engine;

	public void createProcedure(String creator, String procName ,String procedureBody, Map<String,String> params ,Long offset ) throws Exception {
		this.createReplaceProcedure(engine.getAllSchemas(),creator, procName, procedureBody,params,offset);
	}

	private void createReplaceProcedure(Map<String, JdbcSchema> schemas,String owner,String name,String body, Map<String,String> params , Long offset) throws NoSuchMethodException, SecurityException {
		var schema = schemas.get(owner.trim().toUpperCase());
		if(schema.getLastReadOffset()	< offset) {
			CustomProcedure procedureInstance = new CustomProcedure();
			procedureInstance.setOwner(owner);
			procedureInstance.setName(name);
			procedureInstance.setBody(body);
			procedureInstance.setTypes(params);
			CustomProcedureWrapper.setInstance(owner.trim().toUpperCase()+"."+name.trim().toUpperCase(),procedureInstance);
			schema.getProcedures().put(owner.trim().toUpperCase()+"."+name.trim().toUpperCase(), procedureInstance);
			schema.setLastReadOffset(offset);
			schemas.put(owner.trim().toUpperCase(), schema);
		}
	}	public String getProcedure(Map<String, JdbcSchema> map, String owner, String procedureName) {
		JdbcSchema schema = map.get(owner.toUpperCase().trim());
	    if (schema == null) {
	    	throw new IllegalArgumentException("Schema not found: " + owner);
	    }
	    if (schema.getProcedures().containsKey(owner.toUpperCase().trim()+"."+procedureName.toUpperCase().trim())) {
	    	CustomProcedure sp = (CustomProcedure) schema.getProcedures().get(owner.toUpperCase().trim()+"."+procedureName.toUpperCase().trim());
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
	
	
	@SuppressWarnings("null")
	public void dropProcedure(String schemaName, String procedureName) {
		JdbcSchema schema = engine.getAllSchemas().get(schemaName);
		if (schema == null) {
		    	throw new IllegalArgumentException("Schema not found: " + schemaName);
		}
		Multimap<String, Function> functionMap = schema.getFunctionMap();
		functionMap.removeAll(procedureName);
		schema.getProcedures().remove(schemaName.trim().toUpperCase()+"."+procedureName.trim().toUpperCase());
		CustomProcedureWrapper.removeInstance(schemaName.trim().toUpperCase()+"."+procedureName.trim().toUpperCase());
	}
	
	public QueryResultIterator execute(String schemaName, String procname, Map<String,String> params, Long snapshot, Long offset) {
	    JdbcSchema schema = engine.getAllSchemas().get(schemaName.toUpperCase().trim());
	    var prockey = schemaName.toUpperCase().trim() + "." + procname.trim().toUpperCase();
	    log.info("ejecutando procedure {}",prockey);
	    ProcedureExecutor customproc = schema.getProcedures().get(prockey);	    
	    if(customproc instanceof VolatileProcedure && !offset.equals(0L)) {
	    	throw new RuntimeException("Volatile "+customproc+" pero se llamo mediante CALL");
	    } else if(customproc instanceof LogeableProcedure && offset.equals(0L)) {
	    	throw new RuntimeException("Logeable "+customproc+" se llamo mediante EXECUTE");
	    }
	    var mapsOriginal = customproc.getTypes(); // {TableName=VARCHAR, Count=INTEGER}
	    var soportados = engine.supportedDataTypes();
	    Map<String,Object> finalParams = new java.util.HashMap<>();
	    int i = 1;
	    for (Map.Entry<String,SqlTypeName> entry : mapsOriginal.entrySet()) {
	    	String paramName = entry.getKey();      // nombre formal del parámetro: TableName
	        String expectedType = entry.getValue().toString(); // tipo esperado: VARCHAR

	        // buscar valor genérico "parametroN"
	        String keyGenerico = "parametro" + i;
	        if (!params.containsKey(keyGenerico)) {
	            throw new IllegalArgumentException("Missing parameter in position " + i + " (" + paramName + ")");
	        }
	        String rawValue = params.get(keyGenerico);
	        var tipo = soportados.stream()
	                .filter(t -> t.get("name").toString().equalsIgnoreCase(expectedType))
	                .findFirst()
	                .orElseThrow(() -> new IllegalArgumentException("Unsupported type: " + expectedType));
	        GenericConverter converter = (GenericConverter) tipo.get("converter");

	        try {
	            Object converted = converter.apply(rawValue);
	            finalParams.put(paramName, converted);
	        } catch (Exception e) {
	            throw new IllegalArgumentException("Invalid value for parameter " + paramName + " expected " + expectedType + " got: " + rawValue, e);
	        }
	        i++;
	    }
	    CustomProcedureWrapper.setInstance(prockey, customproc);
		return CustomProcedureWrapper.run(prockey,finalParams,snapshot);	
	    
	}
}
