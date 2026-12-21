package cl.telemodem.jdbcservice2.domain.services;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.Statement;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.sf.jsqlparser.expression.Expression;

import org.apache.calcite.jdbc.CalciteConnection;
import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import cl.telemodem.jdbcservice2.application.input.ClusterPort;
import cl.telemodem.jdbcservice2.application.output.ClusterOutputPort;
import cl.telemodem.jdbcservice2.domain.core.QueryContextConfiguration;
import cl.telemodem.jdbcservice2.domain.core.QueryResultIterator;
import cl.telemodem.jdbcservice2.domain.core.QueryResultIterator.ColumnMeta;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCDriver;
import lombok.extern.log4j.Log4j2;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.expression.LongValue;
import net.sf.jsqlparser.expression.StringValue;
import net.sf.jsqlparser.expression.operators.conditional.AndExpression;
import net.sf.jsqlparser.expression.operators.relational.EqualsTo;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.statement.select.FromItem;
import net.sf.jsqlparser.statement.select.Join;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;

@Log4j2
@Service
public class QueryService {

    @Autowired
    private EngineService engine;

    @Autowired
    private ClusterPort cluster;

    @Autowired
    private ClusterOutputPort localNode;

    static {
        try {
            DriverManager.registerDriver(new JDBCDriver());
        } catch (Exception e) {
            log.warn("Failed to register JDBCDriver", e);
        }
    }

    public void resolve(QueryContextDTO query) throws Exception {
        List<String> members = Arrays.asList(cluster.getMembers().split(","));
        ExecutorService executor = Executors.newFixedThreadPool(members.size());
        List<CompletableFuture<List<Map<String, Object>>>> futures = new ArrayList<>();
        String effectiveOwner = query.getOwner() != null ? query.getOwner() : engine.getOwner().get();
        JdbcSchema schema = engine.getAllSchemas().get(effectiveOwner);

        List<ColumnMeta> metadata = new ArrayList<>();
        List<Map<String, Object>> allRows = new ArrayList<>();
        CompletableFuture<QueryContextDTO> futurewal = engine.getPending().get(query.getQueryId()+"toWAL");
        try {
            if (shouldUseDistributedCalcite(query, members)) {
                executeDistributedWithCalcite(query, metadata, allRows);
            } else if("all".equals(query.getAffectedNode())) {
            	allMembers(query, members, executor, futures, schema, metadata);	
            } else if(Boolean.TRUE.equals(query.getDirect())) {
            	query.setAffectedNode(engine.getClusterID());
            	oneMember(query, executor,futures,schema,metadata);
            } else {
            	oneMember(query, executor,futures,schema,metadata);
            }

            // Combinar resultados de todos los nodos en una sola lista
            for (List<Map<String, Object>> nodeRows : futures.stream().map(CompletableFuture::join).toList()) {
                allRows.addAll(nodeRows);
            }

            // Crear iterador con metadata
            QueryResultIterator iter = new QueryResultIterator(allRows, metadata);
            query.setResultIterator(iter);
            query.setHasResultSet(true);
            if(futurewal != null) futurewal.complete(query);
        } catch (Exception e) {
            query.setHasError(true);
            query.setException(e);
            if (futurewal != null) futurewal.complete(query);
            throw e;
        } finally {
            executor.shutdown();
        }
    }

    private boolean shouldUseDistributedCalcite(QueryContextDTO query, List<String> members) {
        if (members.size() <= 1 || !Boolean.TRUE.equals(cluster.isLeader())) {
            return false;
        }
        if (!"all".equals(query.getAffectedNode()) || Boolean.TRUE.equals(query.getDirect())) {
            return false;
        }
        String sql = query.getQuery();
        if (sql == null) {
            return false;
        }
        String upperSql = sql.toUpperCase();
        return !upperSql.contains("BASE.") && !upperSql.contains("INFORMATION_SCHEMA.");
    }

