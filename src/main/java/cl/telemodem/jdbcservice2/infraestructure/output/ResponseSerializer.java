package cl.telemodem.jdbcservice2.infraestructure.output;

import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.springframework.stereotype.Component;

import cl.telemodem.jdbcservice2.application.output.ResponseOutputPort;
import cl.telemodem.jdbcservice2.domain.core.QueryResultIterator;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.select.SelectItem;

@Component
public class ResponseSerializer implements ResponseOutputPort {
	
	public JSONObject build(QueryContextDTO dto) throws JSONException, SQLException, JSQLParserException {
	    JSONObject json = new JSONObject();
	    json.put("queryId", dto.getQueryId());
	    json.put("query", dto.getQuery());
	    json.put("owner", dto.getOwner());
	    json.put("status", dto.getStatus());
	    json.put("createdAt", dto.getCreatedAt() != null ? dto.getCreatedAt().getTime() : null);
	    json.put("endsAt", dto.getEndsAt() != null ? dto.getEndsAt().getTime() : null);
	    json.put("hasResultSet", dto.getHasResultSet());
	    if (dto.getResultIterator() != null && dto.getHasResultSet()) {
	        ResultSetMetaData metaData = dto.getResultIterator().getMetaData();
	        List<Map<String, Object>> resultArray = buildResultArrayFromIterator(dto.getResultIterator());
	        List<Map<String, Object>> metadataArray = buildMetadataArray(metaData, dto.getQuery().trim().toUpperCase());
	        json.put("resultArray", new JSONArray(resultArray));
	        json.put("metadataArray", new JSONArray(metadataArray));
	    } else {
	        json.put("resultArray", new JSONArray());
	        json.put("metadataArray", new JSONArray());
	    }
	    return json;
	}
	
	@Override
	public List<Map<String, Object>> getResultArray(QueryResultIterator resultIterator, Boolean hasResultSet) throws SQLException{
		if (resultIterator != null && hasResultSet) {
			return buildResultArrayFromIterator(resultIterator);
		} else {
			return new ArrayList<>();
		}
	}
	
	
	private List<Map<String, Object>> buildResultArrayFromIterator(QueryResultIterator iterator) throws SQLException {
	    List<Map<String, Object>> resultArray = new ArrayList<>();
	    while (iterator.hasNext()) {
	        Map<String, Object> row = new HashMap<>(iterator.next());
	        // Reemplazar "null" (String) por null real
	        row.replaceAll((k, v) -> "null".equals(v) ? null : v);
	        resultArray.add(row);
	    }
	    return resultArray;
	}

	
    private List<Map<String, Object>> buildMetadataArray(ResultSetMetaData metaData,String sql) throws SQLException, JSQLParserException {
    	List<Map<String, Object>> metadataArray = new ArrayList<Map<String, Object>>();
        int columnCount = metaData.getColumnCount();
        List<SelectItem<?>> selecteds = new ArrayList<>();
        try {
    		net.sf.jsqlparser.statement.Statement stmt1 = CCJSqlParserUtil.parse(sql);
        	Select sel = (Select) stmt1;
        	PlainSelect plainSelect = (PlainSelect) sel;
        	selecteds = plainSelect.getSelectItems();	
		} catch (Exception e) {
			e.printStackTrace();
		}
    	for (int i = 1; i <= columnCount; i++) {
        	Map<String, Object> columnInfo = new HashMap<String, Object>();
        	try {
        			SelectItem<?> item = selecteds.get(i - 1);
            		var alias = item.getAlias().getName();
            		columnInfo.put("name", alias);
			} catch (Exception e) {
					columnInfo.put("name", metaData.getColumnName(i));
			}
            columnInfo.put("type", metaData.getColumnTypeName(i));
            columnInfo.put("size", metaData.getColumnDisplaySize(i));
            columnInfo.put("isNullable", metaData.isNullable(i) == ResultSetMetaData.columnNullable);
            metadataArray.add(columnInfo);	
        	
        }
        return metadataArray;
    }
    
}
