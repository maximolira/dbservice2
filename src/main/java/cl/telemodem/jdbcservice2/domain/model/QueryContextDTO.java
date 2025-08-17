package cl.telemodem.jdbcservice2.domain.model;

import java.util.Date;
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
	private String owner;
	private String status;
	private Date createdAt;
	private Date endsAt;
	private QueryResultIterator resultIterator; // Nuevo
	private Boolean hasResultSet;
		
    
}
