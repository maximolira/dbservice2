package cl.telemodem.jdbcservice2.domain.services;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import lombok.extern.log4j.Log4j2;

@Log4j2
@Service
public class ProfileService {
	
	@Value("${default.credentials.username}")
	private String defaultUsername;

	private List<Map<String,String>> permisos = new ArrayList<>(); //snapshot
	
	public void initialSetup() {
		log.info("starting initial setup");
		
		this.addPrivilege("SELECT", "BASE", defaultUsername.toUpperCase());
		this.addPrivilege("MAKE", "BASE", defaultUsername.toUpperCase());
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
	public void addPrivilege(String privilege,String on,String to) {
    	Map<String,String> permisos = new HashMap<String,String>();
		permisos.put("PRIVILEGE", privilege);
		permisos.put("ON", on);
		permisos.put("TO", to);
		this.permisos.add(permisos);
	} 
	
	public Boolean isAbleTo(String privilege,String on,String to) {
		var list = this.permisos.stream().filter(e-> { 
			return e.get("PRIVILEGE").toString().equals(privilege) && e.get("ON").toString().equals(on.toUpperCase()) && e.get("TO").toString().equals(to); }).collect(Collectors.toList());
		return list.size() > 0;	
	}
	public void removePrivilege(String privilege, String on, String to) {
	    for (Iterator<Map<String, String>> iterator = this.permisos.iterator(); iterator.hasNext(); ) {
	        Map<String, String> permiso = iterator.next();
	        boolean match = (privilege == null || privilege.equals(permiso.get("PRIVILEGE")))
	                     && (on == null || on.equals(permiso.get("ON")))
	                     && (to == null || to.equals(permiso.get("TO")));
	        if (match) {
	            iterator.remove();
	        }
	    }
	}
	public List<Map<String,String>> getPrivileges(){
    	return this.permisos;
    }
	

}
