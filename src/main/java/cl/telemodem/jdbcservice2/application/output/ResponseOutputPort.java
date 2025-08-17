package cl.telemodem.jdbcservice2.application.output;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import cl.telemodem.jdbcservice2.domain.core.QueryResultIterator;

public interface ResponseOutputPort {

	public List<Map<String, Object>> getResultArray(QueryResultIterator resultIterator, Boolean hasResultSet) throws SQLException;
}
