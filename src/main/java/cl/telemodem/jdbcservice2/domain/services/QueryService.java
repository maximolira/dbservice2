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
import java.util.Properties;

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

        for (String node : members) {
            futures.add(CompletableFuture.supplyAsync(() -> {
            	QueryContextConfiguration.setQuery(query);
                try {
                    if (node.equals(engine.getClusterID()) ) {
                        try (Statement stmt = engine.getCalciteConnection().createStatement()) {
                            log.info("Ejecutando query en nodo local: {}", query.getQuery());
                            stmt.execute(query.getQuery());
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
                    } else {
                    	if(cluster.isLeader()) {
                    		String url = localNode.getEntryUrl(node).replace("ws://", "jdbc:service:").replace("/ws/jdbc", "");
                            Properties props = new Properties();
                            props.setProperty("user", engine.getOwner().get());
                            props.setProperty("password", schema.getPwd());
                            props.setProperty("direct", "true"); // propiedad extra
                            props.setProperty("respondAs", node); // propiedad extra
                            try (Connection conn = DriverManager.getConnection(url, props);
                                 Statement stmt = conn.createStatement()) {
                                log.info("Ejecutando query en nodo remoto {}: {}", node, query.getQuery());
                                stmt.execute(query.getQuery());
                                ResultSet rs = stmt.getResultSet();

                                synchronized (metadata) {
                                    if (metadata.isEmpty()) {
                                        metadata.addAll(toMetadata(rs.getMetaData()));
                                    }
                                }
                                return toList(rs);
                            }
                    	} else {
                    		return new ArrayList<>();
                    	}
                    }
                  
                } catch (Exception e) {
                    throw new RuntimeException("Error ejecutando query en nodo " + node, e);
                }
            }, executor));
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
}
