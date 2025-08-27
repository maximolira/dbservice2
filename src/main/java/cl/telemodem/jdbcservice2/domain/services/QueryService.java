package cl.telemodem.jdbcservice2.domain.services;

import java.sql.ResultSet;
import java.sql.Statement;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import cl.telemodem.jdbcservice2.domain.core.QueryResultIterator;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import lombok.extern.log4j.Log4j2;


@Log4j2
@Service
public class QueryService {

	@Autowired
	private EngineService engine;
	
    public void resolve(QueryContextDTO query) throws Exception {
    	Statement stmt = engine.getCalciteConnection().createStatement(ResultSet.TYPE_FORWARD_ONLY,ResultSet.CONCUR_READ_ONLY); 
        log.info("resolving::{}", query);
    	stmt.execute(query.getQuery());
        ResultSet rs = stmt.getResultSet();
        if (rs != null) {
            QueryResultIterator iter = new QueryResultIterator(rs);
            query.setResultIterator(iter);
            query.setHasResultSet(true);
        }	
    }
    
   
}
