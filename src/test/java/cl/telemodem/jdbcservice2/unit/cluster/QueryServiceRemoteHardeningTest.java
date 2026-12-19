package cl.telemodem.jdbcservice2.unit.cluster;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.Statement;
import java.sql.Types;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import org.apache.calcite.jdbc.CalciteConnection;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import cl.telemodem.jdbcservice2.application.input.ClusterPort;
import cl.telemodem.jdbcservice2.application.output.ClusterOutputPort;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.services.QueryService;

class QueryServiceRemoteHardeningTest {

    private QueryService setupQueryService(EngineService engine, ClusterPort cluster, ClusterOutputPort localNode) {
        when(engine.getPending()).thenReturn(new ConcurrentHashMap<>());
        QueryService qs = new QueryService();
        ReflectionTestUtils.setField(qs, "engine", engine);
        ReflectionTestUtils.setField(qs, "cluster", cluster);
        ReflectionTestUtils.setField(qs, "localNode", localNode);
        return qs;
    }

    @Test
    void queryServiceHandlesMissingRemoteEntryUrlWithoutInfiniteLoop() {
        EngineService engine = mock(EngineService.class);
        ClusterPort cluster = mock(ClusterPort.class);
        ClusterOutputPort localNode = mock(ClusterOutputPort.class);

        when(cluster.getMembers()).thenReturn("node-1,node-2");
        when(cluster.isLeader()).thenReturn(true);
        when(engine.getClusterID()).thenReturn("node-1");
        when(engine.getOwner()).thenReturn(new AtomicReference<>("ADMIN"));
        when(engine.getAllSchemas()).thenReturn(new ConcurrentHashMap<>(Map.of("ADMIN", new JdbcSchema())));
        when(localNode.getEntryUrl("node-2")).thenReturn(null);

        QueryService qs = setupQueryService(engine, cluster, localNode);

        QueryContextDTO q = new QueryContextDTO();
        q.setQueryId("q-missing-url");
        q.setQuery("SELECT * FROM ADMIN.T");
        q.setOwner("ADMIN");
        q.setAffectedNode("node-2");
        q.setDirect(false);

        assertThrows(CompletionException.class, () -> qs.resolve(q));
        verify(localNode, atLeast(4)).getEntryUrl("node-2");
    }

    @Test
    void queryServiceHandlesUnreachableRemoteNodeAndNullSchema() {
        EngineService engine = mock(EngineService.class);
        ClusterPort cluster = mock(ClusterPort.class);
        ClusterOutputPort localNode = mock(ClusterOutputPort.class);

        when(cluster.getMembers()).thenReturn("node-1,node-2");
        when(cluster.isLeader()).thenReturn(true);
        when(engine.getClusterID()).thenReturn("node-1");
        when(engine.getOwner()).thenReturn(new AtomicReference<>("ADMIN"));
        when(engine.getAllSchemas()).thenReturn(new ConcurrentHashMap<>());
        when(localNode.getEntryUrl("node-2")).thenReturn("ws://localhost:65432/ws/jdbc");

        QueryService qs = setupQueryService(engine, cluster, localNode);

        QueryContextDTO q = new QueryContextDTO();
        q.setQueryId("q-null-schema");
        q.setQuery("SELECT * FROM ADMIN.T");
        q.setOwner("ADMIN");
        q.setAffectedNode("node-2");
        q.setDirect(false);

        assertThrows(CompletionException.class, () -> qs.resolve(q));
    }