    private void executeDistributedWithCalcite(QueryContextDTO query, List<ColumnMeta> metadata, List<Map<String, Object>> allRows) {
        CalciteConnection conn = engine.getCalciteConnection();
        String effectiveOwner = query.getOwner() != null ? query.getOwner() : engine.getOwner().get();
        query.setDistributedScan(true);
        QueryContextConfiguration.setQuery(query);
        engine.getOwner().set(effectiveOwner);
        try (Statement stmt = conn.createStatement()) {
            conn.setSchema(effectiveOwner);
            log.info("Ejecutando plan distribuido Calcite en coordinador: {}", query.getQuery());
            stmt.execute(query.getQuery());
            ResultSet rs = stmt.getResultSet();
            if (rs != null) {
                synchronized (metadata) {
                    if (metadata.isEmpty()) {
                        metadata.addAll(toMetadata(rs.getMetaData()));
                    }
                }
                allRows.addAll(toList(rs));
            }
        } catch (Exception e) {
            log.error("Error ejecutando plan distribuido Calcite: {}", e.getMessage(), e);
            throw new RuntimeException("Error ejecutando query distribuida en coordinador", e);
        } finally {
            query.setDistributedScan(false);
        }
    }

    public List<Object[]> fetchRemotePartitionRows(
            String schemaName,
            String tableName,
            List<String> columns,
            Map<String, SqlTypeName> columnSchema,
            boolean withMvcc) {
        List<String> members = Arrays.asList(cluster.getMembers().split(","));
        List<String> remoteNodes = members.stream()
                .filter(m -> m != null && !m.equals(engine.getClusterID()))
                .toList();
        if (remoteNodes.isEmpty()) {
            return List.of();
        }

        String effectiveOwner = schemaName != null ? schemaName : engine.getOwner().get();
        JdbcSchema schema = engine.getAllSchemas().get(effectiveOwner);
        if (schema == null) {
            throw new IllegalStateException("Schema not found for owner: " + effectiveOwner);
        }

        ExecutorService pool = Executors.newFixedThreadPool(remoteNodes.size());
        List<CompletableFuture<List<Object[]>>> futures = new ArrayList<>();
        try {
            String qualifiedTable = (schemaName != null && !schemaName.isBlank())
                    ? schemaName + "." + tableName
                    : tableName;
            String mvccHint = withMvcc ? "" : " WITH(NO_MVCC)";

            for (String node : remoteNodes) {
                futures.add(CompletableFuture.supplyAsync(() -> {
                    String entryUrl = localNode.getEntryUrl(node);
                    if (entryUrl == null) {
                        throw new IllegalStateException("Entry URL not found for node: " + node);
                    }
                    String url = entryUrl.replace("ws://", "jdbc:service:").replace("/ws/jdbc", "");
                    Properties props = new Properties();
                    props.setProperty("user", effectiveOwner);
                    props.setProperty("password", schema.getPwd());
                    props.setProperty("direct", "true");
                    String remoteSql = "SELECT * FROM " + qualifiedTable + " WHERE MPP_PARTITION = '" + node + "'" + mvccHint;

                    List<Object[]> rows = new ArrayList<>();
                    try (Connection conn = DriverManager.getConnection(url, props);
                         Statement stmt = conn.createStatement()) {
                        stmt.execute(remoteSql);
                        ResultSet rs = stmt.getResultSet();
                        if (rs != null) {
                            while (rs.next()) {
                                Object[] arr = new Object[columns.size()];
                                for (int i = 0; i < columns.size(); i++) {
                                    String col = columns.get(i);
                                    Object raw = rs.getObject(col);
                                    arr[i] = coerceToCalciteType(raw, columnSchema != null ? columnSchema.get(col) : null);
                                }
                                rows.add(arr);
                            }
                        }
                    } catch (Exception e) {
                        throw new RuntimeException("Error fetching remote partition from node " + node, e);
                    }
                    return rows;
                }, pool));
            }

            List<Object[]> combined = new ArrayList<>();
            for (CompletableFuture<List<Object[]>> f : futures) {
                combined.addAll(f.join());
            }
            return combined;
        } finally {
            pool.shutdown();
        }
    }

