package cl.telemodem.jdbcservice2.domain.procedures.sp;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.context.ApplicationContext;

import cl.telemodem.jdbcservice2.domain.core.QueryResultIterator;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.procedures.LogeableProcedure;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.services.ExternalService;
import cl.telemodem.jdbcservice2.domain.types.ProcedureExecutor;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;

public class CreateApiKeyProcedure extends ProcedureExecutor implements LogeableProcedure {
	

	@Override
	public String getComments() {
		return "Crea una api key funcional para usar la api rest.";
	}

	@Override
	public LinkedHashMap<String, SqlTypeName> getTypes() {
		LinkedHashMap<String, SqlTypeName> map = new LinkedHashMap<>();
		map.put("NAME", SqlTypeName.VARCHAR);
		map.put("SCHEMA", SqlTypeName.VARCHAR);
		return map;
	}

	@Override
	public QueryResultIterator run(QueryContextDTO contextq, Map<String, Object> params,Long snapshot) {
		String name = params.get("NAME").toString();
		String schemaName = params.get("SCHEMA").toString();
		if(this.hasPrivileges("CREATE_API_KEY", "BASE")) {
			ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
			var external =  appCtx.getBean("externalService", ExternalService.class);
			var engine =  appCtx.getBean("engineService", EngineService.class);
			var schemaObj = engine.getAllSchemas().get(schemaName.trim().toUpperCase());
			if(schemaObj == null) {
				throw new IllegalArgumentException("schema not exists");
			}
			external.createApiKey(name,schemaName);
			try {
				return new QueryResultIterator(
					    List.of(Map.of("OUTPUT_CODE", "OK")),
					    List.of(new QueryResultIterator.ColumnMeta("OUTPUT_CODE", "VARCHAR", 2, false))
				);	
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		} else {
			throw new IllegalArgumentException("not authorized");
		}
		
		
	}
}