    @Test
    void queryServiceAllMembersFollowerSkipsRemoteAndExecutesLocal() throws Exception {
        EngineService engine = mock(EngineService.class);
        ClusterPort cluster = mock(ClusterPort.class);
        ClusterOutputPort localNode = mock(ClusterOutputPort.class);

        CalciteConnection calciteConn = mock(CalciteConnection.class);
        Statement stmt = mock(Statement.class);
        ResultSet rs = mock(ResultSet.class);
        ResultSetMetaData meta = mock(ResultSetMetaData.class);

        when(cluster.getMembers()).thenReturn("node-1,node-2");
        when(cluster.isLeader()).thenReturn(false);
        when(engine.getClusterID()).thenReturn("node-1");
        when(engine.getOwner()).thenReturn(new AtomicReference<>("ADMIN"));
        when(engine.getAllSchemas()).thenReturn(new ConcurrentHashMap<>(Map.of("ADMIN", new JdbcSchema())));
        when(engine.getCalciteConnection()).thenReturn(calciteConn);
        QueryService qs = setupQueryService(engine, cluster, localNode);
        CompletableFuture<QueryContextDTO> pendingFuture = new CompletableFuture<>();
        when(engine.getPending()).thenReturn(new ConcurrentHashMap<>(Map.of("q-localtoWAL", pendingFuture)));

        when(calciteConn.createStatement()).thenReturn(stmt);
        when(stmt.getResultSet()).thenReturn(rs);
        when(rs.getMetaData()).thenReturn(meta);
        when(meta.getColumnCount()).thenReturn(1);
        when(meta.getColumnLabel(1)).thenReturn("ID");
        when(meta.getColumnTypeName(1)).thenReturn("INTEGER");
        when(meta.getColumnDisplaySize(1)).thenReturn(10);
        when(meta.isNullable(1)).thenReturn(ResultSetMetaData.columnNullable);
        when(rs.next()).thenReturn(true, false);
        when(rs.getObject(1)).thenReturn(99);

        QueryContextDTO q = new QueryContextDTO();
        q.setQueryId("q-local");
        q.setQuery("SELECT ID FROM ADMIN.T");
        q.setOwner("ADMIN");
        q.setAffectedNode("all");
        q.setDirect(false);

        qs.resolve(q);

        assertTrue(q.getHasResultSet());
        assertTrue(pendingFuture.isDone());
        assertTrue(q.getResultIterator().hasNext());
        assertEquals(99, q.getResultIterator().next().get("ID"));
        verify(localNode, never()).getEntryUrl("node-2");
    }

    @Test
    void queryServiceRewriteSqlInjectsPartitionForSingleTableAndJoins() {
        QueryService qs = new QueryService();
        String single = ReflectionTestUtils.invokeMethod(qs, "rewriteSql",
                "SELECT * FROM ADMIN.T WHERE ID = 1", "node-1");
        assertNotNull(single);
        assertTrue(single.contains("MPP_PARTITION = 'node-1'"));

        String joined = ReflectionTestUtils.invokeMethod(qs, "rewriteSql",
                "SELECT * FROM ADMIN.T t1 JOIN ADMIN.U u1 ON t1.ID = u1.ID", "node-2");
        assertNotNull(joined);
        assertTrue(joined.contains("t1.MPP_PARTITION = 'node-2'"));
        assertTrue(joined.contains("u1.MPP_PARTITION = 'node-2'"));
    }

    @Test
    void queryServiceDirectOverridesAffectedNodeToLocalClusterId() throws Exception {
        EngineService engine = mock(EngineService.class);
        ClusterPort cluster = mock(ClusterPort.class);
        ClusterOutputPort localNode = mock(ClusterOutputPort.class);

        CalciteConnection calciteConn = mock(CalciteConnection.class);
        Statement stmt = mock(Statement.class);
        ResultSet rs = mock(ResultSet.class);
        ResultSetMetaData meta = mock(ResultSetMetaData.class);

        when(cluster.getMembers()).thenReturn("node-1,node-2");
        when(engine.getClusterID()).thenReturn("node-1");
        when(engine.getOwner()).thenReturn(new AtomicReference<>("ADMIN"));
        when(engine.getAllSchemas()).thenReturn(new ConcurrentHashMap<>(Map.of("ADMIN", new JdbcSchema())));
        when(engine.getCalciteConnection()).thenReturn(calciteConn);
        when(engine.getPending()).thenReturn(new ConcurrentHashMap<>());

        when(calciteConn.createStatement()).thenReturn(stmt);
        when(stmt.getResultSet()).thenReturn(rs);
        when(rs.getMetaData()).thenReturn(meta);
        when(meta.getColumnCount()).thenReturn(1);
        when(meta.getColumnLabel(1)).thenReturn("ID");
        when(meta.getColumnTypeName(1)).thenReturn("INTEGER");
        when(meta.getColumnDisplaySize(1)).thenReturn(10);
        when(meta.isNullable(1)).thenReturn(ResultSetMetaData.columnNullable);
        when(rs.next()).thenReturn(false);

        QueryService qs = setupQueryService(engine, cluster, localNode);

        QueryContextDTO q = new QueryContextDTO();
        q.setQueryId("q-direct");
        q.setQuery("SELECT ID FROM ADMIN.T");
        q.setOwner("ADMIN");
        q.setAffectedNode("node-2");
        q.setDirect(true);

        qs.resolve(q);

        assertEquals("node-1", q.getAffectedNode());
        assertTrue(q.getHasResultSet());
        verify(localNode, never()).getEntryUrl(anyString());
    }
}
