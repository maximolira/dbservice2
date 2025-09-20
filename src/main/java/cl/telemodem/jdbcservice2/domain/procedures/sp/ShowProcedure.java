package cl.telemodem.jdbcservice2.domain.procedures.sp;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.context.ApplicationContext;
import cl.telemodem.jdbcservice2.domain.core.QueryResultIterator;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.procedures.VolatileProcedure;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.services.ProceduresService;
import cl.telemodem.jdbcservice2.domain.types.ProcedureExecutor;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;



public class ShowProcedure  extends ProcedureExecutor implements VolatileProcedure {
	
	@Override
	public String getComments() {
		return "describe a procedure";
	}

	@Override
	public LinkedHashMap<String, SqlTypeName> getTypes() {
		LinkedHashMap<String, SqlTypeName> map = new LinkedHashMap<>();
		map.put("OWNER", SqlTypeName.VARCHAR);
		map.put("PROCEDURENAME", SqlTypeName.VARCHAR);
		return map;
	}

	@Override
	public QueryResultIterator run(QueryContextDTO contextq, Map<String, Object> params,Long snapshot) {
		String owner = params.get("OWNER").toString();
		String procedureName = params.get("PROCEDURENAME").toString();
		if(this.hasPrivileges("DESCRIBE", owner.trim().toUpperCase())) {
			ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
			var service =  appCtx.getBean("proceduresService",ProceduresService.class);
			var cservice =  appCtx.getBean("engineService", EngineService.class);
			var mapprocedures = service.getProcedure(cservice.getAllSchemas(),owner,procedureName);
			try {
				return new QueryResultIterator(
					    List.of(Map.of("DESCRIBE", mapprocedures)),
					    List.of(new QueryResultIterator.ColumnMeta("DESCRIBE", "VARCHAR", mapprocedures.length(), false))
				);
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		} else {
			throw new IllegalArgumentException("not authorized");
		}
	}
}
