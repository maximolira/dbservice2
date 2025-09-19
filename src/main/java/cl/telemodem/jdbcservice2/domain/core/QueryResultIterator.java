package cl.telemodem.jdbcservice2.domain.core;

import java.sql.*;
import java.util.*;
import java.util.function.Consumer;

import lombok.extern.log4j.Log4j2;

@Log4j2
public class QueryResultIterator implements Iterator<Map<String, Object>> {
    private final List<ResultSet> results;
    private int currentIndex = 0;
    private ResultSet currentRs;
    private boolean hasNext;

    public QueryResultIterator(List<ResultSet> results) throws SQLException {
        if (results == null || results.isEmpty()) {
            throw new IllegalArgumentException("ResultSet list cannot be null or empty");
        }
        this.results = results;
        this.currentRs = results.get(currentIndex);
        this.hasNext = moveToNextAvailableRow();
    }

    private boolean moveToNextAvailableRow() throws SQLException {
        while (currentIndex < results.size()) {
            if (currentRs.next()) {
                return true;
            } else {
                // Pasar al siguiente ResultSet
                currentIndex++;
                if (currentIndex < results.size()) {
                    currentRs = results.get(currentIndex);
                }
            }
        }
        return false; // No más filas
    }

    @Override
    public boolean hasNext() {
        return hasNext;
    }

    @Override
    public Map<String, Object> next() {
        if (!hasNext) {
            throw new NoSuchElementException();
        }
        try {
            ResultSetMetaData meta = currentRs.getMetaData();
            Map<String, Object> row = new LinkedHashMap<>();
            for (int i = 1; i <= meta.getColumnCount(); i++) {
                row.put(meta.getColumnLabel(i).toUpperCase().trim(), currentRs.getObject(i));
            }
            hasNext = moveToNextAvailableRow();
            return row;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    /** Método auxiliar si quieres iterar con una lambda */
    public void forEachRemainingRow(Consumer<Map<String, Object>> action) {
        while (hasNext()) {
            action.accept(next());
        }
    }

    public ResultSetMetaData getMetaData() throws SQLException {
        return currentRs.getMetaData();
    }
}
