package cl.telemodem.jdbcservice2.unit.cluster;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import org.apache.calcite.config.CalciteConnectionProperty;
import org.apache.calcite.jdbc.CalciteConnection;
import org.apache.calcite.sql.type.SqlTypeName;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;

import cl.telemodem.jdbcservice2.application.input.ClusterPort;
import cl.telemodem.jdbcservice2.application.output.ClusterOutputPort;
import cl.telemodem.jdbcservice2.domain.core.MetricsAspect;
import cl.telemodem.jdbcservice2.domain.core.QueryContextConfiguration;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.services.ProfileService;
import cl.telemodem.jdbcservice2.domain.services.QueryService;
import cl.telemodem.jdbcservice2.domain.types.SaveableMutableTable;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;
import cl.telemodem.jdbcservice2.infraestructure.output.providers.HashMapDataProvider;

class DistributedCalcitePlanTest {

    @Test
    void calciteAggregatesGroupByOrderAndLimitAcrossLocalAndRemotePartitions() throws Exception {
        ApplicationContext ctx = mock(ApplicationContext.class);
        EngineService engine = mock(EngineService.class);
        ProfileService profile = mock(ProfileService.class);
        QueryService queryService = mock(QueryService.class);
        MetricsAspect metrics = new MetricsAspect();

        when(engine.getChunkSize()).thenReturn(500);
        when(engine.getOwner()).thenReturn(new AtomicReference<>("ADMIN"));
        when(profile.isAbleTo(anyString(), anyString(), anyString())).thenReturn(true);
        when(ctx.getBean("engineService", EngineService.class)).thenReturn(engine);
        when(ctx.getBean("profileService", ProfileService.class)).thenReturn(profile);
        when(ctx.getBean("metricsAspect", MetricsAspect.class)).thenReturn(metrics);
        when(ctx.getBean(QueryService.class)).thenReturn(queryService);
        new ApplicationContextUtils().setApplicationContext(ctx);

        // Local partition has 2 rows
        HashMapDataProvider localProvider = new HashMapDataProvider();
        long now = System.currentTimeMillis();
        localProvider.addAll(List.of(
                Map.of("ID", 1, "NAME", "Ana", "AGE", 20, "MVCC_ROW_ID", "r1", "MVCC_VALID_FROM", now - 1000, "MVCC_VALID_TO", Long.MAX_VALUE),
                Map.of("ID", 2, "NAME", "Luis", "AGE", 30, "MVCC_ROW_ID", "r2", "MVCC_VALID_FROM", now - 1000, "MVCC_VALID_TO", Long.MAX_VALUE)
        ));

        Map<String, SqlTypeName> colSchema = new LinkedHashMap<>();
        colSchema.put("ID", SqlTypeName.INTEGER);
        colSchema.put("NAME", SqlTypeName.VARCHAR);
        colSchema.put("AGE", SqlTypeName.INTEGER);
        colSchema.put("MVCC_VALID_FROM", SqlTypeName.BIGINT);
        colSchema.put("MVCC_VALID_TO", SqlTypeName.BIGINT);

        SaveableMutableTable table = new SaveableMutableTable();
        table.setTablename("T");
        table.setOwner1("ADMIN");
        table.setColumnSchema(colSchema);
        table.attach(localProvider);

        // Build Calcite protoRowType
        table.setProtoRowType(tf -> {
            var b = tf.builder();
            colSchema.forEach((k, v) -> b.add(k, tf.createSqlType(v)).nullable(true));
            return b.build();
        });

        // Remote partitions return 3 rows
        when(queryService.fetchRemotePartitionRows(eq("ADMIN"), eq("T"), anyList(), anyMap(), eq(true)))
                .thenReturn(List.of(
                        new Object[]{3, "Ana", 40, now - 1000, Long.MAX_VALUE},
                        new Object[]{4, "Eva", 50, now - 1000, Long.MAX_VALUE},
                        new Object[]{5, "Bob", 10, now - 1000, Long.MAX_VALUE}
                ));

        JdbcSchema schema = new JdbcSchema();
        schema.setName("ADMIN");
        schema.getTableMap().put("T", table);

        Properties info = new Properties();
        info.setProperty(CalciteConnectionProperty.LEX.camelName(), "JAVA");
        info.setProperty(CalciteConnectionProperty.CASE_SENSITIVE.camelName(), "false");
        try (CalciteConnection conn = (CalciteConnection) DriverManager.getConnection("jdbc:calcite:", info)) {
            conn.getRootSchema().add("ADMIN", schema);
            conn.setSchema("ADMIN");

            QueryContextDTO q = new QueryContextDTO();
            q.setQueryId("dist-1");
            q.setOwner("ADMIN");
            q.setSnapshotId(now);
            q.setWithMvcc(true);
            q.setCollectStatistics(false);
            q.setDistributedScan(true);
            QueryContextConfiguration.setQuery(q);

            try (Statement stmt = conn.createStatement()) {
                // 1. Global COUNT(*)
                try (ResultSet rs = stmt.executeQuery("SELECT COUNT(*) AS CANTIDAD FROM ADMIN.T")) {
                    assertTrue(rs.next());
                    assertEquals(5, rs.getInt("CANTIDAD"));
                    assertFalse(rs.next());
                }

                // 2. Global SUM, AVG, MIN, MAX
                try (ResultSet rs = stmt.executeQuery(
                        "SELECT SUM(AGE) AS TOTAL, AVG(AGE) AS PROM, MIN(AGE) AS MIN_AGE, MAX(AGE) AS MAX_AGE FROM ADMIN.T")) {
                    assertTrue(rs.next());
                    assertEquals(150, rs.getInt("TOTAL"));
                    assertEquals(30, rs.getInt("PROM"));
                    assertEquals(10, rs.getInt("MIN_AGE"));
                    assertEquals(50, rs.getInt("MAX_AGE"));
                }

                // 3. Global GROUP BY + ORDER BY + LIMIT
                try (ResultSet rs = stmt.executeQuery(
                        "SELECT NAME, COUNT(*) AS C FROM ADMIN.T GROUP BY NAME ORDER BY NAME ASC LIMIT 2")) {
                    assertTrue(rs.next());
                    assertEquals("Ana", rs.getString("NAME"));
                    assertEquals(2, rs.getInt("C"));
                    assertTrue(rs.next());
                    assertEquals("Bob", rs.getString("NAME"));
                    assertEquals(1, rs.getInt("C"));
                    assertFalse(rs.next());
                }
            }
        }
    }

