package cl.telemodem.jdbcservice2.domain.core;

import java.util.*;
import java.util.function.Consumer;
import lombok.Getter;

public class QueryResultIterator implements Iterator<Map<String, Object>> {

    @Getter
    public static class ColumnMeta {
        private final String name;
        private final String type;
        private final int size;
        private final boolean nullable;

        public ColumnMeta(String name, String type, int size, boolean nullable) {
            this.name = name;
            this.type = type;
            this.size = size;
            this.nullable = nullable;
        }
    }

    private final List<Map<String, Object>> rows;
    private final List<ColumnMeta> metadata;
    private int currentIndex = 0;

    public QueryResultIterator(List<Map<String, Object>> rows, List<ColumnMeta> metadata) {
        this.rows = rows != null ? rows : new ArrayList<>();
        this.metadata = metadata != null ? metadata : new ArrayList<>();
    }

    @Override
    public boolean hasNext() {
        return currentIndex < rows.size();
    }

    @Override
    public Map<String, Object> next() {
        if (!hasNext()) {
            throw new NoSuchElementException();
        }
        return rows.get(currentIndex++);
    }

    public void forEachRemainingRow(Consumer<Map<String, Object>> action) {
        while (hasNext()) {
            action.accept(next());
        }
    }

    public List<ColumnMeta> getMetadata() {
        return Collections.unmodifiableList(metadata);
    }

    public List<String> getColumnNames() {
        List<String> names = new ArrayList<>();
        for (ColumnMeta m : metadata) {
            names.add(m.getName());
        }
        return names;
    }
    public List<Map<String, Object>> getMetadataAsList() {
        List<Map<String, Object>> metaList = new ArrayList<>();
        for (ColumnMeta col : this.metadata) {
            Map<String, Object> m = new HashMap<>();
            m.put("name", col.getName());
            m.put("type", col.getType());
            m.put("size", col.getSize());
            m.put("isNullable", col.isNullable());
            metaList.add(m);
        }
        return metaList;
    }
}
