package cl.telemodem.jdbcservice2.infraestructure.jdbc;

import java.sql.SQLException;
import org.json.JSONArray;
import org.json.JSONObject;

import lombok.extern.log4j.Log4j2;

@Log4j2
public class JDBCParser {

	static public JDBCResultSet parseResultSet(String jsonResponse,String owner) throws SQLException {
	    try {
	        System.out.println(jsonResponse);
	        JSONArray jsonArray = new JSONArray(jsonResponse);
	        JSONObject firstResult = jsonArray.getJSONObject(0);
	        var rv = new JDBCResultSet(firstResult.getJSONArray("resultArray"),firstResult.getJSONArray("metadataArray"),owner);
	        return rv;
	    } catch (Exception e) {
	        throw new SQLException("Error parsing ResultSet from JSON response", e);
	    }
	}
	
	
	static public Integer readUpdateCount(String jsonResponse) throws SQLException {
		try {
			JSONArray jsonArray = new JSONArray(jsonResponse);
		    JSONObject firstResult = jsonArray.getJSONObject(0);
		    log.info("primer resultado::{}",firstResult);
		    if(firstResult.has("result")) {
				return firstResult.getJSONArray("result").length();
			} else if(firstResult.has("error")) { 
				throw new SQLException("Error in server", firstResult.getString("error"));
			} else if(firstResult.has("updateInfo")) {
				return firstResult.getJSONObject("updateInfo").getInt("rowsAffected");
			} else {
				return firstResult.getJSONArray("resultArray").length();
			}
	    } catch (Exception e) {
	    	e.printStackTrace();
	    	return -1;
	    }
	}
}
