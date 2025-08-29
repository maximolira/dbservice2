package cl.telemodem.jdbcservice2.domain.core;

import org.apache.calcite.linq4j.Enumerator;

import cl.telemodem.jdbcservice2.domain.types.MutableTable;

import java.util.List;
import java.util.Map;
import java.util.ArrayList;

public class StreamingEnumerator implements Enumerator<Object[]> {

    private final MutableTable mutableTable;;
    private final List<String> columns;
    private final int chunkSize;
    private final Long snapshotId;
    private int globalIndex = 0; // índice absoluto en data
    private List<Map<String, Object>> buffer = new ArrayList<>();
    private int bufferIndex = -1;
    private Object[] currentRow;
    private String lastMvccRowId = "";;

    public StreamingEnumerator(MutableTable mutableTable, List<String> columns, int chunkSize, Long snapshotId) {
        this.mutableTable = mutableTable;
        this.columns = columns;
        this.chunkSize = chunkSize;
        this.snapshotId = snapshotId;
    }

    private void loadNextChunk() {
       	buffer = mutableTable.handleSelect(columns, globalIndex, chunkSize,snapshotId);
        globalIndex += buffer.size();
    }

    @Override
    public Object[] current() {
        return currentRow;
    }

    @Override
    public boolean moveNext() {
        bufferIndex++;
        if (bufferIndex > chunkSize || bufferIndex == 0) {
            loadNextChunk();
            if (buffer.isEmpty()) return false;
        } 
        if(bufferIndex < buffer.size()) {
        	Map<String, Object> rowMap = buffer.get(bufferIndex);
        	if(lastMvccRowId.equals(rowMap.get("mvcc_row_id"))) {
        		return false;
        	}
        	lastMvccRowId = rowMap.get("mvcc_row_id").toString();
        	currentRow = new Object[columns.size()];
            for (int i = 0; i < columns.size(); i++) {
                String col = columns.get(i).toUpperCase();
                currentRow[i] = rowMap.get(col);
            }
            return true;
		} else {
			return moveNext();
		}
        
        
    }

    
    
    
    
    
    
    @Override
    public void reset() {
        globalIndex = 0;
        buffer.clear();
        bufferIndex = -1;
        currentRow = null;
    }

    @Override
    public void close() {
        buffer.clear();
    }
}
