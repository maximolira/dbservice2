package cl.telemodem.jdbcservice2.application.output;

import java.io.File;

import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;

public interface WALOutputPort {
	public void commit(QueryContextDTO query);
	public File walFile();
	public void rollback(Long snapshot);
}
