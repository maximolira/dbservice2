package cl.telemodem.jdbcservice2.application.output;

import java.io.File;
import java.util.List;
import java.util.Map;

import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;

public interface WALOutputPort {
	public void commit(QueryContextDTO query);
	public File walFile();
	public List<String> rollback(Long snapshot);
	public Map.Entry<List<Long>,List<QueryContextDTO>> getItems(Integer maxBatchSize);
	
}
