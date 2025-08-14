package cl.telemodem.jdbcservice2.infraestructure.jdbc;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.sql.SQLException;
import java.util.stream.Collectors;

import org.json.JSONArray;
import org.json.JSONObject;

public class JDBCParser {

	static public JDBCResultSet parseResultSet(InputStream inputStream,String owner) throws SQLException {
	    try {
	        String jsonResponse = new BufferedReader(new InputStreamReader(inputStream))
	                .lines().collect(Collectors.joining("\n"));
	        System.out.println(jsonResponse);
	        JSONArray jsonArray = new JSONArray(jsonResponse);
	        JSONObject firstResult = jsonArray.getJSONObject(0);
	        var rv = new JDBCResultSet(firstResult.getJSONArray("resultArray"),firstResult.getJSONArray("metadataArray"),owner);
	        return rv;
	    } catch (Exception e) {
	        throw new SQLException("Error parsing ResultSet from JSON response", e);
	    }
	}
	
	static public String readErrorMessage(HttpURLConnection conn) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getErrorStream()))) {
            return reader.lines().collect(Collectors.joining("\n"));
        } catch (Exception e) {
            return "Unknown error";
        }
    }
	
	static public Integer readUpdateCount(InputStream inputStream) throws SQLException {
		String jsonResponse = new BufferedReader(new InputStreamReader(inputStream)).lines().collect(Collectors.joining("\n"));
		try {
			JSONArray jsonArray = new JSONArray(jsonResponse);
		    JSONObject firstResult = jsonArray.getJSONObject(0);
			if(firstResult.has("result")) {
				return firstResult.getJSONArray("result").length();
			} else {
				return firstResult.getJSONObject("updateInfo").getInt("rowsAffected");
			}
	    } catch (Exception e) {
	    	e.printStackTrace();
	    	return -1;
	    }
	}
}
