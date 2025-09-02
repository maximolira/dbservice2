package cl.telemodem.jdbcservice2.domain.services;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import fr.brouillard.oss.security.xhub.XHub;
import fr.brouillard.oss.security.xhub.XHub.XHubConverter;
import fr.brouillard.oss.security.xhub.XHub.XHubDigest;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.log4j.Log4j2;

@Log4j2
@Service
public class ExternalService {
	
	@Value("${hikari.datasource.maximum.poolsize}")
    private Integer maximumPoolsize;
	
	@Value("${hikari.datasource.idle.timeout}")
    private Integer idleTimeout;
	
	@Value("${hikari.datasource.max.lifetime}")
    private Integer maxLifetime;
	
	@Value("${hikari.datasource.connection.timeout}")
    private Integer connTimeout;

	@Autowired
	private EngineService engine;
	
	@Getter
	private List<Map<String,String>> registeredDatasources = new ArrayList<>();
	
	@Getter
	@Setter
	private List<Map<String,Object>> apikeys = new ArrayList<>();

	private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
	private static final SecureRandom random = new SecureRandom();
	
	private static final Map<SqlTypeName, Function<Object, Object>> valueExtractors = Map.of(
		    SqlTypeName.INTEGER, obj -> {
		        if (obj instanceof Long) return ((Long) obj).intValue();
		        if (obj instanceof BigDecimal) return ((BigDecimal) obj).intValue();
		        return obj;
		    },
		    SqlTypeName.DECIMAL, obj -> {
		        if (obj instanceof BigDecimal) return ((BigDecimal) obj).doubleValue();
		        return obj;
		    },
		    SqlTypeName.VARCHAR, obj -> {
		        if (obj instanceof Timestamp) return Long.valueOf(((Timestamp) obj).getTime()).toString();
		        return obj != null ? obj.toString() : null;
		    },
		    SqlTypeName.TIMESTAMP, obj -> {
		        if (obj instanceof Timestamp) return ((Timestamp) obj).getTime();
		        return obj;
		    },
		    SqlTypeName.BOOLEAN, obj -> obj,
		    SqlTypeName.DATE, obj -> {
		        if (obj instanceof java.sql.Date) return ((java.sql.Date) obj).getTime();
		        return obj;
		    }
		);
	
	private static final Map<String, String> sqlTypeToInternal = Map.ofEntries(
		    // Integer types
		    Map.entry("INT", "INTEGER"),
		    Map.entry("INT2", "INTEGER"),
		    Map.entry("INT4", "INTEGER"),
		    Map.entry("INT8", "INTEGER"),
		    Map.entry("INTEGER", "INTEGER"),
		    Map.entry("NUMERIC", "INTEGER"),
		    Map.entry("TINYINT", "INTEGER"),
		    Map.entry("SMALLINT", "INTEGER"),
		    
		    // String types
		    Map.entry("VARCHAR", "VARCHAR"),
		    Map.entry("CHAR", "VARCHAR"),
		    Map.entry("TEXT", "VARCHAR"),
		    Map.entry("VARCHAR2", "VARCHAR"),
		    
		    // Boolean types
		    Map.entry("BOOLEAN", "BOOLEAN"),
		    Map.entry("BOOL", "BOOLEAN"),
		    Map.entry("BIT", "BOOLEAN"),
		    
		    // Decimal / float types
		    Map.entry("DECIMAL", "DECIMAL"),
		    Map.entry("DOUBLE", "DECIMAL"),
		    Map.entry("FLOAT", "DECIMAL"),
		    Map.entry("REAL", "DECIMAL"),
		    
		    // Date/time types
		    Map.entry("DATE", "DATE"),
		    Map.entry("TIMESTAMP", "TIMESTAMP")
		);
	
	
	public void registerDatasource(Map<String, String> metadata) {
	    boolean found = false;
	    for (int i = 0; i < this.registeredDatasources.size(); i++) {
	        Map<String, String> existingDatasource = this.registeredDatasources.get(i);
	        if (existingDatasource.get("NAME").equals(metadata.get("NAME"))) {
	            this.registeredDatasources.set(i, metadata);
	            found = true;
	            break; // Salir del ciclo una vez que se haya reemplazado
	        }
	    }
	    if (!found) {
	        this.registeredDatasources.add(metadata);
	    }
	}
	public SqlTypeName mapExternalTypeToInternal(String externalType) {
	    String internalType = sqlTypeToInternal.get(externalType.toUpperCase());
	    if (internalType == null) {
	        throw new IllegalArgumentException("Unsupported SQL type: " + externalType);
	    }
	    boolean exists = engine.supportedDataTypes().stream()
	        .anyMatch(map -> map.get("name").equals(internalType));

	    if (!exists) {
	        throw new IllegalStateException("Internal type not supported: " + internalType);
	    }
	    return SqlTypeName.valueOf(internalType);
	}
	public Object extractValue(Object object, SqlTypeName columnType) {
	    Function<Object, Object> extractor = valueExtractors.get(columnType);
	    if (extractor == null) {
	    	throw new IllegalStateException("Columntype not supported");
	    }
	    return extractor.apply(object);
	}
	public Map<String,Integer> connectionProperties(){
		Map<String,Integer> map = new HashMap<>();
		map.put("maximumPoolsize", maximumPoolsize);
		map.put("idleTimeout", idleTimeout);
		map.put("maxLifetime", maxLifetime);
		map.put("connTimeout", connTimeout);
		return map;		
	}
	
	public void createApiKey(String name, String schemaName) {
		String newApikeyStr = XHub.generateXHubToken(XHubConverter.HEXA_LOWERCASE, XHubDigest.SHA1, name, this.generateRandomString(10).getBytes());
		Map<String,Object> apikeys1 = new HashMap<>();
		apikeys1.put("NAME", name);
		apikeys1.put("API_KEY", newApikeyStr);
		apikeys1.put("SCHEMA", schemaName);
		this.apikeys.add(apikeys1);
	}
	
	public void removeApiKey(String name) {
	    Iterator<Map<String,Object>> iterator = this.apikeys.iterator();
	    while (iterator.hasNext()) {
	        Map<String,Object> entry = iterator.next();
	        if (name.equals(entry.get("NAME"))) {
	            iterator.remove(); 
	        }
	    }
	}
	
	private String generateRandomString(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            int index = random.nextInt(ALPHABET.length());
            sb.append(ALPHABET.charAt(index));
        }
        return sb.toString();
    }
}
