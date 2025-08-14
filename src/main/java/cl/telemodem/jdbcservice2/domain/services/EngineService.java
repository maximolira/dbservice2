
package cl.telemodem.jdbcservice2.domain.services;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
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
import org.springframework.stereotype.Service;

import cl.telemodem.jdbcservice2.application.input.EnginePort;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.schemas.BaseSchema;
import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;
import cl.telemodem.jdbcservice2.domain.statements.CreateTableStatement;
import cl.telemodem.jdbcservice2.domain.statements.DeleteStatement;
import cl.telemodem.jdbcservice2.domain.statements.DropTableStatement;
import cl.telemodem.jdbcservice2.domain.statements.InsertIntoStatement;
import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.extern.log4j.Log4j2;

@Log4j2
@Service
public class EngineService implements EnginePort {

	@Autowired
	private KieContainer kieContainer;
	
	@Autowired
	private QueryService queryService;
	
	@Autowired
	private ProfileService profileService;
	
	@Autowired
	private SessionService sessionService;
	
	@Value("${default.credentials.username}")
	private String defaultUsername;
	
	@Value("${default.credentials.pwd}")
	private String defaultPwd;
	
	@Value("${model.file}")
	private String modelFile;

	private Map<String, JdbcSchema> schemas;//snapshot

	@Getter
	private AtomicReference<String> owner = new AtomicReference<String>();
	
	@Getter
	private CalciteConnection calciteConnection;
	private SchemaPlus rootSchema;//snapshot
	
	@Autowired
	private CreateTableStatement createTable;
	
	@Autowired
	private DropTableStatement dropTable;
	
	@Autowired
	private InsertIntoStatement insertInto;
	
	@Autowired
	private DeleteStatement delete;
	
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
	public QueryContextDTO executeStatements(String originalSql,String owner) {
		try {
			this.owner.set(owner.toUpperCase());
			var queryDTO = new QueryContextDTO(originalSql, owner);
			KieSession kieSession = kieContainer.newKieSession();
			Map<String,String> salida = new HashMap<String,String>();
			kieSession.setGlobal("output", salida);
	    	kieSession.setGlobal("queryService", queryService);
	    	kieSession.setGlobal("sessionService", sessionService);
	    	kieSession.setGlobal("createTable", createTable);
	    	kieSession.setGlobal("dropTable", dropTable);
	    	kieSession.setGlobal("insertInto", insertInto);
	    	kieSession.setGlobal("deleteStmt", delete);
	    	kieSession.insert(queryDTO);
	    	kieSession.getAgenda().getAgendaGroup("query-evaluator").setFocus();
	    	kieSession.fireAllRules();
	        kieSession.dispose();
			queryDTO.finish();
			return queryDTO;
		} catch (Exception e) {
			throw new RuntimeException(e.getMessage());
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
            "javaClass", Long.class,
            "converter", (Function<String, Object>) Long::valueOf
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

}
