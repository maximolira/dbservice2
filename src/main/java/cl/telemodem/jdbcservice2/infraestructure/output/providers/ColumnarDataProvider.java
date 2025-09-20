package cl.telemodem.jdbcservice2.infraestructure.output.providers;


import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import cl.telemodem.jdbcservice2.application.output.DataProviderOutputPort;
import cl.telemodem.jdbcservice2.domain.core.QueryContextConfiguration;
import cl.telemodem.jdbcservice2.domain.model.ProviderInfoDTO;

public class ColumnarDataProvider implements DataProviderOutputPort {

    // Almacenamos los datos columnares: columna -> lista de valores
    private final Map<String, List<Object>> columns = new LinkedHashMap<>();
    private int rowCount = 0; // número total de filas

    @Override
    public List<ProviderInfoDTO> getData(int offset, int chunkSize) {
    	String respondAs = QueryContextConfiguration.getQuery().getRespondAs();
        List<ProviderInfoDTO> result = new ArrayList<>();
        int end = Math.min(offset + chunkSize, rowCount);
        for (Integer row = offset; row < end; row++) {
        	ProviderInfoDTO dto = new ProviderInfoDTO();
        	var obj = getData(row.longValue());
        	if(obj.get("MPP_PARTITION").toString().equals(respondAs)) {        	
	        	dto.setValue(obj);
		        dto.setKey(row.longValue());
	        	result.add(dto);
        	}
        }
        return result;
    }

    @Override
    public Map<String, Object> getData(Long offset) {
    	String respondAs = QueryContextConfiguration.getQuery().getRespondAs();
        int row = offset.intValue();
        if (row < 0 || row >= rowCount) {
            return new HashMap<>();
        }
        Map<String, Object> rowMap = new HashMap<>();
        for (Map.Entry<String, List<Object>> entry : columns.entrySet()) {
            String col = entry.getKey();
            List<Object> colValues = entry.getValue();
            rowMap.put(col, colValues.get(row));
        }
        if(rowMap.get("MPP_PARTITION").toString().equals(respondAs)) {
        	return rowMap;
        } else {
        	return new HashMap<>();
        }
    }

    @Override
    public List<Long> addAll(List<Map<String, Object>> newRows) {
        List<Long> offsets = new ArrayList<>(newRows.size());
        for (Map<String, Object> row : newRows) {
            int newIndex = rowCount;
            for (Map.Entry<String, Object> entry : row.entrySet()) {
                columns
                    .computeIfAbsent(entry.getKey(), k -> new ArrayList<>())
                    .add(entry.getValue());
            }
            // si hay columnas ya existentes que no estaban en esta fila, rellenar con null
            for (String col : columns.keySet()) {
                if (!row.containsKey(col)) {
                    columns.get(col).add(null);
                }
            }
            offsets.add((long) newIndex);
            rowCount++;
        }
        return offsets;
    }

    @Override
    public void update(Map<String, Object> row, Long offset) {
        if (offset < 0 || offset >= rowCount) return;
        for (Map.Entry<String, Object> entry : row.entrySet()) {
            List<Object> colValues = columns.computeIfAbsent(entry.getKey(), k -> {
                List<Object> list = new ArrayList<>();
                while (list.size() < rowCount) list.add(null);
                return list;
            });
            colValues.set(offset.intValue(), entry.getValue());
        }
    }

    @Override
    public Long last() {
        return rowCount == 0 ? -1L : (long) (rowCount - 1);
    }

    @Override
    public void close() {
        // Nada que hacer
    }

    @Override
    public void compact() {
        // Podrías limpiar valores obsoletos si aplicas MVCC aquí
    }

    @Override
    public void rollback(Long offset) {
        int row = offset.intValue();
        if (row < 0 || row >= rowCount) return;
        for (List<Object> colValues : columns.values()) {
            if (row < colValues.size()) {
                colValues.remove(row);
            }
        }
        rowCount--;
    }
}
