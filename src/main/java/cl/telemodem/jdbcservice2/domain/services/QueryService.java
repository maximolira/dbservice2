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

    public void resolve(QueryContextDTO query) throws Exception {
        List<String> members = Arrays.asList(cluster.getMembers().split(","));
        ExecutorService executor = Executors.newFixedThreadPool(members.size());
        List<CompletableFuture<List<Map<String, Object>>>> futures = new ArrayList<>();
        JdbcSchema schema = engine.getAllSchemas().get(engine.getOwner().get());
        DriverManager.registerDriver(new JDBCDriver());

        List<ColumnMeta> metadata = new ArrayList<>();
        if(query.getAffectedNode().equals("all")) {
        	allMembers(query, members, executor, futures, schema, metadata);	
        } else if(query.getDirect()) {
        	query.setAffectedNode(engine.getClusterID());
        	oneMember(query, executor,futures,schema,metadata);
        } else {
        	oneMember(query, executor,futures,schema,metadata);
        }
        

        // Combinar resultados de todos los nodos en una sola lista
        List<Map<String, Object>> allRows = new ArrayList<>();
        for (List<Map<String, Object>> nodeRows : futures.stream().map(CompletableFuture::join).toList()) {
            allRows.addAll(nodeRows);
        }

        executor.shutdown();

        // Crear iterador con metadata
        QueryResultIterator iter = new QueryResultIterator(allRows, metadata);
        query.setResultIterator(iter);
        query.setHasResultSet(true);
        CompletableFuture<QueryContextDTO> futurewal = engine.getPending().get(query.getQueryId()+"toWAL");
        if(futurewal != null) futurewal.complete(query);
    }

	private void oneMember(QueryContextDTO query, ExecutorService executor,
			List<CompletableFuture<List<Map<String, Object>>>> futures, JdbcSchema schema, List<ColumnMeta> metadata) {
		String node = query.getAffectedNode();
		futures.add(CompletableFuture.supplyAsync(() -> {
        	QueryContextConfiguration.setQuery(query);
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
            }
        }, executor));
		
	}

	private void allMembers(QueryContextDTO query, List<String> members, ExecutorService executor,
			List<CompletableFuture<List<Map<String, Object>>>> futures, JdbcSchema schema, List<ColumnMeta> metadata) {
		for (String node : members) {
            futures.add(CompletableFuture.supplyAsync(() -> {
            	QueryContextConfiguration.setQuery(query);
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
                }
            }, executor));
        }
	}

	private List<Map<String, Object>> processRemote(QueryContextDTO query, JdbcSchema schema, List<ColumnMeta> metadata,
			String node) {
		log.info("conectando a nodo {} con url: {}",node,localNode.getEntryUrl(node));
		if(localNode.getEntryUrl(node) != null) {
			String url = localNode.getEntryUrl(node).replace("ws://", "jdbc:service:").replace("/ws/jdbc", "");
			Properties props = new Properties();
			props.setProperty("user", engine.getOwner().get());
			props.setProperty("password", schema.getPwd());
			props.setProperty("direct", "true"); // propiedad extra
			try (Connection conn = DriverManager.getConnection(url, props);
			    Statement stmt = conn.createStatement()) {
				String queryre = this.rewriteSql(query.getQuery(),node);
				log.info("Ejecutando query en nodo remoto {}: {}", node, queryre);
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
				throw new RuntimeException("Error ejecutando query en nodo remoto" + node, e);
			}
		} else {
			try {
				Thread.sleep(1000);
				return this.processRemote(query, schema, metadata, node);	
			} catch (Exception e) {
				e.printStackTrace();
				throw new RuntimeException(e);
			}
			
		}
	}

	private List<Map<String, Object>> processLocal(QueryContextDTO query, List<ColumnMeta> metadata, String node) {
		try (Statement stmt = engine.getCalciteConnection().createStatement()) {
			log.info(this.rewriteSql(query.getQuery(),node));
			String queryre = this.rewriteSql(query.getQuery(),node);
			//String queryre = query.getQuery();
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

        // construimos una condición "dummy" inicial (1=0)
        Expression finalCondition = new EqualsTo(new LongValue(1), new LongValue(1));
        Boolean found = false;
        // procesar tabla principal (from)
        FromItem from = plainSelect.getFromItem();
        if (from instanceof Table table) {
        	found = true;
            EqualsTo condition = new EqualsTo();
            //String tablename = table.getFullyQualifiedName().split("\\.")[1];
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
