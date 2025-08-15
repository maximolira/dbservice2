package cl.telemodem.jdbcservice2.domain.model;

import java.security.SecureRandom;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import cl.telemodem.jdbcservice2.domain.core.QueryResultIterator;
import lombok.Data;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.select.SelectItem;

@Data
public class QueryContextDTO {
	private String queryId;
	private String query;
	private String owner;
	private String status;
	private Date createdAt;
	private Date endsAt;
	private QueryResultIterator resultIterator; // Nuevo
	private Map<String,Object> updateInfo;
	private boolean hasResultSet;
	
	
	public QueryContextDTO(String query, String owner) {
		this.queryId = this.generateRandomString(10);
		this.query = query;
		this.owner = owner;
		this.createdAt = new Date();
		this.status = "CREATED";
		this.hasResultSet=false;
		this.updateInfo = new HashMap<String,Object>();
	}
	
	private static final String CHARACTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
    private static final SecureRandom RANDOM = new SecureRandom();
	public String generateRandomString(int length) {
        StringBuilder result = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            int index = RANDOM.nextInt(CHARACTERS.length());
            result.append(CHARACTERS.charAt(index));
        }
        return result.toString();
    }
	public JSONObject toJson() throws JSONException, SQLException, JSQLParserException {
	    JSONObject json = new JSONObject();
	    json.put("queryId", this.queryId);
	    json.put("query", this.query);
	    json.put("owner", this.owner);
	    json.put("status", this.status);
	    json.put("createdAt", this.createdAt != null ? this.createdAt.getTime() : null);
	    json.put("endsAt", this.endsAt != null ? this.endsAt.getTime() : null);
	    json.put("hasResultSet", this.hasResultSet);
	    json.put("updateInfo", new JSONObject(this.updateInfo));
	    if (this.resultIterator != null && this.hasResultSet) {
	        ResultSetMetaData metaData = this.resultIterator.getMetaData();
	        List<Map<String, Object>> resultArray = buildResultArrayFromIterator(this.resultIterator);
	        List<Map<String, Object>> metadataArray = buildMetadataArray(metaData, query.trim().toUpperCase());
	        json.put("resultArray", new JSONArray(resultArray));
	        json.put("metadataArray", new JSONArray(metadataArray));
	    } else {
	        json.put("resultArray", new JSONArray());
	        json.put("metadataArray", new JSONArray());
	    }
	    return json;
	}
	
	public List<Map<String, Object>> getResultArray() throws SQLException{
		if (this.resultIterator != null && this.hasResultSet) {
			return buildResultArrayFromIterator(this.resultIterator);
		} else {
			return new ArrayList<>();
		}
	}
	
	public void finish() {
		this.status = "RESOLVED";
		this.endsAt = new Date();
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
    
    public void setRowsAffected(Integer numRows) {
    	updateInfo.put("rowsAffected", numRows);
    }
}
