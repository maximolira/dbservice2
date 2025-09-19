package cl.telemodem.jdbcservice2.domain.services;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import cl.telemodem.jdbcservice2.application.input.ClusterPort;
import cl.telemodem.jdbcservice2.application.output.ClusterOutputPort;
import cl.telemodem.jdbcservice2.domain.core.QueryResultIterator;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCDriver;
import lombok.extern.log4j.Log4j2;


@Log4j2
@Service
public class QueryService {

	@Autowired
	private EngineService engine;
	
	@Autowired
	private ClusterPort cluster;
	
	@Autowired
	private ClusterOutputPort localNode;
	
	
	public void resolve(QueryContextDTO query) throws Exception {
	    List<String> members = Arrays.asList(cluster.getMembers().split(","));
	    ExecutorService executor = Executors.newFixedThreadPool(members.size());
	    List<CompletableFuture<ResultSet>> futures = new ArrayList<>(); 
	    JdbcSchema schema = engine.getAllSchemas().get(engine.getOwner().get());
	    DriverManager.registerDriver(new JDBCDriver());
	    for (String node : members) {
	        futures.add(CompletableFuture.supplyAsync(() -> {
	        	if (node.equals(engine.getClusterID()) || query.getDirect()) {
	        	    try (Statement stmt = engine.getCalciteConnection()
	        	            .createStatement(ResultSet.TYPE_FORWARD_ONLY, ResultSet.CONCUR_READ_ONLY)) {
	        	        log.info("Ejecutando query en nodo local: {}", query.getQuery());
	        	        stmt.execute(query.getQuery());
	        	        return stmt.getResultSet();
	        	    } catch (Exception e) {
	        	        throw new RuntimeException("Error nodo local", e);
	        	    }
	        	} else {
	        	    try {
	        	    	//aqui url esta quedando como jdbc:service:localhost:8082/ws/jdbc
	        	    	//necesito que sea solo 
	        	        String url = localNode.getEntryUrl(node).replace("ws://", "jdbc:service:").replace("/ws/jdbc", "");
	        	        
	        	        Properties props = new Properties();
	        	        props.setProperty("user", engine.getOwner().get());
	        	        props.setProperty("password", schema.getPwd());
	        	        props.setProperty("direct", "true"); // 👈 propiedad extra
	        	        
	        	        
	        	        try (Connection conn = DriverManager.getConnection(url, props);
	        	             Statement stmt = conn.createStatement()) {
	        	            log.info("Ejecutando query en nodo remoto {}: {}", node, query.getQuery());
	        	            stmt.execute(query.getQuery());
	        	            return stmt.getResultSet();
	        	        }
	        	    } catch (Exception e) {
	        	        throw new RuntimeException("Error nodo remoto " + node, e);
	        	    }
	        	}

	        }, executor));
	    }


	    // Esperar a que todos los nodos terminen
	    List<ResultSet> results = futures.stream()
	            .map(CompletableFuture::join)
	            .toList();

	    executor.shutdown();

	    // Combinar en un iterador único
	    QueryResultIterator iter = new QueryResultIterator(results);
	    query.setResultIterator(iter);
	    query.setHasResultSet(true);
	}

    
   
}
