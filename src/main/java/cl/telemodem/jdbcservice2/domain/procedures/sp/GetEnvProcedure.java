package cl.telemodem.jdbcservice2.domain.procedures.sp;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.calcite.sql.type.SqlTypeName;

import cl.telemodem.jdbcservice2.domain.core.QueryResultIterator;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.procedures.VolatileProcedure;
import cl.telemodem.jdbcservice2.domain.types.ProcedureExecutor;

public class GetEnvProcedure extends ProcedureExecutor implements VolatileProcedure {
	
	@Override
	public String getComments() {
		return "Procedimiento para obtener el valor de una variable de ambiente cargada";
	}

	@Override
	public LinkedHashMap<String, SqlTypeName> getTypes() {
		//obtener los typos de los parametros de entrada en formato compatible con calcite
		LinkedHashMap<String, SqlTypeName> map = new LinkedHashMap<>();
		map.put("ENVNAME", SqlTypeName.VARCHAR);
		return map;
	}

	@Override
	public QueryResultIterator run(QueryContextDTO contextq, Map<String, Object> params,Long snapshot) {
		try {
			String envname = params.get("ENVNAME").toString();
			String value = System.getenv(envname);
			if (value == null) {
				value = "";
			}
			return new QueryResultIterator(
				    List.of(Map.of("ENVNAME", value)),
				    List.of(new QueryResultIterator.ColumnMeta("ENVNAME", "VARCHAR", value.length(), false))
			);	
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
	}
}