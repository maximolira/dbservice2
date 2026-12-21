package cl.telemodem.jdbcservice2.domain.services;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.Iterator;
import java.util.Map;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import cl.telemodem.jdbcservice2.application.input.SessionPort;
import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;

@Service
public class SessionService implements SessionPort{

	@Autowired
	private EngineService engine;
	
	@Autowired
	private ProfileService pservice;
	
	@Autowired
	private ExternalService external;
	
	@Override
	public JSONObject getSession(String t) {
		byte[] decodedBytes = Base64.getDecoder().decode(t);
        String decodedString = new String(decodedBytes, StandardCharsets.UTF_8);
        return new JSONObject(decodedString);
	}
	
	@SuppressWarnings("null")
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
	
	public void createUser(String username, String pwd, String owner, Long offset) {
	   JdbcSchema defaultSchema = new JdbcSchema();
	   defaultSchema.setName(username.toUpperCase());
	   defaultSchema.setPwd(pwd);
	   defaultSchema.setLastReadOffset(offset);
	   engine.getAllSchemas().put(username.toUpperCase(), defaultSchema);
	   var schemaPlus = engine.getCalciteConnection().getRootSchema();
	   schemaPlus.add(username.toUpperCase(), defaultSchema);
	   this.pservice.addPrivilege("GRANT", username.toUpperCase().trim(), owner,offset);
	   this.pservice.addPrivilege("SELECT","BASE", username.toUpperCase().trim(),offset);
	   this.pservice.addPrivilege("SELECT",username.toUpperCase().trim(), username.toUpperCase().trim(),offset);
	}

	public void dropUser(String username,Long offset) {
		this.pservice.removePrivilege(null,username,null ,offset);
		if (engine.getAllSchemas().containsKey(username)) {
		   engine.getAllSchemas().remove(username);
	   } else {
		   throw new IllegalArgumentException("USER NOT EXISTS");
	   }
	}

	@Override
	public String getValidatedUsername(String apiKey) {
		var listapiKeys = this.external.getApikeys();
		for (Iterator<Map<String, Object>> iterator = listapiKeys.iterator(); iterator.hasNext();) {
			Map<String, Object> map = iterator.next();
			String apik = map.get("API_KEY").toString();
			if(apik.equals(apiKey)) {
				return map.get("SCHEMA").toString();
			}
		}
		throw new IllegalArgumentException("APIKEY NOT FOUND");
	}


}