    private Object coerceToCalciteType(Object raw, SqlTypeName type) {
        if (raw == null || org.json.JSONObject.NULL.equals(raw) || type == null) {
            return org.json.JSONObject.NULL.equals(raw) ? null : raw;
        }
        return switch (type) {
            case INTEGER -> (raw instanceof Number n) ? n.intValue() : Integer.valueOf(raw.toString());
            case BIGINT -> (raw instanceof Number n) ? n.longValue() : Long.valueOf(raw.toString());
            case DOUBLE, DECIMAL, FLOAT -> (raw instanceof Number n) ? n.doubleValue() : Double.valueOf(raw.toString());
            case BOOLEAN -> (raw instanceof Boolean b) ? b : Boolean.valueOf(raw.toString());
            case VARCHAR, CHAR -> raw.toString();
            default -> raw;
        };
    }

	private void oneMember(QueryContextDTO query, ExecutorService executor,
			List<CompletableFuture<List<Map<String, Object>>>> futures, JdbcSchema schema, List<ColumnMeta> metadata) {
		String node = query.getAffectedNode();
		futures.add(CompletableFuture.supplyAsync(() -> {
        	QueryContextConfiguration.setQuery(query);
        	engine.getOwner().set(query.getOwner());
            try {
                if (node.equals(engine.getClusterID())) {
                    return processLocal(query, metadata, node);
                } else {
                	if(cluster.isLeader()) {
                		return processRemote(query, schema, metadata, node);
                	} else {
                		return new ArrayList<>();
                	}
                }
              
            } catch (Exception e) {
                throw new RuntimeException("Error ejecutando query en nodo " + node, e);
            } finally {
                engine.getOwner().set(null);
            }
        }, executor));
		
	}

	private void allMembers(QueryContextDTO query, List<String> members, ExecutorService executor,
			List<CompletableFuture<List<Map<String, Object>>>> futures, JdbcSchema schema, List<ColumnMeta> metadata) {
		for (String node : members) {
            futures.add(CompletableFuture.supplyAsync(() -> {
            	QueryContextConfiguration.setQuery(query);
            	engine.getOwner().set(query.getOwner());
                try {
                    if (node.equals(engine.getClusterID())) {
                        return processLocal(query, metadata, node);
                    } else {
                    	if(cluster.isLeader()) {
                    		return processRemote(query, schema, metadata, node);
                    	} else {
                    		return new ArrayList<>();
                    	}
                    }
                  
                } catch (Exception e) {
                    throw new RuntimeException("Error ejecutando query en nodo " + node, e);
                } finally {
                    engine.getOwner().set(null);
                }
            }, executor));
        }
	}

	private List<Map<String, Object>> processRemote(QueryContextDTO query, JdbcSchema schema, List<ColumnMeta> metadata,
			String node) {
		return processRemote(query, schema, metadata, node, 0);
	}

	private List<Map<String, Object>> processRemote(QueryContextDTO query, JdbcSchema schema, List<ColumnMeta> metadata,
			String node, int attempt) {
		String entryUrl = localNode.getEntryUrl(node);
		log.info("conectando a nodo {} con url: {}", node, entryUrl);
		if (entryUrl != null) {
			String effectiveOwner = query.getOwner() != null ? query.getOwner() : engine.getOwner().get();
			if (schema == null) {
				throw new IllegalStateException("Schema not found for owner: " + effectiveOwner);
			}
			String url = entryUrl.replace("ws://", "jdbc:service:").replace("/ws/jdbc", "");
			Properties props = new Properties();
			props.setProperty("user", effectiveOwner);
			props.setProperty("password", schema.getPwd());
			props.setProperty("direct", "true"); // propiedad extra
			try (Connection conn = DriverManager.getConnection(url, props);
			    Statement stmt = conn.createStatement()) {
				String queryre = this.rewriteSql(query.getQuery(), node);
				log.info("Ejecutando query en nodo remoto {}: {}", node, queryre);
			    stmt.execute(queryre);
			    ResultSet rs = stmt.getResultSet();
			    if (rs == null) {
			        return new ArrayList<>();
			    }

			    synchronized (metadata) {
			        if (metadata.isEmpty()) {
			            metadata.addAll(toMetadata(rs.getMetaData()));
			        }
			    }
			    return toList(rs);
			} catch (Exception e) {
				log.error("Error ejecutando query en nodo remoto {}: {}", node, e.getMessage(), e);
				throw new RuntimeException("Error ejecutando query en nodo remoto " + node, e);
			}
		} else {
			if (attempt >= 3) {
				throw new IllegalStateException("Entry URL not found for node: " + node);
			}
			try {
				Thread.sleep(200);
				return this.processRemote(query, schema, metadata, node, attempt + 1);
			} catch (InterruptedException ie) {
				Thread.currentThread().interrupt();
				throw new RuntimeException(ie);
			}
		}
	}

