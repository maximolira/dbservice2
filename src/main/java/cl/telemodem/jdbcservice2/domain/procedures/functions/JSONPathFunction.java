package cl.telemodem.jdbcservice2.domain.procedures.functions;

import java.util.HashMap;
import java.util.Map;
import org.apache.calcite.sql.type.SqlTypeName;
import com.jayway.jsonpath.JsonPath;
import cl.telemodem.jdbcservice2.domain.types.ProcedureExecutor;

public class JSONPathFunction extends ProcedureExecutor {
	
	public Object run(String jsontext,String jsonPath) {
		if((jsontext != null) && (jsonPath != null)) {
			return JsonPath.read(jsontext, jsonPath);
		} else {
			return null;
		}
		
    }

	@Override
	public String getComments() {
		return "funcion JSONPath para leer desde estructuras complejas";
	}

	@Override
	public Map<String, SqlTypeName> getTypes() {
		//obtener los typos de los parametros de entrada en formato compatible con calcite
		Map<String, SqlTypeName> map = new HashMap<>();
		map.put("JSONTEXT", SqlTypeName.VARCHAR);
		map.put("JSONPATH", SqlTypeName.VARCHAR);
		return map;
	}

	

}