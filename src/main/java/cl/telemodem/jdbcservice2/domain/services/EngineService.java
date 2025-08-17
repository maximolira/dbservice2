
package cl.telemodem.jdbcservice2.domain.services;

import java.io.File;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import org.apache.calcite.config.CalciteConnectionProperty;
import org.apache.calcite.jdbc.CalciteConnection;
import org.apache.calcite.schema.SchemaPlus;
import org.apache.calcite.schema.impl.AbstractSchema;
import org.apache.calcite.sql.type.SqlTypeName;
import org.kie.api.runtime.KieContainer;
import org.kie.api.runtime.KieSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Service;

import cl.telemodem.jdbcservice2.application.input.EnginePort;
import cl.telemodem.jdbcservice2.application.output.WALOutputPort;
import cl.telemodem.jdbcservice2.domain.core.DroolsGlobal;
import cl.telemodem.jdbcservice2.domain.core.QueryContextConfiguration;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.schemas.BaseSchema;
import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;
import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.extern.log4j.Log4j2;

@Log4j2
@Service
public class EngineService implements EnginePort {

	@Value("${wal.active}")
	private Integer walFlag;
	
	@Autowired
	private KieContainer kieContainer;
	
	@Autowired
	private QueryService queryService;
	
	@Autowired
	private ProfileService profileService;
	
	@Autowired
	private SessionService sessionService;
	
	@Autowired
	private ProceduresService proceduresService;
	
	@Autowired
	private WALOutputPort WAL;
	
	@Value("${default.credentials.username}")
	private String defaultUsername;
	
	@Value("${default.credentials.pwd}")
	private String defaultPwd;
	
	@Value("${model.file}")
	private String modelFile;

	private Map<String, JdbcSchema> schemas;//snapshot

	@Getter
	private AtomicReference<String> owner = new AtomicReference<String>();
	
	@Autowired
	private ApplicationContext context;
	
	@Getter
	private CalciteConnection calciteConnection;
	private SchemaPlus rootSchema;//snapshot
	
	@PostConstruct
    public void init() {
        schemas = new HashMap<>();
        JdbcSchema defaultSchema = new JdbcSchema() {};
        defaultSchema.setName(defaultUsername.toUpperCase());
        defaultSchema.setPwd(defaultPwd);
        schemas.put(defaultUsername.toUpperCase(), defaultSchema);
        schemas.put("BASE", new BaseSchema());
        profileService.initialSetup();
        this.connect(schemas);
    }
	
	public void connect() {
    	this.connect(schemas);
    }
    public void connect(Map<String, JdbcSchema> schemas) {
    	this.schemas = schemas;
    	try {
            calciteConnection = (CalciteConnection) createConnection();
            rootSchema = calciteConnection.getRootSchema();
            for (Map.Entry<String, JdbcSchema> entry : schemas.entrySet()) {
                String schemaName = entry.getKey();
                JdbcSchema schema = entry.getValue();
                rootSchema.add(schemaName,(AbstractSchema) schema);
            }
        } catch (SQLException | ClassNotFoundException e) {
            log.error("Error during Calcite connection initialization", e);
        }
    }

    private Connection createConnection() throws SQLException, ClassNotFoundException {
        Class.forName("org.apache.calcite.jdbc.Driver");
        Properties info = new Properties();
        info.setProperty(CalciteConnectionProperty.LEX.camelName(), "JAVA");
        info.setProperty(CalciteConnectionProperty.CASE_SENSITIVE.camelName(), "false");
        info.setProperty(CalciteConnectionProperty.SCHEMA.camelName(), "BASE");
        info.setProperty(CalciteConnectionProperty.MODEL.camelName(), modelFile);
        CalciteConnection connection = (CalciteConnection) DriverManager.getConnection("jdbc:calcite:", info);
        return connection;
    }
    
    public Map<String, JdbcSchema> getAllSchemas() {
        return schemas;
    }
	
    
    @Override
    public QueryContextDTO executeStatements(String originalSql, String owner) {
        try {
            this.owner.set(owner.toUpperCase());
            String queryId = this.generateRandomString(10);
            var queryDTO = new QueryContextDTO();
            queryDTO.setQueryId(queryId);
            queryDTO.setQuery(originalSql);
            queryDTO.setOwner(owner.toUpperCase().trim());
            queryDTO.setCreatedAt(new Date());
    		queryDTO.setStatus("CREATED");
    		queryDTO.setHasResultSet(false);
            QueryContextConfiguration.setQuery(queryDTO);
            KieSession kieSession = kieContainer.newKieSession();
            Map<String, String> salida = new HashMap<>();
            kieSession.setGlobal("output", salida);
            kieSession.setGlobal("engineService", this);
            kieSession.setGlobal("queryService", queryService);
            kieSession.setGlobal("sessionService", sessionService);
            kieSession.setGlobal("proceduresService", proceduresService);
            kieSession.insert(queryDTO);
            kieSession.getAgenda().getAgendaGroup("wal-evaluator").setFocus();
            kieSession.fireAllRules();
            kieSession.dispose();
            queryDTO.setStatus("RESOLVED");
            queryDTO.setEndsAt(new Date());
            return queryDTO;
        } catch (Exception e) {
            throw new RuntimeException(e.getMessage(), e);
        }
    }

