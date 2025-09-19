package cl.telemodem.jdbcservice2.domain.services;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import cl.telemodem.jdbcservice2.application.input.ClusterPort;
import cl.telemodem.jdbcservice2.application.output.ClusterOutputPort;
import cl.telemodem.jdbcservice2.domain.core.QueryResultIterator;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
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
    	List<String> memebers = Arrays.asList(cluster.getMembers().split(","));
    	List<ResultSet> results = new ArrayList<>();
    	for (Iterator<String> iterator = memebers.iterator(); iterator.hasNext();) {
			String node = iterator.next();
			String url = localNode.getEntryUrl(node);
			if(cluster.isLeader()) {
				Statement stmt = engine.getCalciteConnection().createStatement(ResultSet.TYPE_FORWARD_ONLY,ResultSet.CONCUR_READ_ONLY); 
		        log.info("resolving::{}", query);
		    	stmt.execute(query.getQuery());
		        ResultSet rs = stmt.getResultSet();
		        results.add(rs);
			} else {
				String token = engine.getToken().get();;
		        String username = engine.getOwner().get();
		        DriverManager.registerDriver(new JDBCDriver(token));
			    try (Connection connection = DriverManager.getConnection(url, username, null); //ojo sin password porque se pasa el token en el constructor
			        Statement statement = connection.createStatement()) {
			        statement.execute(query.getQuery());
			        ResultSet rs = statement.getResultSet();
			        results.add(rs);
			    } catch (Exception e) {
					throw new RuntimeException(e);
				}
			}
		}
    	
        QueryResultIterator iter = new QueryResultIterator(results);
        query.setResultIterator(iter);
        query.setHasResultSet(true);
        
    }
    
   
}
