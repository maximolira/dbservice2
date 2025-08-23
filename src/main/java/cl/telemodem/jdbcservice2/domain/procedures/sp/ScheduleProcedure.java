package cl.telemodem.jdbcservice2.domain.procedures.sp;

import java.util.HashMap;
import java.util.Map;

import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.context.ApplicationContext;

import cl.telemodem.jdbcservice2.domain.services.SchedulerService;
import cl.telemodem.jdbcservice2.domain.types.ProcedureExecutor;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;

public class ScheduleProcedure extends ProcedureExecutor {

    public Object run(String name, String cronStr, String sqlStr) {
    	if(this.hasPrivileges("SCHEDULE", "BASE")) {
        	ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
        	try {
                var service = appCtx.getBean("schedulerService", SchedulerService.class);
                service.scheduledStatement(name,sqlStr, cronStr);
                return true;
            } catch (Exception e) {
            	throw new RuntimeException(e.getMessage());
            }
        } else {
            return false;
        }
    }

	@Override
	public String getComments() {
		return "Scheduling a SQL Query";
	}

	@Override
	public Map<String, SqlTypeName> getTypes() {
		Map<String, SqlTypeName> map = new HashMap<>();
		map.put("NAME", SqlTypeName.VARCHAR);
		map.put("CRONSTR", SqlTypeName.VARCHAR);
		map.put("SQLSTR", SqlTypeName.VARCHAR);
		return map;
	}
}