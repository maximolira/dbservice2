package cl.telemodem.jdbcservice2.infraestructure.output.procedures;

import java.util.HashMap;
import java.util.Map;
import cl.telemodem.jdbcservice2.domain.core.QueryContextConfiguration;


public class CustomProcedureWrapper {
    private static Map<String,CustomProcedure> instances;

    public static void setInstance(String key,CustomProcedure procedure) {
        if(instances == null) {
        	instances = new HashMap<>();
        }
    	instances.put(key,procedure);
    }

    public static void removeInstance(String key) {
    	instances.remove(key);
    }
    
    public static Object run() {
    	String queryRaw = QueryContextConfiguration.getQuery().getQuery().toUpperCase().replace("SELECT ", "");
    	String key = queryRaw.substring(0,queryRaw.indexOf("("));
    	var instance = instances.get(key);
        if (instance == null) {
            throw new IllegalStateException("CustomProcedure instance not found");
        }
        return instance.run(QueryContextConfiguration.getQuery());  // Llama al método de instancia
    }
}