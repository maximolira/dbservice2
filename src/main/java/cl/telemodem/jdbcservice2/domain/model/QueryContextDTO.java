package cl.telemodem.jdbcservice2.domain.model;

import cl.telemodem.jdbcservice2.domain.core.QueryResultIterator;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;

@Data
@Getter
@Setter
public class QueryContextDTO {
	private String queryId;
	private String query;
	private boolean collectStatistics;
	private String owner;
	private Long snapshotId;
	private QueryResultIterator resultIterator; 
	private Boolean hasResultSet;
		
    
}
