package cl.telemodem.jdbcservice2.domain.core;

import org.apache.calcite.linq4j.Enumerator;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;

public class StreamingEnumerator implements Enumerator<Object[]> {

    private final List<Map<String, Object>> data;
    private final List<String> columns;
    private final int chunkSize;

    private int globalIndex = 0; // índice absoluto en data
    private List<Map<String, Object>> buffer = new ArrayList<>();
    private int bufferIndex = -1;
    private Object[] currentRow;

    public StreamingEnumerator(List<Map<String, Object>> data, List<String> columns, int chunkSize) {
        this.data = data;
        this.columns = columns;
        this.chunkSize = chunkSize;
    }

    private void loadNextChunk() {
        buffer.clear();
        if (globalIndex >= data.size()) return;

        int endIndex = Math.min(globalIndex + chunkSize, data.size());
        buffer.addAll(data.subList(globalIndex, endIndex));
        globalIndex = endIndex;
        bufferIndex = -1;
    }

    @Override
    public Object[] current() {
        return currentRow;
    }

    @Override
    public boolean moveNext() {
        bufferIndex++;
        if (bufferIndex >= buffer.size()) {
            loadNextChunk();
            if (buffer.isEmpty()) return false;
            bufferIndex++;
        }

        Map<String, Object> rowMap = buffer.get(bufferIndex);
        currentRow = new Object[columns.size()];
        for (int i = 0; i < columns.size(); i++) {
            String col = columns.get(i).toUpperCase();
            currentRow[i] = rowMap.get(col);
        }
        return true;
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
