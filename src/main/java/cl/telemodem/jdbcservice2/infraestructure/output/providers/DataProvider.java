package cl.telemodem.jdbcservice2.infraestructure.output.providers;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class DataProvider {

	private final List<Map<String,Object>> data = new ArrayList<>();
	
	public List<Map<String, Object>> getData(int offset, int chunkSize) {
		int end = Math.min(offset + chunkSize, data.size());
        if (offset < 0 || offset >= data.size()) {
            return new ArrayList<>(); // lista vacía si offset está fuera de rango
        }
        return new ArrayList<>(data.subList(offset, end));
	}
	public void addAll(List<Map<String, Object>> newRows) {
		data.addAll(newRows);
	}
	public void update(Map<String, Object> row, int offset) {
		String rowId = row.get("mvcc_row_id").toString();
        Map<String, Object> existingRow = data.get(offset);
        if (rowId.equals(existingRow.get("mvcc_row_id").toString())) {
                existingRow.putAll(row); 
        }
	}
}
