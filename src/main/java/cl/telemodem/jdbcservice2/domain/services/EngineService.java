package cl.telemodem.jdbcservice2.domain.services;

import org.springframework.context.event.EventListener;
import java.io.File;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.calcite.config.CalciteConnectionProperty;
import org.apache.calcite.jdbc.CalciteConnection;
import org.apache.calcite.schema.SchemaPlus;
import org.apache.calcite.schema.impl.AbstractSchema;
import org.apache.calcite.sql.type.SqlTypeName;
import org.kie.api.runtime.KieContainer;
import org.kie.api.runtime.KieSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import cl.telemodem.jdbcservice2.application.input.ClusterPort;
import cl.telemodem.jdbcservice2.application.input.EnginePort;
import cl.telemodem.jdbcservice2.application.output.BackgroundOutputPort;
import cl.telemodem.jdbcservice2.application.output.PublisherOutputPort;
import cl.telemodem.jdbcservice2.application.output.WALOutputPort;
import cl.telemodem.jdbcservice2.domain.core.DroolsGlobal;
import cl.telemodem.jdbcservice2.domain.core.GenericConverter;
import cl.telemodem.jdbcservice2.domain.core.QueryContextConfiguration;
import cl.telemodem.jdbcservice2.domain.events.EventSQLStatement;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.schemas.BaseSchema;
import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;
import cl.telemodem.jdbcservice2.domain.types.SaveableMutableTable;
import jakarta.annotation.PreDestroy;
import lombok.Getter;
import lombok.extern.log4j.Log4j2;

@Log4j2
@Service
public class EngineService implements EnginePort {

	@Value("${wal.active}")
	private Integer walFlag;
	
	@Getter
	@Value("${chunksize.iterator.cache}")
	private Integer chunkSize;
	
	@Getter
	@Value("${tables.bin.filepath}")
	private String tablesFilepath;
	
	@Getter
	@Value("${get.prop.source}")
	private String propsource;
	
	@Getter
	@Value("${user.dir}")
	private String userDir;
	
	@Getter
	@Value("${btree.default.order}")
	private Integer btreeDefaultOrder;
	
	@Getter
	@Value("${cache.lru.active}")
	private Boolean cacheLruActive;
	
	@Autowired
	private KieContainer kieContainer;
	
	@Autowired
	private QueryService queryService;
	
	@Autowired
	private ProfileService profileService;
	
	@Autowired
	private ClusterPort cluster;
	
	@Autowired
	private WALOutputPort WAL;
	
	@Getter
	@Value("${default.credentials.username}")
	private String defaultUsername;
	
	@Value("${default.credentials.pwd}")
	private String defaultPwd;
	
	@Value("${model.file}")
	private String modelFile;

	@Getter
	@Value("${cluster.clusterID}")
	private String clusterID;
		
	@Value("${cluster.partitions}")
	private List<String> partitions;
	
	@Autowired
	protected ApplicationEventPublisher eventPublisher;
	
	private Map<String, JdbcSchema> schemas;//snapshot

	@Getter
	private final ConcurrentHashMap<String, CompletableFuture<QueryContextDTO>> pending = new ConcurrentHashMap<>();
	
	@Getter
	private AtomicReference<String> owner = new AtomicReference<String>();

	
	@Autowired
	private ApplicationContext context;
	
	@Autowired
	private PublisherOutputPort stompPublisher;
	
	@Autowired
	private BackgroundOutputPort walConsumer;
	
	@Autowired
	private BackgroundOutputPort catalogSnapshotTask;
	
	@Autowired
	private BackgroundOutputPort leaderElectionTask;
	
	@Getter
	private CalciteConnection calciteConnection;
	private SchemaPlus rootSchema;
	
	private Integer offsetForTest = 1;
	
	@EventListener(ApplicationReadyEvent.class)
    public void init() {
        schemas = new HashMap<>();
        defaultStart();
        this.connect(schemas);
        this.walConsumer.start();
        this.stompPublisher.start();
        this.catalogSnapshotTask.start();
        this.leaderElectionTask.start();
    }