    @Test
    void queryServiceRoutesLeaderAllQueriesToCalciteAndCoercesRemoteTypes() throws Exception {
        EngineService engine = mock(EngineService.class);
        ClusterPort cluster = mock(ClusterPort.class);
        ClusterOutputPort localNode = mock(ClusterOutputPort.class);
        CalciteConnection calciteConn = mock(CalciteConnection.class);
        Statement stmt = mock(Statement.class);

        when(cluster.getMembers()).thenReturn("node-1,node-2");
        when(cluster.isLeader()).thenReturn(true);
        when(engine.getClusterID()).thenReturn("node-1");
        when(engine.getOwner()).thenReturn(new AtomicReference<>("ADMIN"));
        when(engine.getAllSchemas()).thenReturn(new ConcurrentHashMap<>(Map.of("ADMIN", new JdbcSchema())));
        when(engine.getCalciteConnection()).thenReturn(calciteConn);
        when(engine.getPending()).thenReturn(new ConcurrentHashMap<>());
        when(calciteConn.createStatement()).thenReturn(stmt);
        when(stmt.getResultSet()).thenReturn(null);

        QueryService qs = new QueryService();
        ReflectionTestUtils.setField(qs, "engine", engine);
        ReflectionTestUtils.setField(qs, "cluster", cluster);
        ReflectionTestUtils.setField(qs, "localNode", localNode);

        // Leader + affectedNode=all + non-BASE query executes once via Calcite (not per-node)
        QueryContextDTO q = new QueryContextDTO();
        q.setQueryId("q-dist");
        q.setQuery("SELECT COUNT(*) FROM ADMIN.T");
        q.setOwner("ADMIN");
        q.setAffectedNode("all");
        q.setDirect(false);

        qs.resolve(q);
        assertFalse(q.isDistributedScan()); // reset in finally
        verify(stmt, times(1)).execute("SELECT COUNT(*) FROM ADMIN.T");

        // fetchRemotePartitionRows fails cleanly if remote entryUrl is missing
        when(localNode.getEntryUrl("node-2")).thenReturn(null);
        assertThrows(CompletionException.class, () ->
                qs.fetchRemotePartitionRows("ADMIN", "T", List.of("ID"), Map.of("ID", SqlTypeName.INTEGER), true));

        // coerceToCalciteType handles all types & JSONObject.NULL
        assertNull((Object) ReflectionTestUtils.invokeMethod(qs, "coerceToCalciteType", JSONObject.NULL, SqlTypeName.INTEGER));
        assertEquals(Integer.valueOf(7), ReflectionTestUtils.invokeMethod(qs, "coerceToCalciteType", 7L, SqlTypeName.INTEGER));
        assertEquals(Long.valueOf(7L), ReflectionTestUtils.invokeMethod(qs, "coerceToCalciteType", 7, SqlTypeName.BIGINT));
        assertEquals(Double.valueOf(3.5), ReflectionTestUtils.invokeMethod(qs, "coerceToCalciteType", "3.5", SqlTypeName.DOUBLE));
        assertEquals(Boolean.TRUE, ReflectionTestUtils.invokeMethod(qs, "coerceToCalciteType", "true", SqlTypeName.BOOLEAN));
        assertEquals("42", ReflectionTestUtils.invokeMethod(qs, "coerceToCalciteType", 42, SqlTypeName.VARCHAR));
    }
}
