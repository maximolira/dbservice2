package cl.telemodem.jdbcservice2.domain.services;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.Map;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import cl.telemodem.jdbcservice2.application.input.SessionPort;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;

@Service
public class SessionService implements SessionPort{

	@Autowired
	private EngineService engine;
	
	@Autowired
	private ProfileService pservice;
	
	@Override
	public JSONObject getSession(String t) {
		byte[] decodedBytes = Base64.getDecoder().decode(t);
        String decodedString = new String(decodedBytes, StandardCharsets.UTF_8);
        return new JSONObject(decodedString);
	}
	
	@Override
	public Boolean validate(String t, Map<String, JdbcSchema> schemas) {
		try {
            JSONObject jsonObject = this.getSession(t);
            Boolean found = false;
            JdbcSchema userSchema = null;
            for (Map.Entry<String, JdbcSchema> entry : schemas.entrySet()) {
				if(jsonObject.getString("username").trim().toUpperCase().equals(entry.getKey())) {
					found = true;
					userSchema = entry.getValue();
					break;
				}
			}
            if(found) {
            	String pkstr = calculateHash(userSchema.getPwd()) + jsonObject.getString("private_key");
	            String hashHex = this.calculateHash(pkstr);
	            String hashHexCh = this.calculateHash(jsonObject.getString("challenge"));
	            String combinedData = hashHex + hashHexCh;
	            String hashHexCombined = calculateHash(combinedData);
	            if(jsonObject.getString("blind_signature").equals(hashHexCombined)){
	            	return true;
	            } else {
	            	return false;
	            }
            } else {
            	return false;	
            }
		} catch (Exception e) {
			e.printStackTrace();
			return false;	
		}
	}
	private String calculateHash(String input) throws NoSuchAlgorithmException {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] hashBytes = digest.digest(input.getBytes(StandardCharsets.UTF_8));
        StringBuilder hexString = new StringBuilder();
        for (byte hashByte : hashBytes) {
            String hex = Integer.toHexString(0xff & hashByte);
            if (hex.length() == 1) {
                hexString.append('0');
            }
            hexString.append(hex);
        }
        return hexString.toString();
	}
	
	public void createUser(QueryContextDTO query) {
	   String createUser = query.getQuery();
	   String[] tokens = createUser.split("\\s+");
	   if (tokens.length < 6 || !"CREATE".equalsIgnoreCase(tokens[0]) || !"USER".equalsIgnoreCase(tokens[1])) {
	        throw new IllegalArgumentException("Invalid CREATE USER command");
	   }
	   String defaultUsername = tokens[2]; // TESTUSER
	   String defaultPwd = createUser.substring(createUser.indexOf("IDENTIFIED BY") + 13).trim().replaceAll("'", "");
	   JdbcSchema defaultSchema = new JdbcSchema() {};
	   defaultSchema.setName(defaultUsername.toUpperCase());
	   defaultSchema.setPwd(defaultPwd);
	   if(!engine.getAllSchemas().containsKey(defaultUsername.toUpperCase())) {
		   engine.getAllSchemas().put(defaultUsername.toUpperCase(), defaultSchema);	
	   } else {
	      	throw new IllegalArgumentException("USER ALREADY EXISTS");
	   }
	   var schemaPlus = engine.getCalciteConnection().getRootSchema();
	   schemaPlus.add(defaultUsername.toUpperCase(), defaultSchema);
	   this.pservice.addPrivilege("GRANT", defaultUsername.toUpperCase().trim(), engine.getOwner().get());
       query.setRowsAffected(1);
	}

	public void dropUser(QueryContextDTO query) {
	   String dropuserStatement = query.getQuery();
	   String[] tokens = dropuserStatement.split("\\s+");
	   String username = tokens[2].trim().toUpperCase();
	   if (tokens.length != 3 || !"DROP".equalsIgnoreCase(tokens[0]) || !"USER".equalsIgnoreCase(tokens[1])) {
		  throw new IllegalArgumentException("Invalid DROP USER command");
	   }
	   if (engine.getAllSchemas().containsKey(username)) {
		   engine.getAllSchemas().remove(username);
		   query.setRowsAffected(1);
	   } else {
		   throw new IllegalArgumentException("USER NOT EXISTS");
	   }
	   this.pservice.removePrivilege(null,username,null );
	   this.pservice.removePrivilege(null,null,username );
	}


}
