package cl.telemodem.jdbcservice2.infraestructure.output.procedures;


import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import cl.telemodem.jdbcservice2.domain.core.QueryContextConfiguration;
import cl.telemodem.jdbcservice2.domain.core.QueryResultIterator;


public class CustomProcedureWrapper {
    private static ConcurrentMap<String,CustomProcedure> instances;

    public static void setInstance(String key,CustomProcedure procedure) {
        if(instances == null) {
        	instances = new ConcurrentHashMap<>();
        }
    	instances.put(key,procedure);
    }

    public static void removeInstance(String key) {
    	instances.remove(key);
    }
    
    public static QueryResultIterator run(String prockey,Map<String,Object> params) {
    	//String queryRaw = QueryContextConfiguration.getQuery().getQuery().toUpperCase().replace("SELECT ", "");
    	//String key = queryRaw.substring(0,queryRaw.indexOf("("));
    	var instance = instances.get(prockey);
        if (instance == null) {
            throw new IllegalStateException("CustomProcedure instance not found");
        }
        return instance.run(QueryContextConfiguration.getQuery(),params);  // Llama al método de instancia
    }
}