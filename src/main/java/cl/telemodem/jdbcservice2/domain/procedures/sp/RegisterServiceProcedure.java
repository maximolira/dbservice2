package cl.telemodem.jdbcservice2.domain.procedures.sp;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.context.ApplicationContext;

import cl.telemodem.jdbcservice2.domain.core.QueryResultIterator;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.procedures.LogeableProcedure;
import cl.telemodem.jdbcservice2.domain.services.ExternalService;
import cl.telemodem.jdbcservice2.domain.types.ProcedureExecutor;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;

public class RegisterServiceProcedure extends ProcedureExecutor implements LogeableProcedure {

	@Override
	public String getComments() {
		return "Registrar un servicio de datos externo";
	}

	@Override
	public LinkedHashMap<String, SqlTypeName> getTypes() {
		LinkedHashMap<String, SqlTypeName> map = new LinkedHashMap<>();
		map.put("NAME", SqlTypeName.VARCHAR);
		map.put("URL", SqlTypeName.VARCHAR);
		map.put("USERNAME", SqlTypeName.VARCHAR);
		map.put("PASSWORD", SqlTypeName.VARCHAR);
		return map;
	}

	@Override
	public QueryResultIterator run(QueryContextDTO contextq, Map<String, Object> params,Long snapshot) {
		String name = params.get("NAME").toString();
		String jdbcUrl = params.get("URL").toString();
		String jdbcUser = params.get("USERNAME").toString();
		String jdbcPwd = params.get("PASSWORD").toString();
		Map<String,String> metadata = new HashMap<>();
        metadata.put("NAME", name);
        metadata.put("URL", jdbcUrl);
        metadata.put("USER", jdbcUser);
        metadata.put("PWD", jdbcPwd);
        if(this.hasPrivileges("REGISTER", "BASE")) {
        	ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
        	var service =  appCtx.getBean("externalService", ExternalService.class);
            service.registerDatasource(metadata);
            try {
            	return new QueryResultIterator(
					    List.of(Map.of("OUTPUT_CODE", "OK")),
					    List.of(new QueryResultIterator.ColumnMeta("OUTPUT_CODE", "VARCHAR", 2, false))
				);
			} catch (Exception e) {
				throw new RuntimeException(e);
			}	
        } else {
        	throw new IllegalArgumentException("UNAUTHORIZED");
        }
	}

}
