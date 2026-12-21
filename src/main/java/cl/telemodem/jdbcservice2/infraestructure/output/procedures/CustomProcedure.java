package cl.telemodem.jdbcservice2.infraestructure.output.procedures;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;

import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.context.ApplicationContext;

import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.Multimap;

import cl.telemodem.jdbcservice2.domain.core.QueryResultIterator;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.procedures.LogeableProcedure;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.types.ProcedureExecutor;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;
import cl.telemodem.jdbcservice2.infraestructure.output.tasks.WALConsumerTask;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.log4j.Log4j2;

@Log4j2
public class CustomProcedure extends ProcedureExecutor implements LogeableProcedure {

	@Getter
	@Setter
    private String owner;
	@Getter
	@Setter
    private String name;
	
	@Getter
	@Setter
    private String body;

	private LinkedHashMap<String, SqlTypeName> params = new LinkedHashMap<>();
	
	private String comment;
	
	private transient WALConsumerTask consumer;

	@SuppressWarnings("null")
	@Override
	public QueryResultIterator run(QueryContextDTO contextq, Map<String,Object> params,Long snapshot) {
	    log.info("Executing stored procedure {}.{}", owner, name);
	    ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
	    var service = appCtx.getBean("engineService", EngineService.class);
	    consumer = appCtx.getBean("walConsumer",WALConsumerTask.class);
	    if (!this.hasPrivileges("EXECUTE", this.owner.trim().toUpperCase())) {
	        throw new IllegalArgumentException("Not authorized");
	    }

	    var sqlStatements = service.parseSQLStatements(body);
	    Multimap<Integer, QueryContextDTO> context = ArrayListMultimap.create();
	 
	    var supportedTypes = service.supportedDataTypes();

	    try {
	    	CompletableFuture<QueryContextDTO> future = service.getPending().get(contextq.getQueryId());
            if(future != null) future.complete(contextq);
            
            CompletableFuture<QueryContextDTO> future2 = new CompletableFuture<>();
            service.getPending().put(contextq.getQueryId(), future2);
	        for (int i = 0; i < sqlStatements.length; i++) {
	            String originalSql = sqlStatements[i];

	            for (Map.Entry<String,Object> entry : params.entrySet()) {
	                String paramName = entry.getKey().toUpperCase();
	                Object rawValue = entry.getValue();
	                String formattedValue = rawValue.toString();

	                var tipoOpt = supportedTypes.stream()
	                        .filter(t -> t.get("name").toString().equalsIgnoreCase("VARCHAR"))
	                        .findFirst();
	                if (tipoOpt.isPresent() && rawValue instanceof String) {
	                    formattedValue = "'" + formattedValue + "'";
	                }

	                String placeholder = "@" + paramName;
	                originalSql = originalSql.replaceAll("(?i)" + java.util.regex.Pattern.quote(placeholder), formattedValue);
	            }
	            
	           
	            
	            List<QueryContextDTO> returnv = service.executeStatements(originalSql, service.getOwner().get(), snapshot,true);
	            consumer.runOnly();
	            context.putAll(i, returnv);
	        }
	        
	    } catch (Exception e) {
	    	e.printStackTrace();
	        service.rollback(snapshot);  // deshacer todo lo hecho en este snapshot
	        throw e;
	    }


	    
	    // commit implícito: snapshot ya es visible
	    List<QueryContextDTO> listlast = new ArrayList<>(context.get(sqlStatements.length - 1));
	    var last = listlast.getLast();
	    if(last.getHasResultSet()) {
	        return last.getResultIterator();
	    } else {
	        return null;    
	    }
	}


	@Override
	public String getComments() {
		return this.comment;
	}

	@Override
	public LinkedHashMap<String, SqlTypeName> getTypes() {
		return params;
	}
	
	public void setTypes(Map<String, String> types) {
		var entries = types.keySet();
		for (Iterator<String> iterator = entries.iterator(); iterator.hasNext();) {
			String string =  iterator.next();
			params.put(string, SqlTypeName.valueOf(types.get(string)));	
		}
	}
}
