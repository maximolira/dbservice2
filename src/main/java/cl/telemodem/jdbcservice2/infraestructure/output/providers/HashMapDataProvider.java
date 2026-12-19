package cl.telemodem.jdbcservice2.infraestructure.output.providers;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import cl.telemodem.jdbcservice2.application.output.DataProviderOutputPort;
import cl.telemodem.jdbcservice2.domain.model.ProviderInfoDTO;
import lombok.extern.log4j.Log4j2;

@Log4j2
public class HashMapDataProvider implements DataProviderOutputPort {

	private final List<Map<String,Object>> data = new ArrayList<>();
	
	@Override
	public List<ProviderInfoDTO> getData(int offset, int chunkSize) {
	    if (offset < 0 || offset >= data.size() || chunkSize <= 0) {
	        return new ArrayList<>();
	    }
	    int end = Math.min(offset + chunkSize, data.size());

	    List<ProviderInfoDTO> rows = new ArrayList<>();
	    for (Integer i = offset; i < end; i++) {
	        Map<String, Object> map = data.get(i);
	        if (map == null || Boolean.TRUE.equals(map.get("__DELETED__"))) continue;
	        ProviderInfoDTO dto = new ProviderInfoDTO();
	        dto.setValue(map);
	        dto.setKey(i.longValue());
	        rows.add(dto);
	    }

	    return rows;
	}

	
	@Override
	public List<Long> addAll(List<Map<String, Object>> newRows) {
		List<Long> offsets = new ArrayList<>(newRows.size());
	    int startIndex = data.size();
	    data.addAll(newRows);
	    for (int i = 0; i < newRows.size(); i++) {
	        offsets.add(Long.valueOf(startIndex + i));
	    }
	    return offsets;
	}
	
	@Override
	public void update(Map<String, Object> row, Long offset) {
		if (row == null || offset == null || offset < 0 || offset >= data.size()) return;
		Object rowIdObj = row.get("MVCC_ROW_ID");
		if (rowIdObj == null) return;
		String rowId = rowIdObj.toString();
        Map<String, Object> existingRow = data.get(offset.intValue());
        if (existingRow != null && existingRow.get("MVCC_ROW_ID") != null
                && rowId.equals(existingRow.get("MVCC_ROW_ID").toString())) {
        	existingRow.put("__DELETED__", true);
        }
	}

	@Override
	public void close() {
		// No se necesita implementacion
	}

	@Override
	public void compact() {
	    if (data.isEmpty()) return;
	    List<Map<String, Object>> compacted = new ArrayList<>(data.size());
	    for (Map<String, Object> row : data) {
	        if (row != null && !Boolean.TRUE.equals(row.get("__DELETED__"))) {
	            compacted.add(row);
	        }
	    }
	    data.clear();
	    data.addAll(compacted);
	}

	@Override
	public Map<String, Object> getData(Long offset) {
		if (offset == null || offset < 0 || offset >= data.size()) {
			return java.util.Collections.emptyMap();
		}
		return data.get(offset.intValue());
	}

	@Override
	public Long last() {
		if (data.isEmpty()) {
	        return -1L; 
	    }
	    return (long) (data.size() - 1);
	}


	@Override
	public void rollback(Long offset) {
		if (offset == null || offset < 0 || offset >= data.size()) return;
		data.remove(offset.intValue());
	}
}
