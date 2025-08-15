package cl.telemodem.jdbcservice2.domain.procedures.sp;

import java.util.HashMap;
import java.util.Map;

import org.apache.calcite.sql.type.SqlTypeName;

import cl.telemodem.jdbcservice2.domain.types.ProcedureExecutor;

public class GetEnvProcedure extends ProcedureExecutor {
	public Object run(String envname) {
		return System.getenv().get(envname);  	 
    }

	@Override
	public String getComments() {
		return "Procedimiento para obtener el valor de una variable de ambiente cargada";
	}

	@Override
	public Map<String, SqlTypeName> getTypes() {
		//obtener los typos de los parametros de entrada en formato compatible con calcite
		Map<String, SqlTypeName> map = new HashMap<>();
		map.put("ENVNAME", SqlTypeName.VARCHAR);
		return map;
	}
}