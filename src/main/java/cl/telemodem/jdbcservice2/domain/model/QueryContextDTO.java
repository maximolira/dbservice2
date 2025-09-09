package cl.telemodem.jdbcservice2.domain.model;

import java.util.List;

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
	private Boolean collectStatistics;
	private Exception exception;
	private Boolean hasError;
	private String owner;
	private Long snapshotId;
	private Integer partition;
	private QueryResultIterator resultIterator; 
	private Boolean hasResultSet;
	private Boolean undone;
	private Boolean withMvcc;
}