	private List<Map<String, Object>> processLocal(QueryContextDTO query, List<ColumnMeta> metadata, String node) {
		CalciteConnection conn = engine.getCalciteConnection();
		try (Statement stmt = conn.createStatement()) {
			conn.setSchema(query.getOwner());
			log.info(this.rewriteSql(query.getQuery(),node));
			String queryre = this.rewriteSql(query.getQuery(),node);
			log.info("Ejecutando query en nodo local: {}", queryre);
		    stmt.execute(queryre);
		    ResultSet rs = stmt.getResultSet();
		    synchronized (metadata) {
		        if (metadata.isEmpty()) {
		            metadata.addAll(toMetadata(rs.getMetaData()));
		        }
		    }
		    return toList(rs);
		} catch (Exception e) {
			e.printStackTrace();
			throw new RuntimeException("Error ejecutando query en nodo " + node, e);
		}
	}

    private List<Map<String, Object>> toList(ResultSet rs) throws Exception {
        List<Map<String, Object>> rows = new ArrayList<>();
        ResultSetMetaData meta = rs.getMetaData();
        int columnCount = meta.getColumnCount();
        while (rs.next()) {
            Map<String, Object> row = new LinkedHashMap<>();
            for (int i = 1; i <= columnCount; i++) {
                row.put(meta.getColumnLabel(i).toUpperCase().trim(), rs.getObject(i));
            }
            rows.add(row);
        }
        return rows;
    }

    private List<ColumnMeta> toMetadata(ResultSetMetaData meta) throws Exception {
        List<ColumnMeta> metadata = new ArrayList<>();
        int columnCount = meta.getColumnCount();
        for (int i = 1; i <= columnCount; i++) {
            metadata.add(new ColumnMeta(
                    meta.getColumnLabel(i).toUpperCase().trim(),
                    meta.getColumnTypeName(i),
                    meta.getColumnDisplaySize(i),
                    meta.isNullable(i) == ResultSetMetaData.columnNullable
            ));
        }
        return metadata;
    }
    
    @SuppressWarnings("deprecation")
	private String rewriteSql(String originalSQL, String node) throws JSQLParserException {
        net.sf.jsqlparser.statement.Statement stmt1 = CCJSqlParserUtil.parse(originalSQL);
        Select select = (Select) stmt1;
        PlainSelect plainSelect = (PlainSelect) select.getSelectBody();
        Expression finalCondition = new EqualsTo(new LongValue(1), new LongValue(1));
        Boolean found = false;
        FromItem from = plainSelect.getFromItem();
        if (from instanceof Table table) {
        	found = true;
            EqualsTo condition = new EqualsTo();
            condition.setLeftExpression(new Column((table.getAlias() != null ? table.getAlias().getName()+"." : "") + "MPP_PARTITION"));
            condition.setRightExpression(new StringValue(node));
            finalCondition = new AndExpression(finalCondition, condition);
        }

        // procesar joins (nivel superior solamente)
        if (plainSelect.getJoins() != null) {
            for (Join join : plainSelect.getJoins()) {
                if (join.getRightItem() instanceof Table table) {
                	found = true;
                    EqualsTo condition = new EqualsTo();
                    condition.setLeftExpression(new Column((table.getAlias() != null ? table.getAlias().getName() : table.getName()) + ".MPP_PARTITION"));
                    condition.setRightExpression(new StringValue(node));
                    finalCondition = new AndExpression(finalCondition, condition);
                }
            }
        }

        if(found) {
        	if (plainSelect.getWhere() != null) {
                plainSelect.setWhere(new AndExpression(plainSelect.getWhere(), finalCondition));
            } else {
                plainSelect.setWhere(finalCondition);
            }	
        }
        return plainSelect.toString();
    }

}
