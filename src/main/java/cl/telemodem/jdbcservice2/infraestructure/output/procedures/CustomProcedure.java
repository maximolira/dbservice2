package cl.telemodem.jdbcservice2.infraestructure.output.procedures;

import java.util.Map;
import java.util.HashMap;
import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.context.ApplicationContext;

import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.Multimap;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.types.ProcedureExecutor;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;
import lombok.extern.log4j.Log4j2;

@Log4j2
public class CustomProcedure extends ProcedureExecutor {

    private String owner;
    private String name;
    private String body;
    private String comment;

    public CustomProcedure(String owner, String name, String body) {
        this.owner = owner;
        this.name = name;
        this.body = body;
    }

    public Object run() {
        log.info("Executing stored procedure {}.{}",owner, name);
        ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
        var service = appCtx.getBean("engineService", EngineService.class);
        
        if (this.hasPrivileges("EXECUTE", this.owner.trim().toUpperCase())) {
	        var sqlStatements = service.parseSQLStatements(body);
	        Multimap<Integer,QueryContextDTO> context = ArrayListMultimap.create();
	        for (int i = 0; i < sqlStatements.length; i++) {
	        	String originalSql = sqlStatements[i];
	        	var returnv = service.executeStatements(originalSql, service.getOwner().get());
	        	context.put(i, returnv);
			}
	        Map<String, Object> returnObj = new HashMap<>();
	        returnObj.put("updateInfo", 0);
	        return returnObj; 
        } else {
        	throw new IllegalArgumentException("not authorized");
        }
    }

    
    public String getBody() {
        return body;
    }

    public void setBody(String body) {
        this.body = body;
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
