package cl.telemodem.jdbcservice2.domain.types;

import java.util.Map;

import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.context.ApplicationContext;

import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.services.ProfileService;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;

public abstract class ProcedureExecutor {

	public abstract String getComments();
	public abstract Map<String,SqlTypeName> getTypes();
	
	public Boolean isExecuteEnabled(String objectName) {
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		var service =  appCtx.getBean("profileService", ProfileService.class);
		var cservice =  appCtx.getBean("engineService", EngineService.class);
		return service.isAbleTo("EXECUTE", objectName,cservice.getOwner().get());
	}
}
