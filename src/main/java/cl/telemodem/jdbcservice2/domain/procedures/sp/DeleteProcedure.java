package cl.telemodem.jdbcservice2.domain.procedures.sp;

import java.util.HashMap;
import java.util.Map;
import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.context.ApplicationContext;
import cl.telemodem.jdbcservice2.domain.services.ProceduresService;
import cl.telemodem.jdbcservice2.domain.types.ProcedureExecutor;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;



public class DeleteProcedure  extends ProcedureExecutor  {
	public Object run(String owner,String procedureName) {
		if(this.hasPrivileges("DROP_PROCEDURE", owner.trim().toUpperCase())) {
			ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
			var service =  appCtx.getBean("proceduresService",ProceduresService.class);
			return service.dropProcedure(owner.trim().toUpperCase(),procedureName.trim().toUpperCase());	
		} else {
			throw new IllegalArgumentException("not authorized");
		}
	}

	@Override
	public String getComments() {
		return "obtiene el body de un procedure";
	}

	@Override
	public Map<String, SqlTypeName> getTypes() {
		Map<String, SqlTypeName> map = new HashMap<>();
		map.put("OWNER", SqlTypeName.VARCHAR);
		map.put("PROCEDURENAME", SqlTypeName.VARCHAR);
		return map;
	}
}
