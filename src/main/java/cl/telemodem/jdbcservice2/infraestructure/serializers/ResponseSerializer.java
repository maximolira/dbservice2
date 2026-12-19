package cl.telemodem.jdbcservice2.infraestructure.serializers;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.springframework.stereotype.Component;

import cl.telemodem.jdbcservice2.application.output.ResponseOutputPort;
import cl.telemodem.jdbcservice2.domain.core.QueryResultIterator;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;

@Component
public class ResponseSerializer implements ResponseOutputPort {

    public JSONObject build(QueryContextDTO dto) throws JSONException, SQLException {
        JSONObject json = new JSONObject();
        json.put("queryId", dto.getQueryId());
        json.put("query", dto.getQuery());
        json.put("owner", dto.getOwner());
        json.put("hasResultSet", dto.getHasResultSet());

        if (dto.getResultIterator() != null && Boolean.TRUE.equals(dto.getHasResultSet())) {
            List<Map<String, Object>> resultArray = getResultArray(dto.getResultIterator(), dto.getHasResultSet());
            List<Map<String, Object>> metadataArray = dto.getResultIterator().getMetadataAsList();

            json.put("resultArray", new JSONArray(resultArray));
            json.put("metadataArray", new JSONArray(metadataArray));
        } else {
        	String queryText = dto.getQuery() != null ? dto.getQuery().trim().toUpperCase() : "";
        	Map<String, Integer> autonumbers = dto.getAutonumbers();
        	if(queryText.startsWith("INSERT") && autonumbers != null) {
        		List<Map<String, Integer>> copy = List.of(autonumbers);
        		json.put("resultArray", new JSONArray(copy));
        		var cols = autonumbers.keySet();
        		List<Map<String, Object>> metaList = new ArrayList<>();
        		for (Iterator<String> iterator = cols.iterator(); iterator.hasNext();) {
					String column = iterator.next();
					Map<String, Object> m = new HashMap<>();
		            m.put("name", column);
		            m.put("type", "INTEGER");
		            m.put("size", 11);
		            m.put("isNullable", false);
		            metaList.add(m);
				}
                json.put("metadataArray", new JSONArray(metaList));
        	} else {
        		json.put("resultArray", new JSONArray());
                json.put("metadataArray", new JSONArray());	
        	}
        }

        return json;
    }

    @Override
    public List<Map<String, Object>> getResultArray(QueryResultIterator resultIterator, Boolean hasResultSet) throws SQLException {
        List<Map<String, Object>> resultArray = new ArrayList<>();
        if (resultIterator != null && hasResultSet) {
            resultIterator.forEachRemainingRow(row -> {
                Map<String, Object> copy = new HashMap<>(row);
                copy.replaceAll((k, v) -> { //y agregar esto
                    if (v == null || "null".equals(v)) {
                        return JSONObject.NULL;
                    }
                    return v;
                });
                //copy.replaceAll((k, v) -> "null".equals(v) ? null : v); //comentar esto entonces
                resultArray.add(copy);
            });
        }
        return resultArray;
    }
}
