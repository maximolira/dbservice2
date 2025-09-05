package cl.telemodem.jdbcservice2.domain.procedures.functions;

import com.jayway.jsonpath.JsonPath;

public class JSONPathFunction {
	
	public Object run(String jsontext,String jsonPath) {
		if((jsontext != null && !jsontext.isBlank()) && (jsonPath != null && !jsonPath.isBlank())) {
			return JsonPath.read(jsontext, jsonPath);
		} else {
			return null;
		}
		
    }
	

}