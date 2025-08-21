package cl.telemodem.jdbcservice2.infraestructure.output.procedures;

import java.util.Map;
import java.util.Date;
import java.util.HashMap;
import java.util.List;

import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.context.ApplicationContext;

import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.Multimap;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.types.ProcedureExecutor;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.log4j.Log4j2;

@Log4j2
public class CustomProcedure extends ProcedureExecutor {

	@Getter
	@Setter
    private String owner;
	@Getter
	@Setter
    private String name;
	
	@Getter
	@Setter
    private String body;
    
	private String comment;

    public Object run(QueryContextDTO contextq) {
        log.info("Executing stored procedure {}.{}",owner, name);
        ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
        var service = appCtx.getBean("engineService", EngineService.class);
        if (this.hasPrivileges("EXECUTE", this.owner.trim().toUpperCase())) {
	        var sqlStatements = service.parseSQLStatements(body);
	        Multimap<Integer,QueryContextDTO> context = ArrayListMultimap.create();
	        Long snapshot = new Date().getTime();
	        for (int i = 0; i < sqlStatements.length; i++) {
	        	String originalSql = sqlStatements[i]; 	
	        	List<QueryContextDTO> returnv = service.executeStatements(originalSql, service.getOwner().get(), snapshot);
	        	context.putAll(i, returnv);
			}
	        Map<String, Object> returnObj = new HashMap<>();
	        returnObj.put("updateInfo", 0);
	        return returnObj; 
        } else {
        	throw new IllegalArgumentException("not authorized");
        }
    }

	@Override
	public String getComments() {
		return this.comment;
	}

	@Override
	public Map<String, SqlTypeName> getTypes() {
		return new HashMap<>();
	}
}
