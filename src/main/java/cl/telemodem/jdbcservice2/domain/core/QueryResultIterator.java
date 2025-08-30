package cl.telemodem.jdbcservice2.domain.core;

import java.sql.*;
import java.util.*;
import java.util.function.Consumer;

import lombok.extern.log4j.Log4j2;

@Log4j2
public class QueryResultIterator implements Iterator<Map<String, Object>> {
    private final ResultSet rs;
    private boolean hasNext;

    public QueryResultIterator(ResultSet rs) throws SQLException {
        this.rs = rs;
        this.hasNext = rs.next(); // posiciona en la primera fila
    }

    @Override
    public boolean hasNext() {
        return hasNext;
    }

    @Override
    public Map<String, Object> next() {
        try {
            ResultSetMetaData meta = rs.getMetaData();
            Map<String, Object> row = new LinkedHashMap<>();
            for (int i = 1; i <= meta.getColumnCount(); i++) {
            	log.error(meta.getColumnLabel(i).toUpperCase().trim());
                row.put(meta.getColumnLabel(i).toUpperCase().trim(), rs.getObject(i));
            }
            hasNext = rs.next();
            return row;
        } catch (SQLException e) {
        	
            throw new RuntimeException(e);
        }
    }

    
    /** Método auxiliar si quieres iterar con una lambda */
    public void forEachRemainingRow(Consumer<Map<String,Object>> action) {
        while (hasNext()) {
            action.accept(next());
        }
    }
    public ResultSetMetaData getMetaData() throws SQLException {
        return rs.getMetaData();
    }
}