	@PreDestroy
	public void stop() {
		this.leaderElectionTask.stop();
		this.stompPublisher.stop();
		this.walConsumer.stop();
		this.catalogSnapshotTask.stop();
		
	}
	
	
	
	
	private void defaultStart() {
		JdbcSchema defaultSchema = new JdbcSchema();
        defaultSchema.setName(defaultUsername.toUpperCase());
        defaultSchema.setPwd(defaultPwd);
        schemas.put(defaultUsername.toUpperCase(), defaultSchema);
        schemas.put("BASE", new BaseSchema());
        profileService.initialSetup();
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
	public List<QueryContextDTO> executeStatements(String originalSql, String owner, Boolean direct, String respondAs) {
    	return this.executeStatements(originalSql, owner, new Date().getTime(),false,direct,respondAs);
	}
    
    
    @Override
    public List<QueryContextDTO> executeStatements(String originalSql, String owner) {
    	return this.executeStatements(originalSql, owner, new Date().getTime(),false,false,this.clusterID);
    }
    
    public List<QueryContextDTO> executeStatements(String originalSql, String owner, Long snapshot, Boolean isBg) {
    	return this.executeStatements(originalSql, owner, snapshot,isBg,false,this.clusterID);
    }
    public List<QueryContextDTO> executeStatements(String originalSql, String owner, Long snapshot, Boolean isBg,Boolean isDirect, String respondAs) {
    	List<QueryContextDTO> list = new ArrayList<>();
    	if(originalSql.startsWith("CREATE PROCEDURE") || originalSql.startsWith("REPLACE PROCEDURE")) {
    		QueryContextDTO queryDTO = resolveToWal(originalSql,owner,snapshot,isBg,isDirect,respondAs);
    		list.add(queryDTO);
    	} else {
    		String[] sqlStatements = originalSql.split(";");
            for (String sql : sqlStatements) {
            	var item = this.resolveToWal(sql, owner,snapshot,isBg,isDirect,respondAs);
            	list.add(item);
            }	
    	}
        return list;
    }
    
    
    private QueryContextDTO resolveToWal(String originalSql, String owner, Long snapshotId, Boolean isBg, Boolean isDirect,String respondAs) {
        try {
            this.owner.set(owner.toUpperCase());
            String queryId = this.generateRandomString(10);
            Boolean collect = originalSql.toUpperCase().trim().startsWith("DESCRIBE ");
            if(collect) {
            	originalSql = originalSql.substring(9);
            }
            boolean withMvcc = true; // por defecto usamos MVCC
            String upper = originalSql.toUpperCase().trim();
            if (upper.matches(".*WITH\\s*\\(.*\\)$") && upper.startsWith("SELECT")) {
                int idx = upper.lastIndexOf("WITH");
                String options = upper.substring(idx + 4).trim(); // "(NO_MVCC)" por ej.
                originalSql = originalSql.substring(0, idx).trim(); // quitar el WITH(...) del SQL real

                if (options.startsWith("(") && options.endsWith(")")) {
                    String inside = options.substring(1, options.length() - 1).trim(); 
                    for (String opt : inside.split(",")) {
                        if (opt.trim().equalsIgnoreCase("NO_MVCC")) {
                            withMvcc = false;
                        }
                    }
                }
            }
            var queryDTO = new QueryContextDTO();
            queryDTO.setWithMvcc(withMvcc);
            queryDTO.setSnapshotId(snapshotId);
            queryDTO.setQueryId(queryId);
            queryDTO.setQuery(originalSql);
            queryDTO.setRespondAs(respondAs);
            queryDTO.setUndone(false);
            queryDTO.setBackground(isBg);
            queryDTO.setDirect(isDirect);
            queryDTO.setCollectStatistics(collect);
            queryDTO.setOwner(owner.toUpperCase().trim());
    		queryDTO.setHasResultSet(false);
    		queryDTO.setHasError(false);
            QueryContextConfiguration.setQuery(queryDTO);
            KieSession kieSession = kieContainer.newKieSession();
            Map<String, String> salida = new HashMap<>();
            kieSession.setGlobal("output", salida);
            kieSession.setGlobal("engineService", this);
            kieSession.setGlobal("queryService", queryService);
            Map<String, Object> droolsGlobals = context.getBeansWithAnnotation(DroolsGlobal.class);
            for (Map.Entry<String, Object> entry : droolsGlobals.entrySet()) {
                kieSession.setGlobal(entry.getKey(), entry.getValue());
            }
            kieSession.insert(queryDTO);
            kieSession.getAgenda().getAgendaGroup("wal-evaluator").setFocus();
            kieSession.fireAllRules();
            kieSession.dispose();
            return queryDTO;
        } catch (Throwable e) {
            throw new RuntimeException(e.getMessage(), e);
        }
    }

    @Override
    public void resolveStatements(QueryContextDTO queryDTO,Long lastReadOffset) {
        try {
            QueryContextConfiguration.setQuery(queryDTO);
            this.owner.set(queryDTO.getOwner());
            KieSession kieSession = kieContainer.newKieSession();
            Map<String, String> salida = new HashMap<>();
            kieSession.setGlobal("output", salida);
            Map<String, Object> droolsGlobals = context.getBeansWithAnnotation(DroolsGlobal.class);
            for (Map.Entry<String, Object> entry : droolsGlobals.entrySet()) {
                kieSession.setGlobal(entry.getKey(), entry.getValue());
            }
            kieSession.insert(queryDTO);
            kieSession.insert(lastReadOffset);
            kieSession.getAgenda().getAgendaGroup("query-evaluator").setFocus();
            kieSession.fireAllRules();
            kieSession.dispose();
            if(queryDTO.getHasError()) {
            	throw queryDTO.getException();	
            }
        } catch (Exception e) {
        	e.printStackTrace();
        	this.rollback(queryDTO.getSnapshotId());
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
            "converter", new GenericConverter(String.class)
        ));

        list.add(Map.of(
            "name", "INTEGER",
            "sqlType", java.sql.Types.INTEGER,
            "precision", 10,
            "calciteType", SqlTypeName.INTEGER.toString(),
            "expressionClass", net.sf.jsqlparser.expression.LongValue.class,
            "javaClass", Integer.class,
            "converter", new GenericConverter(Integer.class)
        ));

        list.add(Map.of(
            "name", "DECIMAL",
            "sqlType", java.sql.Types.DECIMAL,
            "precision", 18,
            "calciteType", SqlTypeName.DECIMAL.toString(),
            "expressionClass", net.sf.jsqlparser.expression.DoubleValue.class,
            "javaClass", Double.class,
            "converter", new GenericConverter(Double.class)
        ));

        list.add(Map.of(
            "name", "BOOLEAN",
            "sqlType", java.sql.Types.BOOLEAN,
            "precision", 0,
            "calciteType", SqlTypeName.BOOLEAN.toString(),
            "expressionClass", net.sf.jsqlparser.expression.BooleanValue.class,
            "javaClass", Boolean.class,
            "converter", new GenericConverter(Boolean.class)
        ));

        list.add(Map.of(
            "name", "DATE",
            "sqlType", java.sql.Types.DATE,
            "precision", 0,
            "calciteType", SqlTypeName.DATE.toString(),
            "expressionClass", net.sf.jsqlparser.expression.DateValue.class,
            "javaClass", Integer.class,
            "converter", new GenericConverter(java.sql.Date.class)
        ));

        list.add(Map.of(
            "name", "TIMESTAMP",
            "sqlType", java.sql.Types.TIMESTAMP,
            "precision", 0,
            "calciteType", SqlTypeName.TIMESTAMP.toString(),
            "expressionClass", net.sf.jsqlparser.expression.TimestampValue.class,
            "javaClass", Long.class,
            "converter", new GenericConverter(java.sql.Timestamp.class)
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
			try {
				log.info("comiteando al WAL:{}",query);
				CompletableFuture<QueryContextDTO> future = new CompletableFuture<>();
				pending.put(query.getQueryId(), future);
				byte[] serializado = WAL.commit(query);
				stompPublisher.sendMessage("/app/wal", serializado);
				if(!query.getBackground()) {
					query = future.get();	
				}
				if(query.getHasError()) {
	            	throw query.getException();
	            }
			} catch (Exception e) {
				e.printStackTrace();
				this.rollback(query.getSnapshotId());
			}
		} else {
			resolveStatements(query,offsetForTest.longValue());
			offsetForTest++;
		}
	}

	@Override
	public File walFile() {
		return WAL.walFile();
	}

	public void rollback(Long snapshot) {
		var ids = WAL.rollback(snapshot);
		var schemas = this.getAllSchemas();
		var schemaNames = schemas.keySet();
		for (Iterator<String> iterator = schemaNames.iterator(); iterator.hasNext();) {
			String schemaName = iterator.next();
			JdbcSchema schema = schemas.get(schemaName);
			var tableMap = schema.getTableMap();
			var tableNames = tableMap.keySet();
			for (Iterator<String> iterator2 = tableNames.iterator(); iterator2.hasNext();) {
				String tableName = iterator2.next();
				var table = tableMap.get(tableName);
				if(table instanceof SaveableMutableTable) {
					var satable = (SaveableMutableTable) table;
					satable.rollback(ids);
					schema.getTableMap().put(tableName, satable);
					getAllSchemas().put(schemaName, schema);
				}
			}
		}
	}

	@Override
	public Map.Entry<List<Long>,List<QueryContextDTO>> getItems() {
		return WAL.getItems(10);
	}

	public void raise(String sql, String owner) {
		eventPublisher.publishEvent(new EventSQLStatement(this, sql,owner));
	}

	@Override
	public void handleWalCommit(QueryContextDTO dto) {
		if(!cluster.isLeader()) {
			log.info("handle remote wal commit {}",dto);
			WAL.save(dto);
		}
	}

	public List<String> getAssignedPartitions() {
		return this.partitions;
	}

	
	
}
