package cl.telemodem.jdbcservice2.infraestructure.output.providers;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import cl.telemodem.jdbcservice2.application.output.DataProviderOutputPort;
import cl.telemodem.jdbcservice2.domain.core.QueryContextConfiguration;
import cl.telemodem.jdbcservice2.domain.model.ProviderInfoDTO;
import lombok.extern.log4j.Log4j2;

@Log4j2
public class HashMapDataProvider implements DataProviderOutputPort {

	private final List<Map<String,Object>> data = new ArrayList<>();
	
	@Override
	public List<ProviderInfoDTO> getData(int offset, int chunkSize) {
		String respondAs = QueryContextConfiguration.getQuery().getRespondAs();
	    int end = Math.min(offset + chunkSize, data.size());
	    if (offset < 0 || offset >= data.size()) {
	        return new ArrayList<>();
	    }
	    List<ProviderInfoDTO> rows = new ArrayList<>();
	    for (Integer i = offset; i < end; i++) {
	        Map<String, Object> map = data.get(i);
	        if(map.get("MPP_PARTITION").toString().equals(respondAs)) {        	
	        	 ProviderInfoDTO dto = new ProviderInfoDTO();
	 	        dto.setValue(map);
	 	        dto.setKey(i.longValue());
	 	        rows.add(dto);
	        }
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
		String rowId = row.get("MVCC_ROW_ID").toString();
        Map<String, Object> existingRow = data.get(offset.intValue());
        if (rowId.equals(existingRow.get("MVCC_ROW_ID").toString())) {
                existingRow.putAll(row); 
        }
	}

	@Override
	public void close() {
		// No se necesita implementacion
	}

	@Override
	public void compact() {
		//No se necesita una implementacion aqui
		
	}

	@Override
	public Map<String, Object> getData(Long offset) {
		String respondAs = QueryContextConfiguration.getQuery().getRespondAs();
		if(data.get(offset.intValue()).get("MPP_PARTITION").toString().equals(respondAs)) {
			return data.get(offset.intValue());
		} else {
			return new HashMap<>();
		}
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
		data.remove(offset.intValue());
	}
}
