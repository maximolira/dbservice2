package cl.telemodem.jdbcservice2.domain.core;

import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;

public class QueryContextConfiguration {
	
    private static final ThreadLocal<QueryContextDTO> originalQuery = new ThreadLocal<>();

    public static void setQuery(QueryContextDTO query) {
        originalQuery.set(query);
    }

    public static QueryContextDTO getQuery() {
        return originalQuery.get();
    }

}
