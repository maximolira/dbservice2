package cl.telemodem.jdbcservice2.application.output;

import java.util.List;
import java.util.Map;
import cl.telemodem.jdbcservice2.domain.model.ProviderInfoDTO;

public interface DataProviderOutputPort {
	public Map<String, Object> getData(Long offset);
	//public List<Map<String, Object>> getData(int offset, int chunkSize);
	public List<ProviderInfoDTO> getData(int offset, int chunkSize);
	public List<Long> addAll(List<Map<String, Object>> newRows);
	public Long last();
	public void update(Map<String, Object> row, Long offset);
	public void close();
	public void compact();
	public void rollback(Long object);
}
