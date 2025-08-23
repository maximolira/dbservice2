package cl.telemodem.jdbcservice2.application.output;

import java.util.List;
import java.util.Map;

public interface DataProviderOutputPort {
	public List<Map<String, Object>> getData(int offset, int chunkSize);
	public void addAll(List<Map<String, Object>> newRows);
	public void update(Map<String, Object> row, int offset);
	public void close();
	public void compact();
}
