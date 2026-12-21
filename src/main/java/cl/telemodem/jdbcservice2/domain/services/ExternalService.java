package cl.telemodem.jdbcservice2.domain.services;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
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

import cl.telemodem.jdbcservice2.infraestructure.serializers.KryoSerializer;
import jakarta.annotation.PostConstruct;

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

	@Setter
	@Value("${catalog.persistence.filepath:}")
	private String catalogFilepath;

	private final Object persistenceLock = new Object();
	private final KryoSerializer kryoSerializer = new KryoSerializer();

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
		        if (obj instanceof Number n) return n.intValue();
		        return obj;
		    },
		    SqlTypeName.DECIMAL, obj -> {
		        if (obj instanceof Number n) return n.doubleValue();
		        return obj;
		    },
		    SqlTypeName.VARCHAR, obj -> {
		        if (obj instanceof Timestamp) return Long.valueOf(((Timestamp) obj).getTime()).toString();
		        return obj != null ? obj.toString() : null;
		    },
		    SqlTypeName.TIMESTAMP, obj -> {
		        if (obj instanceof Timestamp ts) return ts.getTime();
		        if (obj instanceof java.util.Date d) return d.getTime();
		        if (obj instanceof LocalDateTime ldt) return ldt.toInstant(ZoneOffset.UTC).toEpochMilli();
		        if (obj instanceof OffsetDateTime odt) return odt.toInstant().toEpochMilli();
		        if (obj instanceof Instant inst) return inst.toEpochMilli();
		        return obj;
		    },
		    SqlTypeName.BOOLEAN, obj -> obj,
		    SqlTypeName.DATE, obj -> {
		        if (obj instanceof java.sql.Date d) return d.getTime();
		        if (obj instanceof Timestamp ts) return ts.getTime();
		        if (obj instanceof java.util.Date d) return d.getTime();
		        if (obj instanceof LocalDate ld) return ld.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
		        if (obj instanceof LocalDateTime ldt) return ldt.toInstant(ZoneOffset.UTC).toEpochMilli();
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
		    Map.entry("VARCHAR2", "VARCHAR"),
		    Map.entry("NVARCHAR", "VARCHAR"),
		    Map.entry("NVARCHAR2", "VARCHAR"),
		    Map.entry("CHAR", "VARCHAR"),
		    Map.entry("NCHAR", "VARCHAR"),
		    Map.entry("BPCHAR", "VARCHAR"),
		    Map.entry("TEXT", "VARCHAR"),
		    Map.entry("CLOB", "VARCHAR"),
		    Map.entry("NCLOB", "VARCHAR"),
		    Map.entry("CHARACTER VARYING", "VARCHAR"),
		    
		    // Boolean types
		    Map.entry("BOOLEAN", "BOOLEAN"),
		    Map.entry("BOOL", "BOOLEAN"),
		    Map.entry("BIT", "BOOLEAN"),
		    
		    // Decimal / float types
		    Map.entry("DECIMAL", "DECIMAL"),
		    Map.entry("DOUBLE", "DECIMAL"),
		    Map.entry("DOUBLE PRECISION", "DECIMAL"),
		    Map.entry("FLOAT", "DECIMAL"),
		    Map.entry("REAL", "DECIMAL"),
		    Map.entry("BINARY_DOUBLE", "DECIMAL"),
		    Map.entry("BINARY_FLOAT", "DECIMAL"),
		    Map.entry("NUMBER", "DECIMAL"),
		    Map.entry("BIGINT", "DECIMAL"),
		    
		    // Date/time types
		    Map.entry("DATE", "DATE"),
		    Map.entry("TIMESTAMP", "TIMESTAMP"),
		    Map.entry("TIMESTAMPTZ", "TIMESTAMP"),
		    Map.entry("TIMESTAMP WITH TIME ZONE", "TIMESTAMP")
		);
	
	
	private static final String EXTERNAL_SERVICES_FILE = "external-services.dat";

	@PostConstruct
	@SuppressWarnings("unchecked")
	public void loadPersistedDatasources() {
		if (catalogFilepath == null || catalogFilepath.isBlank()) {
			return;
		}
		Path target = Paths.get(catalogFilepath, EXTERNAL_SERVICES_FILE);
		synchronized (persistenceLock) {
			if (!Files.exists(target)) {
				return;
			}
			try {
				byte[] data = Files.readAllBytes(target);
				if (data.length == 0) {
					return;
				}
				List<Map<String, String>> loaded = kryoSerializer.deserialize(data, List.class);
				if (loaded != null) {
					this.registeredDatasources.clear();
					this.registeredDatasources.addAll(loaded);
					log.info("Cargados {} datasources externos desde {}", loaded.size(), target);
				}
			} catch (Exception e) {
				log.error("Error cargando datasources externos desde {}; se iniciará vacío.", target, e);
			}
		}
	}

	private void savePersistedDatasources() {
		if (catalogFilepath == null || catalogFilepath.isBlank()) {
			return;
		}
		Path dir = Paths.get(catalogFilepath);
		Path target = dir.resolve(EXTERNAL_SERVICES_FILE);
		Path tmp = dir.resolve(EXTERNAL_SERVICES_FILE + ".tmp");
		try {
			Files.createDirectories(dir);
			byte[] serialized = kryoSerializer.serialize(new ArrayList<>(this.registeredDatasources));
			Files.write(tmp, serialized);
			try {
				Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
			}
		} catch (IOException e) {
			log.error("Error persistiendo datasources externos en {}", target, e);
		}
	}

	public void registerDatasource(Map<String, String> metadata) {
		if (metadata == null || metadata.get("NAME") == null) {
			throw new IllegalArgumentException("Datasource NAME is required");
		}
		synchronized (persistenceLock) {
			boolean found = false;
			for (int i = 0; i < this.registeredDatasources.size(); i++) {
				Map<String, String> existingDatasource = this.registeredDatasources.get(i);
				if (existingDatasource.get("NAME").equals(metadata.get("NAME"))) {
					this.registeredDatasources.set(i, new HashMap<>(metadata));
					found = true;
					break;
				}
			}
			if (!found) {
				this.registeredDatasources.add(new HashMap<>(metadata));
			}
			savePersistedDatasources();
		}
	}
	public SqlTypeName mapExternalTypeToInternal(String externalType) {
	    return mapExternalTypeToInternal(externalType, Types.OTHER, 0, 0);
	}

	/**
	 * Maps an external JDBC column type using name, {@link java.sql.Types} code,
	 * precision, and scale so dialect-specific types (e.g. Oracle NUMBER) resolve transparently.
	 */
	public SqlTypeName mapExternalTypeToInternal(String externalType, int jdbcType, int precision, int scale) {
	    String normalized = externalType != null ? externalType.trim().toUpperCase() : "";
	    String internalType = resolveInternalType(normalized, jdbcType, precision, scale);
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

	private String resolveInternalType(String normalized, int jdbcType, int precision, int scale) {
	    if (jdbcType == Types.NUMERIC || jdbcType == Types.DECIMAL
	            || "NUMBER".equals(normalized) || "NUMERIC".equals(normalized) || "DECIMAL".equals(normalized)) {
	        if (scale == 0 && precision > 0 && precision <= 9) {
	            return "INTEGER";
	        }
	        if (scale > 0 || scale == -127 || precision > 9 || "NUMBER".equals(normalized) || "DECIMAL".equals(normalized)) {
	            return "DECIMAL";
	        }
	        // NUMERIC sin metadata de precision/scale en llamadas legacy mapExternalTypeToInternal("NUMERIC")
	        if (jdbcType == Types.OTHER) {
	            return sqlTypeToInternal.get(normalized);
	        }
	        return "DECIMAL";
	    }

	    String byName = !normalized.isEmpty() ? sqlTypeToInternal.get(normalized) : null;
	    if (byName != null) {
	        return byName;
	    }

	    return switch (jdbcType) {
	        case Types.VARCHAR, Types.NVARCHAR, Types.CHAR, Types.NCHAR,
	             Types.LONGVARCHAR, Types.LONGNVARCHAR, Types.CLOB, Types.NCLOB -> "VARCHAR";
	        case Types.INTEGER, Types.SMALLINT, Types.TINYINT -> "INTEGER";
	        case Types.BIGINT, Types.DOUBLE, Types.FLOAT, Types.REAL -> "DECIMAL";
	        case Types.BOOLEAN, Types.BIT -> "BOOLEAN";
	        case Types.DATE -> "DATE";
	        case Types.TIMESTAMP, Types.TIMESTAMP_WITH_TIMEZONE,
	             Types.TIME, Types.TIME_WITH_TIMEZONE -> "TIMESTAMP";
	        default -> null;
	    };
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
