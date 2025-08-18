package cl.telemodem.jdbcservice2.domain.model;

import lombok.Data;

@Data
public class StatementDTO {
	private String queryId;
	private String query;
	private String owner;
	private Long offset;
}
