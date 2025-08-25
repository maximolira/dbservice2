package cl.telemodem.jdbcservice2.domain.types;

import java.util.HashMap;
import java.util.Map;

import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.context.ApplicationContext;

import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.services.ProfileService;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;
import lombok.Getter;
import lombok.Setter;

public abstract class ProcedureExecutor {

	
	
	public abstract String getComments();
	public abstract Map<String,SqlTypeName> getTypes();
	
	public Boolean hasPrivileges(String privilege,String schema) {
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		var service =  appCtx.getBean("profileService", ProfileService.class);
		var cservice =  appCtx.getBean("engineService", EngineService.class);
		return service.isAbleTo(privilege, schema,cservice.getOwner().get());
	}
	
	
	/*public Boolean isExecuteEnabled(String objectName) {
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		var service =  appCtx.getBean("profileService", ProfileService.class);
		var cservice =  appCtx.getBean("engineService", EngineService.class);
		return service.isAbleTo("EXECUTE", objectName,cservice.getOwner().get());
	}
	
	public Boolean isDropProcedureEnabled(String objectName) {
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		var service =  appCtx.getBean("profileService", ProfileService.class);
		var cservice =  appCtx.getBean("engineService", EngineService.class);
		return service.isAbleTo("DROP_PROCEDURE", objectName,cservice.getOwner().get());
	}*/
}