    @Override
    public void resolveStatements(QueryContextDTO queryDTO) {
        try {
            QueryContextConfiguration.setQuery(queryDTO);
            KieSession kieSession = kieContainer.newKieSession();
            Map<String, String> salida = new HashMap<>();
            kieSession.setGlobal("output", salida);
            kieSession.setGlobal("queryService", queryService);
            kieSession.setGlobal("sessionService", sessionService);
            kieSession.setGlobal("proceduresService", proceduresService);
            
            Map<String, Object> droolsGlobals = context.getBeansWithAnnotation(DroolsGlobal.class);
            for (Map.Entry<String, Object> entry : droolsGlobals.entrySet()) {
                kieSession.setGlobal(entry.getKey(), entry.getValue());
            }
            kieSession.insert(queryDTO);
            kieSession.getAgenda().getAgendaGroup("query-evaluator").setFocus();
            kieSession.fireAllRules();
            kieSession.dispose();
        } catch (Exception e) {
            throw new RuntimeException(e.getMessage(), e);
        }
    }

    
    
    public List<Map<String, Object>> supportedDataTypes() {
        List<Map<String, Object>> list = new ArrayList<>();

        list.add(Map.of(
            "name", "VARCHAR",
            "sqlType", java.sql.Types.VARCHAR,
            "precision", 255,
            "calciteType", SqlTypeName.VARCHAR.toString(),
            "expressionClass", net.sf.jsqlparser.expression.StringValue.class,
            "javaClass", String.class,
            "converter", (Function<String, Object>) (s -> s.replaceAll("^'|'$", ""))
        ));

        list.add(Map.of(
            "name", "INTEGER",
            "sqlType", java.sql.Types.INTEGER,
            "precision", 10,
            "calciteType", SqlTypeName.INTEGER.toString(),
            "expressionClass", net.sf.jsqlparser.expression.LongValue.class,
            "javaClass", Integer.class,
            "converter", (Function<String, Object>) Integer::valueOf
        ));

        list.add(Map.of(
            "name", "DECIMAL",
            "sqlType", java.sql.Types.DECIMAL,
            "precision", 18,
            "calciteType", SqlTypeName.DECIMAL.toString(),
            "expressionClass", net.sf.jsqlparser.expression.DoubleValue.class,
            "javaClass", Double.class,
            "converter", (Function<String, Object>) Double::valueOf
        ));

        list.add(Map.of(
            "name", "BOOLEAN",
            "sqlType", java.sql.Types.BOOLEAN,
            "precision", 0,
            "calciteType", SqlTypeName.BOOLEAN.toString(),
            "expressionClass", net.sf.jsqlparser.expression.BooleanValue.class,
            "javaClass", Boolean.class,
            "converter", (Function<String, Object>) Boolean::valueOf
        ));

        list.add(Map.of(
            "name", "DATE",
            "sqlType", java.sql.Types.DATE,
            "precision", 0,
            "calciteType", SqlTypeName.DATE.toString(),
            "expressionClass", net.sf.jsqlparser.expression.DateValue.class,
            "javaClass", java.sql.Date.class,
            "converter", (Function<String, Object>) (s -> java.sql.Date.valueOf(s.replaceAll("^'|'$", "")))
        ));

        list.add(Map.of(
            "name", "TIMESTAMP",
            "sqlType", java.sql.Types.TIMESTAMP,
            "precision", 0,
            "calciteType", SqlTypeName.TIMESTAMP.toString(),
            "expressionClass", net.sf.jsqlparser.expression.TimestampValue.class,
            "javaClass", java.sql.Timestamp.class,
            "converter", (Function<String, Object>) (s -> java.sql.Timestamp.valueOf(s.replaceAll("^'|'$", "")))
        ));

        return list;
    }

    
    
    public String[] parseSQLStatements(String body) {
        List<String> statements = new ArrayList<>();
        StringBuilder currentStatement = new StringBuilder();
        boolean inString = false;
        boolean inLineComment = false;
        boolean inBlockComment = false;

        for (int i = 0; i < body.length(); i++) {
            char c = body.charAt(i);
            char next = (i < body.length() - 1) ? body.charAt(i + 1) : '\0';

            if (inLineComment) {
                if ((c == '\n')|| (c == '\t')) {
                    inLineComment = false;
                }
                continue;
            } else if (inBlockComment) {
                if (c == '*' && next == '/') {
                    inBlockComment = false;
                    i++; 
                }
                continue;
            } else if (c == '-' && next == '-') {
                inLineComment = true;
                continue;
            } else if (c == '/' && next == '*') {
                inBlockComment = true;
                i++;
                continue;
            } else if (c == '\'' && !inBlockComment && !inLineComment) {
                inString = !inString;
            } else if (c == ';' && !inString) {
                statements.add(currentStatement.toString().trim());
                currentStatement.setLength(0);
                continue;
            }

            if (!inLineComment && !inBlockComment) {
                currentStatement.append(c);
            }
        }

        if (currentStatement.length() > 0) {
            statements.add(currentStatement.toString().trim());
        }

        return statements.toArray(new String[0]);
    }

    private static final String CHARACTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
    private static final SecureRandom RANDOM = new SecureRandom();
	public String generateRandomString(int length) {
        StringBuilder result = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            int index = RANDOM.nextInt(CHARACTERS.length());
            result.append(CHARACTERS.charAt(index));
        }
        return result.toString();
    }
	
	
	public void commit(QueryContextDTO query) {
		if(walFlag.equals(1)) {
			WAL.commit(query);	
		} else {
			resolveStatements(query);	
		}
	}

	@Override
	public File walFile() {
		return WAL.walFile();
	}
}
