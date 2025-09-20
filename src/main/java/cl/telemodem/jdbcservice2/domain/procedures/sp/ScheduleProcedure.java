package cl.telemodem.jdbcservice2.domain.procedures.sp;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.context.ApplicationContext;

import cl.telemodem.jdbcservice2.domain.core.QueryResultIterator;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.procedures.LogeableProcedure;
import cl.telemodem.jdbcservice2.domain.services.SchedulerService;
import cl.telemodem.jdbcservice2.domain.types.ProcedureExecutor;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;

public class ScheduleProcedure extends ProcedureExecutor implements LogeableProcedure {

	@Override
	public String getComments() {
		return "Scheduling a SQL Query";
	}

	@Override
	public LinkedHashMap<String, SqlTypeName> getTypes() {
		LinkedHashMap<String, SqlTypeName> map = new LinkedHashMap<>();
		map.put("NAME", SqlTypeName.VARCHAR);
		map.put("CRONSTR", SqlTypeName.VARCHAR);
		map.put("SQLSTR", SqlTypeName.VARCHAR);
		return map;
	}

	@Override
	public QueryResultIterator run(QueryContextDTO contextq, Map<String, Object> params,Long snapshot) {
		String name = params.get("NAME").toString();
		String sqlStr = params.get("SQLSTR").toString();
		String cronStr = params.get("CRONSTR").toString();
		if(this.hasPrivileges("SCHEDULE", "BASE")) {
        	ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
        	try {
                var service = appCtx.getBean("schedulerService", SchedulerService.class);
                service.scheduledStatement(name,sqlStr, cronStr);
                return new QueryResultIterator(
					    List.of(Map.of("OUTPUT_CODE", "OK")),
					    List.of(new QueryResultIterator.ColumnMeta("OUTPUT_CODE", "VARCHAR", 2, false))
				);
            } catch (Exception e) {
            	throw new RuntimeException(e.getMessage());
            }
        } else {
        	throw new IllegalArgumentException("not authorized");
        }
	}
}