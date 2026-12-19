package cl.telemodem.jdbcservice2.infraestructure.output.providers;


import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import cl.telemodem.jdbcservice2.application.output.DataProviderOutputPort;
import cl.telemodem.jdbcservice2.domain.model.ProviderInfoDTO;

public class ColumnarDataProvider implements DataProviderOutputPort {

    // Almacenamos los datos columnares: columna -> lista de valores
    private final Map<String, List<Object>> columns = new LinkedHashMap<>();
    private int rowCount = 0; // número total de filas

    @Override
    public List<ProviderInfoDTO> getData(int offset, int chunkSize) {
        List<ProviderInfoDTO> result = new ArrayList<>();
        if (offset < 0 || offset >= rowCount || chunkSize <= 0) {
            return result;
        }
        int end = Math.min(offset + chunkSize, rowCount);
        List<Object> deletedFlags = columns.get("__DELETED__");
        for (Integer row = offset; row < end; row++) {
        	 boolean deleted = deletedFlags != null
                     && row < deletedFlags.size()
                     && Boolean.TRUE.equals(deletedFlags.get(row));
             if (deleted) continue; 
        	ProviderInfoDTO dto = new ProviderInfoDTO();
	        dto.setValue(getData(row.longValue()));
	        dto.setKey(row.longValue());
        	result.add(dto);
        }
        return result;
    }

    @Override
    public Map<String, Object> getData(Long offset) {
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
        return rowMap;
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
        if (offset == null || offset < 0 || offset >= rowCount) return;
        int rowIndex = offset.intValue();
        List<Object> deletedFlags = columns.computeIfAbsent("__DELETED__", k -> {
            List<Object> flags = new ArrayList<>(rowCount);
            for (int i = 0; i < rowCount; i++) {
                flags.add(false);
            }
            return flags;
        });
        while (deletedFlags.size() < rowCount) {
            deletedFlags.add(false);
        }
        deletedFlags.set(rowIndex, true);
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
        List<Object> deletedFlags = columns.get("__DELETED__");
        if (deletedFlags == null) {
            return;
        }
        Map<String, List<Object>> newColumns = new LinkedHashMap<>();
        for (String col : columns.keySet()) {
            newColumns.put(col, new ArrayList<>());
        }
        for (int row = 0; row < rowCount; row++) {
            boolean deleted = Boolean.TRUE.equals(
                row < deletedFlags.size() ? deletedFlags.get(row) : false
            );
            if (deleted) continue;
            for (Map.Entry<String, List<Object>> entry : columns.entrySet()) {
                String col = entry.getKey();
                List<Object> oldValues = entry.getValue();
                List<Object> newValues = newColumns.get(col);
                newValues.add(row < oldValues.size() ? oldValues.get(row) : null);
            }
        }
        columns.clear();
        columns.putAll(newColumns);
        rowCount = newColumns.values().stream()
                .findFirst()
                .map(List::size)
                .orElse(0);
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
