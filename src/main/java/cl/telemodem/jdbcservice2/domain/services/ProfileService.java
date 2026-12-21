package cl.telemodem.jdbcservice2.domain.services;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;
import lombok.extern.log4j.Log4j2;

@Log4j2
@Service
public class ProfileService {
	
	@Value("${default.credentials.username}")
	private String defaultUsername;

	@Autowired
	private EngineService engine;
	
	public void initialSetup() {
		log.info("starting initial setup");
		this.addPrivilege("SELECT", "BASE", defaultUsername.toUpperCase());
		this.addPrivilege("SELECT", "INFORMATION_SCHEMA", defaultUsername.toUpperCase());
		this.addPrivilege("MAKE", "BASE", defaultUsername.toUpperCase());
		this.addPrivilege("SCHEDULE", "BASE", defaultUsername.toUpperCase());
		this.addPrivilege("EXECUTE", "BASE", defaultUsername.toUpperCase());
		this.addPrivilege("COMPACT", "BASE", defaultUsername.toUpperCase());
		this.addPrivilege("REGISTER", "BASE", defaultUsername.toUpperCase());
		this.addPrivilege("CREATE_API_KEY", "BASE", defaultUsername.toUpperCase());
		this.addPrivilege("SELECT", defaultUsername.toUpperCase(), defaultUsername.toUpperCase());
		this.addPrivilege("CREATE", defaultUsername.toUpperCase(), defaultUsername.toUpperCase());
		this.addPrivilege("DROP", defaultUsername.toUpperCase(), defaultUsername.toUpperCase());
		this.addPrivilege("INSERT", defaultUsername.toUpperCase(), defaultUsername.toUpperCase());
		this.addPrivilege("DELETE", defaultUsername.toUpperCase(), defaultUsername.toUpperCase());
		this.addPrivilege("UPDATE", defaultUsername.toUpperCase(), defaultUsername.toUpperCase());
		this.addPrivilege("ALTER", defaultUsername.toUpperCase(), defaultUsername.toUpperCase());
		this.addPrivilege("GRANT", defaultUsername.toUpperCase(), defaultUsername.toUpperCase());
		this.addPrivilege("REVOKE", defaultUsername.toUpperCase(), defaultUsername.toUpperCase());
		this.addPrivilege("DESCRIBE", defaultUsername.toUpperCase(), defaultUsername.toUpperCase());
		this.addPrivilege("CREATE_PROCEDURE", defaultUsername.toUpperCase(), defaultUsername.toUpperCase());
		this.addPrivilege("DROP_PROCEDURE", defaultUsername.toUpperCase(), defaultUsername.toUpperCase());
		this.addPrivilege("EXECUTE", defaultUsername.toUpperCase(), defaultUsername.toUpperCase());
	}
	private void addPrivilege(String privilege,String on,String to) {
    	Map<String,String> permisos = new HashMap<String,String>();
		permisos.put("PRIVILEGE", privilege);
		permisos.put("ON", on);
		permisos.put("TO", to);
		JdbcSchema schema = engine.getAllSchemas().get(on.toUpperCase().trim());
		schema.getPermisos().add(permisos);
	}
	
	public void addPrivilege(String privilege,String on,String to, Long offset) {
    	Map<String,String> permisos = new HashMap<String,String>();
		permisos.put("PRIVILEGE", privilege);
		permisos.put("ON", on);
		permisos.put("TO", to);
		JdbcSchema schema = engine.getAllSchemas().get(on.toUpperCase().trim());
		schema.setLastReadOffset(offset);
		schema.getPermisos().add(permisos);
		engine.getAllSchemas().put(on.toUpperCase().trim(), schema);
	} 
	
	public Boolean isAbleTo(String privilege, String on, String to) {
	    // Si viene "BASE.TABLA", me quedo solo con "BASE"
	    String schemaName1 = on.contains(".") ? on.substring(0, on.indexOf(".")) : on;
	    final String schemaName = schemaName1.toUpperCase().trim();

	    JdbcSchema schema = engine.getAllSchemas().get(schemaName);
	    if (schema == null) {
	        return false; // no existe el schema
	    }

	    List<Map<String, String>> permisos = schema.getPermisos();
	    for (Map<String, String> permiso : permisos) {
	        String permPrivilege = permiso.get("PRIVILEGE");
	        String permOn = permiso.get("ON");
	        String permTo = permiso.get("TO");

	        if (privilege.equals(permPrivilege)
	                && schemaName.equals(permOn != null ? permOn.toUpperCase() : null)
	                && to.equals(permTo)) {
	            return true;
	        }
	    }

	    return false;
	}

	public void removePrivilege(String privilege, String on, String to,Long offset) {
		JdbcSchema schema = engine.getAllSchemas().get(on.toUpperCase().trim());
		for (Iterator<Map<String, String>> iterator = schema.getPermisos().iterator(); iterator.hasNext(); ) {
	        Map<String, String> permiso = iterator.next();
	        boolean match = (privilege == null || privilege.equals(permiso.get("PRIVILEGE")))
	                     && on.equals(permiso.get("ON"))
	                     && (to == null || to.equals(permiso.get("TO")));
	        if (match) {
	            iterator.remove();
	        }
	    }
		schema.setLastReadOffset(offset);
		engine.getAllSchemas().put(on.toUpperCase().trim(), schema);
	}
	public List<Map<String,String>> getPrivileges(){
		List<Map<String,String>> list = new ArrayList<>();
		var schemaNames = engine.getAllSchemas().keySet();
    	for (Iterator<String> iterator = schemaNames.iterator(); iterator.hasNext();) {
			 String name = iterator.next();
			 list.addAll(engine.getAllSchemas().get(name).getPermisos());
		}
    	return list;
    }
	

}
