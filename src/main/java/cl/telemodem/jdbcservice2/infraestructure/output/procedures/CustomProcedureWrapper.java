package cl.telemodem.jdbcservice2.infraestructure.output.procedures;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import cl.telemodem.jdbcservice2.domain.core.QueryContextConfiguration;
import cl.telemodem.jdbcservice2.domain.core.QueryResultIterator;
import cl.telemodem.jdbcservice2.domain.types.ProcedureExecutor;


public class CustomProcedureWrapper {
    private static ConcurrentHashMap<String,ProcedureExecutor> instances;

    public static void setInstance(String key,ProcedureExecutor procedure) {
        if(instances == null) {
        	instances = new ConcurrentHashMap<>();
        }
    	instances.put(key,procedure);
    }

    public static void removeInstance(String key) {
    	instances.remove(key);
    }
    
    public static QueryResultIterator run(String prockey,Map<String,Object> finalParams, Long snapshot) {
    	var instance = instances.get(prockey);
        if (instance == null) {
            throw new IllegalStateException("CustomProcedure instance not found");
        }
        return instance.run(QueryContextConfiguration.getQuery(),finalParams,snapshot);  // Llama al método de instancia
    }
}