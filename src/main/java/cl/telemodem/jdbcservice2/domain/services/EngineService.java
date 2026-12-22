package cl.telemodem.jdbcservice2.domain.services;

import org.springframework.context.event.EventListener;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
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
import cl.telemodem.jdbcservice2.domain.core.WALQueryHandler;
import cl.telemodem.jdbcservice2.domain.events.EventSQLStatement;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.schemas.BaseSchema;
import cl.telemodem.jdbcservice2.domain.schemas.InformationSchema;
import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;
import cl.telemodem.jdbcservice2.domain.types.SaveableMutableTable;
import cl.telemodem.jdbcservice2.infraestructure.output.providers.BinDataProvider;
import cl.telemodem.jdbcservice2.infraestructure.output.providers.ColumnarDataProvider;
import cl.telemodem.jdbcservice2.infraestructure.output.providers.HashMapDataProvider;
import cl.telemodem.jdbcservice2.infraestructure.serializers.KryoSerializer;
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

	@Value("${catalog.persistence.filepath}")
	private String catalogPersistenceFilepath;
	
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
	
	private final ThreadLocal<AtomicReference<String>> ownerThreadLocal = ThreadLocal.withInitial(AtomicReference::new);

	public AtomicReference<String> getOwner() {
		return ownerThreadLocal.get();
	}

	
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
	
	@Autowired WALQueryHandler walHandler;
	
	@Getter
	private CalciteConnection calciteConnection;
	private SchemaPlus rootSchema;
	
	private Integer offsetForTest = 1;
	
	@EventListener(ApplicationReadyEvent.class)
    public void init() {
        schemas = new ConcurrentHashMap<>();
        Path snapshotPath = Paths.get(catalogPersistenceFilepath, "catalog-snapshots.zip");
        boolean loadedFromSnapshot = false;
        if (Files.exists(snapshotPath)) {
            try {
                loadSnapshot(snapshotPath);
                loadedFromSnapshot = true;
                log.info("Catalog snapshot restored from {}", snapshotPath);
            } catch (Exception e) {
                log.error("Failed to load catalog snapshot from {}, falling back to clean start", snapshotPath, e);
            }
        }
        if (!loadedFromSnapshot) {
            schemas = new ConcurrentHashMap<>();
            if (Integer.valueOf(1).equals(walFlag)) {
                BinDataProvider.cleanAllBinFiles(tablesFilepath);
            }
            defaultStart();
            this.connect(schemas);
            this.WAL.setLastReadOffset(0L);
        }
        this.walConsumer.start();
        this.stompPublisher.start();
        this.catalogSnapshotTask.start();
        this.leaderElectionTask.start();
    }

	/**
	 * Holds the deserialized schemas and highest WAL offset extracted from a snapshot ZIP.
	 */
	public record SnapshotData(Map<String, JdbcSchema> schemas, long lastOffset) {}

	/**
	 * Deserializes a snapshot ZIP, aligns BIN files to their checkpoint length,
	 * attaches storage providers, and reconstructs indexes.
	 */
	public static SnapshotData deserializeAndPrepareSnapshot(Path zipPath) {
		if (!Files.exists(zipPath)) {
			throw new IllegalStateException("Snapshot file not found: " + zipPath);
		}
		KryoSerializer kryo = new KryoSerializer();
		Map<String, JdbcSchema> loadedSchemas = new LinkedHashMap<>();
		long lastOffset = 0L;
		try (ZipInputStream zis = new ZipInputStream(Files.newInputStream(zipPath))) {
			ZipEntry entry;
			while ((entry = zis.getNextEntry()) != null) {
				if (entry.isDirectory() || !entry.getName().endsWith(".snapshot")) {
					zis.closeEntry();
					continue;
				}
				ByteArrayOutputStream buffer = new ByteArrayOutputStream();
				byte[] tmp = new byte[8192];
				int n;
				while ((n = zis.read(tmp)) != -1) {
					buffer.write(tmp, 0, n);
				}
				JdbcSchema schema = kryo.deserialize(buffer.toByteArray(), JdbcSchema.class);
				if (schema.getLastReadOffset() != null && schema.getLastReadOffset() > lastOffset) {
					lastOffset = schema.getLastReadOffset();
				}
				String schemaName = entry.getName().replace(".snapshot", "");
				loadedSchemas.put(schemaName, schema);
				zis.closeEntry();
			}
		} catch (Exception e) {
			throw new RuntimeException("Error loading snapshot from file " + zipPath, e);
		}

		if (loadedSchemas.isEmpty()) {
			throw new IllegalStateException("Snapshot file contains no schemas: " + zipPath);
		}

		for (JdbcSchema schema : loadedSchemas.values()) {
			for (var entry : schema.getTableMap().entrySet()) {
				String tablename = entry.getKey();
				if (entry.getValue() instanceof SaveableMutableTable table) {
					String storageType = table.getStorageType();
					if (storageType == null || "TABLE".equals(storageType)) {
						storageType = table.getTableType();
					}
					if ("BIN".equals(storageType)) {
						BinDataProvider binProvider = new BinDataProvider(tablename);
						if (table.getBinSnapshotLength() != null) {
							binProvider.truncate(table.getBinSnapshotLength());
						}
						table.attach(binProvider);
					} else if ("COLUMNS".equals(storageType)) {
						table.attach(new ColumnarDataProvider());
					} else if ("HASHMAP".equals(storageType)) {
						table.attach(new HashMapDataProvider());
					}
					table.reconstructIndexes();
				}
			}
		}

		return new SnapshotData(loadedSchemas, lastOffset);
	}

	/**
	 * Loads catalog schemas from a snapshot ZIP, aligns BIN files to their checkpoint length,
	 * reconstructs indexes, connects Calcite, and positions the WAL offset.
	 */
	public void loadSnapshot(Path zipPath) {
		SnapshotData data = deserializeAndPrepareSnapshot(zipPath);
		if (Integer.valueOf(1).equals(walFlag)) {
			java.util.Set<String> snapshotBinTables = new java.util.HashSet<>();
			for (JdbcSchema schema : data.schemas().values()) {
				for (var entry : schema.getTableMap().entrySet()) {
					if (entry.getValue() instanceof SaveableMutableTable table) {
						String storageType = table.getStorageType();
						if (storageType == null || "TABLE".equals(storageType)) {
							storageType = table.getTableType();
						}
						if ("BIN".equals(storageType)) {
							snapshotBinTables.add(entry.getKey().toUpperCase());
						}
					}
				}
			}
			BinDataProvider.cleanBinFilesNotIn(tablesFilepath, snapshotBinTables);
		}
		this.connect(data.schemas());
		this.WAL.setLastReadOffset(data.lastOffset());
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
        schemas.put("INFORMATION_SCHEMA", new InformationSchema());
        profileService.initialSetup();
	}
	
	public void connect() {
    	this.connect(schemas);
    }
    public void connect(Map<String, JdbcSchema> schemas) {
    	this.schemas = (schemas instanceof ConcurrentHashMap) ? schemas : new ConcurrentHashMap<>(schemas);
    	this.schemas.putIfAbsent("INFORMATION_SCHEMA", new InformationSchema());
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
	public List<QueryContextDTO> executeStatements(String originalSql, String owner, Boolean direct) {
    	return this.executeStatements(originalSql, owner, new Date().getTime(),false,direct);
	}
    
    @Override
    public List<QueryContextDTO> executeStatements(String originalSql, String owner, Boolean isBG,Boolean direct) {
    	return this.executeStatements(originalSql, owner, new Date().getTime(),isBG,direct);
    }
    
    @Override
    public List<QueryContextDTO> executeStatements(String originalSql, String owner) {
    	return this.executeStatements(originalSql, owner, new Date().getTime(),false,false);
    }
    
    
    
    public List<QueryContextDTO> executeStatements(String originalSql, String owner, Long snapshot, Boolean isBg) {
    	return this.executeStatements(originalSql, owner, snapshot,isBg,false);
    }
    public List<QueryContextDTO> executeStatements(String originalSql, String owner, Long snapshot, Boolean isBg,Boolean isDirect) {
    	List<QueryContextDTO> list = new ArrayList<>();
    	if(originalSql.startsWith("CREATE PROCEDURE") || originalSql.startsWith("REPLACE PROCEDURE")) {
    		QueryContextDTO queryDTO = resolveToWal(originalSql,owner,snapshot,isBg,isDirect);
    		list.add(queryDTO);
    	} else {
    		List<String> sqlStatements = splitSqlRespectingQuotes(originalSql);
            for (String sql : sqlStatements) {
            	if (sql.trim().isEmpty()) continue;
            	var item = this.resolveToWal(sql, owner,snapshot,isBg,isDirect);
            	list.add(item);
            }	
    	}
        return list;
    }

    private List<String> splitSqlRespectingQuotes(String sql) {
        List<String> statements = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inSingleQuote = false;
        for (int i = 0; i < sql.length(); i++) {
            char c = sql.charAt(i);
            if (c == '\'') {
                if (inSingleQuote && i + 1 < sql.length() && sql.charAt(i + 1) == '\'') {
                    current.append(c).append(sql.charAt(i + 1));
                    i++;
                    continue;
                }
                inSingleQuote = !inSingleQuote;
                current.append(c);
            } else if (c == ';' && !inSingleQuote) {
                statements.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        if (current.length() > 0) {
            statements.add(current.toString());
        }
        return statements;
    }
    
    
    private QueryContextDTO resolveToWal(String originalSql, String owner, Long snapshotId, Boolean isBg, Boolean isDirect) {
    	this.getOwner().set(owner.toUpperCase());
        log.info("query recibida: {}",originalSql);
    	String queryId = this.generateRandomString(10); 
    	var queryDTO = new QueryContextDTO();
        queryDTO.setSnapshotId(snapshotId);
        queryDTO.setQueryId(queryId);
        queryDTO.setQuery(originalSql);
        queryDTO.setUndone(false);
        queryDTO.setBackground(isBg);
        queryDTO.setDirect(isDirect);
        queryDTO.setOwner(owner.toUpperCase().trim());
 		queryDTO.setHasResultSet(false);
 		queryDTO.setHasError(false);
    	String pendingKey = queryId + "toWAL";
    	KieSession kieSession = null;
    	try {
        	
    		walHandler.resolveDescribe(queryDTO);
    		walHandler.resolveWith(queryDTO);
    		CompletableFuture<QueryContextDTO> future = new CompletableFuture<>();
    		pending.put(pendingKey, future);
    		
            QueryContextConfiguration.setQuery(queryDTO);
            kieSession = kieContainer.newKieSession();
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
            queryDTO = future.get(60, java.util.concurrent.TimeUnit.SECONDS);
            if(Boolean.TRUE.equals(queryDTO.getHasError())) {
            	throw queryDTO.getException();
        	}
            return queryDTO;
        } catch (Throwable e) {
        	queryDTO.setHasError(true);
            queryDTO.setException(new Exception(e));
            return queryDTO;
        } finally {
            pending.remove(pendingKey);
            ownerThreadLocal.remove();
            if (kieSession != null) {
                kieSession.dispose();
            }
        }
    }

    @Override
    public void resolveStatements(QueryContextDTO queryDTO,Long lastReadOffset) {
        KieSession kieSession = null;
        try {
            QueryContextConfiguration.setQuery(queryDTO);
            this.getOwner().set(queryDTO.getOwner());
            kieSession = kieContainer.newKieSession();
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
            if(Boolean.TRUE.equals(queryDTO.getHasError())) {
            	throw queryDTO.getException();	
            }
        } catch (Exception e) {
        	log.error("Error resolving statement {}: {}", queryDTO.getQueryId(), e.getMessage(), e);
        	this.rollback(queryDTO.getSnapshotId());
        } finally {
            ownerThreadLocal.remove();
            if (kieSession != null) {
                kieSession.dispose();
            }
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
            "defaultJavaClass", String.class,
            "converter", new GenericConverter(String.class)
        ));

        list.add(Map.of(
            "name", "INTEGER",
            "sqlType", java.sql.Types.INTEGER,
            "precision", 10,
            "calciteType", SqlTypeName.INTEGER.toString(),
            "expressionClass", net.sf.jsqlparser.expression.LongValue.class,
            "javaClass", Integer.class,
            "defaultJavaClass", Integer.class,
            "converter", new GenericConverter(Integer.class)
        ));

        list.add(Map.of(
            "name", "DECIMAL",
            "sqlType", java.sql.Types.DECIMAL,
            "precision", 18,
            "calciteType", SqlTypeName.DECIMAL.toString(),
            "expressionClass", net.sf.jsqlparser.expression.DoubleValue.class,
            "javaClass", Double.class,
            "defaultJavaClass", Double.class,
            "converter", new GenericConverter(Double.class)
        ));

        list.add(Map.of(
            "name", "BOOLEAN",
            "sqlType", java.sql.Types.BOOLEAN,
            "precision", 0,
            "calciteType", SqlTypeName.BOOLEAN.toString(),
            "expressionClass", net.sf.jsqlparser.expression.BooleanValue.class,
            "javaClass", Boolean.class,
            "defaultJavaClass", Boolean.class,
            "converter", new GenericConverter(Boolean.class)
        ));

        list.add(Map.of(
            "name", "DATE",
            "sqlType", java.sql.Types.DATE,
            "precision", 0,
            "calciteType", SqlTypeName.DATE.toString(),
            "expressionClass", net.sf.jsqlparser.expression.DateValue.class,
            "javaClass", Integer.class,
            "defaultJavaClass", java.sql.Date.class,
            "converter", new GenericConverter(java.sql.Date.class)
        ));

        list.add(Map.of(
            "name", "TIMESTAMP",
            "sqlType", java.sql.Types.TIMESTAMP,
            "precision", 0,
            "calciteType", SqlTypeName.TIMESTAMP.toString(),
            "expressionClass", net.sf.jsqlparser.expression.TimestampValue.class,
            "javaClass", Long.class,
            "defaultJavaClass", java.sql.Timestamp.class,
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
				CompletableFuture<QueryContextDTO> futurewal = getPending().get(query.getQueryId()+"toWAL");
		        if(futurewal != null) futurewal.complete(query);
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

	private final cl.telemodem.jdbcservice2.domain.core.ConcurrentLRUCache<String, Boolean> appliedRemoteWalIds =
			new cl.telemodem.jdbcservice2.domain.core.ConcurrentLRUCache<>(10000);

	@Override
	public void handleWalCommit(QueryContextDTO dto) {
		if (dto == null || dto.getQueryId() == null) {
			return;
		}
		if (!Boolean.TRUE.equals(cluster.isLeader())) {
			if (appliedRemoteWalIds.containsKey(dto.getQueryId())) {
				log.debug("Ignoring duplicate remote wal commit {}", dto.getQueryId());
				return;
			}
			appliedRemoteWalIds.put(dto.getQueryId(), Boolean.TRUE);
			log.info("handle remote wal commit {}", dto);
			WAL.save(dto);
		}
	}

	public List<String> getAssignedPartitions() {
		return this.partitions;
	}
	
}
