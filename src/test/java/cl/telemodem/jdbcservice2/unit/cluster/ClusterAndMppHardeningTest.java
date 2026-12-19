package cl.telemodem.jdbcservice2.unit.cluster;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kie.api.runtime.KieContainer;
import org.kie.api.runtime.KieSession;
import org.springframework.context.ApplicationContext;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import com.hazelcast.core.HazelcastInstance;
import com.hazelcast.map.IMap;

import cl.telemodem.jdbcservice2.application.input.ClusterPort;
import cl.telemodem.jdbcservice2.application.input.EnginePort;
import cl.telemodem.jdbcservice2.application.output.WALOutputPort;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.mpp.ConfigClusterRouter;
import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;
import cl.telemodem.jdbcservice2.domain.services.ClusterService;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.infraestructure.input.controllers.WALStompController;
import cl.telemodem.jdbcservice2.infraestructure.output.publishers.StompPublisher;
import cl.telemodem.jdbcservice2.infraestructure.output.tasks.CatalogSnapshotTask;
import cl.telemodem.jdbcservice2.infraestructure.output.tasks.LeaderElectionTask;
import cl.telemodem.jdbcservice2.infraestructure.serializers.KryoSerializer;

class ClusterAndMppHardeningTest {

    @Test
    @SuppressWarnings("unchecked")
    void clusterServiceTransitionsBetweenLeaderAndFollower() {
        ClusterService cluster = new ClusterService();
        ReflectionTestUtils.setField(cluster, "stompEndpointLocal", "ws://n1:8080/ws/wal");
        ReflectionTestUtils.setField(cluster, "entryEndpointLocal", "ws://n1:8080/ws/jdbc");
        ReflectionTestUtils.setField(cluster, "clusterID", "node-1");
        ReflectionTestUtils.setField(cluster, "members", "node-1,node-2");
        ReflectionTestUtils.setField(cluster, "partitions", List.of("node-1"));

        IMap<String, String> map = mock(IMap.class);
        when(map.get("entryEndpoint")).thenReturn("ws://n2:8080/ws/jdbc");
        when(map.get("stompEndpoint")).thenReturn("ws://n2:8080/ws/wal");

        // Before first election, isLeader() must safely return false (no NPE)
        assertFalse(cluster.isLeader());

        cluster.becameLeader("node-1", map);
        assertTrue(cluster.isLeader());
        assertEquals("ws://n1:8080/ws/jdbc", cluster.getEntryEndpointUrl());
        assertEquals("ws://n1:8080/ws/wal", cluster.getStompEndpointUrl());

        cluster.continueLeader("node-1", map);
        assertTrue(cluster.isLeader());

        cluster.notLeader("node-1", "node-2", map);
        assertFalse(cluster.isLeader());
        assertEquals("ws://n2:8080/ws/jdbc", cluster.getEntryEndpointUrl());
        assertEquals("ws://n2:8080/ws/wal", cluster.getStompEndpointUrl());
    }

    @Test
    void configClusterRouterResolvesDeterministicTargets() {
        ConfigClusterRouter router = new ConfigClusterRouter("n1,n2,n3");
        assertEquals(3, router.getMembers().size());

        String target1 = router.resolveTargetNode("row-abc-123");
        String target2 = router.resolveTargetNode("row-abc-123");
        assertEquals(target1, target2);
        assertTrue(router.getMembers().contains(target1));

        // String with Integer.MIN_VALUE hashCode must still resolve to a valid member
        String minHashTarget = router.resolveTargetNode("polygenelubricants");
        assertTrue(router.getMembers().contains(minHashTarget));
    }

    @Test
    void catalogSnapshotTaskCreatesIncrementalSnapshotsAndRecoversFromCorruptZip(@TempDir Path tempDir) throws Exception {
        EnginePort engine = mock(EnginePort.class);
        JdbcSchema s1 = new JdbcSchema();
        s1.setName("ADMIN");
        s1.setLastReadOffset(10L);
        Map<String, JdbcSchema> schemas = new ConcurrentHashMap<>();
        schemas.put("ADMIN", s1);
        when(engine.getAllSchemas()).thenReturn(schemas);

        CatalogSnapshotTask task = new CatalogSnapshotTask();
        ReflectionTestUtils.setField(task, "engine", engine);
        ReflectionTestUtils.setField(task, "filepath", tempDir.toString());

        // First snapshot creation
        task.runEveryMinute();
        Path zipPath = tempDir.resolve("catalog-snapshots.zip");
        assertTrue(Files.exists(zipPath));

        // Second run with same offset (skips rewrite)
        task.runEveryMinute();
        assertTrue(Files.exists(zipPath));

        // Third run with advanced offset (updates entry)
        s1.setLastReadOffset(25L);
        task.runEveryMinute();
        assertTrue(Files.exists(zipPath));

        // Corrupt ZIP file should be handled and regenerated cleanly
        Files.write(zipPath, new byte[]{0x01, 0x02, 0x03});
        task.runEveryMinute();
        assertTrue(Files.size(zipPath) > 10);

        task.stop();
    }

    @Test
    void walStompControllerAppliesRemoteCommitsIgnoresSelfAndRejectsCorruptPayload() {
        EnginePort engine = mock(EnginePort.class);
        when(engine.getClusterID()).thenReturn("node-1");

        WALStompController controller = new WALStompController();
        ReflectionTestUtils.setField(controller, "engine", engine);

        QueryContextDTO dto = new QueryContextDTO();
        dto.setQueryId("q-stomp");
        byte[] payload = new KryoSerializer().serialize(dto);

        // Same clusterID -> does not apply commit
        byte[] sameRes = controller.receiveWal(payload, "node-1");
        assertArrayEquals(payload, sameRes);
        verify(engine, never()).handleWalCommit(any());

        // Different clusterID -> applies commit
        byte[] remoteRes = controller.receiveWal(payload, "node-2");
        assertArrayEquals(payload, remoteRes);
        verify(engine, times(1)).handleWalCommit(argThat(d -> "q-stomp".equals(d.getQueryId())));

        // Corrupt payload -> throws RuntimeException
        assertThrows(RuntimeException.class, () -> controller.receiveWal(new byte[]{0x01, 0x02}, "node-2"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void leaderElectionTaskHandlesElectionRenewalFollowerAndUnlocksOnOfferFailure() {
        HazelcastInstance hz = mock(HazelcastInstance.class);
        IMap<String, String> map = mock(IMap.class);
        ClusterPort clusterPort = mock(ClusterPort.class);
        when(hz.<String, String>getMap("leader-map")).thenReturn(map);
        when(clusterPort.getStompEndpointUrl()).thenReturn("ws://localhost:65432/ws/wal");

        LeaderElectionTask task = new LeaderElectionTask(hz);
        ReflectionTestUtils.setField(task, "clusterService", clusterPort);
        ReflectionTestUtils.setField(task, "clusterID", "node-1");

        // 1. No leader -> becameLeader
        when(map.get("cluster-leader")).thenReturn(null);
        ReflectionTestUtils.invokeMethod(task, "attemptLeadership");
        verify(map).put("cluster-leader", "node-1");
        verify(clusterPort).becameLeader("node-1", map);
        verify(map, times(1)).unlock("cluster-leader");

        // 2. Self is leader -> continueLeader
        when(map.get("cluster-leader")).thenReturn("node-1");
        ReflectionTestUtils.invokeMethod(task, "attemptLeadership");
        verify(clusterPort).continueLeader("node-1", map);
        verify(map, times(2)).unlock("cluster-leader");

        // 3. Another node is leader -> notLeader
        when(map.get("cluster-leader")).thenReturn("node-2");
        ReflectionTestUtils.invokeMethod(task, "attemptLeadership");
        verify(clusterPort).notLeader("node-1", "node-2", map);
        verify(map, times(3)).unlock("cluster-leader");

        task.stop();
    }

    @Test
    void engineHandleWalCommitIsIdempotentAndSkipsLeader() {
        EngineService engine = new EngineService();
        ClusterPort cluster = mock(ClusterPort.class);
        WALOutputPort wal = mock(WALOutputPort.class);
        ReflectionTestUtils.setField(engine, "cluster", cluster);
        ReflectionTestUtils.setField(engine, "WAL", wal);

        // Null dto or null queryId -> no-op
        engine.handleWalCommit(null);
        engine.handleWalCommit(new QueryContextDTO());
        verify(wal, never()).save(any());

        QueryContextDTO dto = new QueryContextDTO();
        dto.setQueryId("wal-dup-1");

        // Leader ignores remote wal commit
        when(cluster.isLeader()).thenReturn(true);
        engine.handleWalCommit(dto);
        verify(wal, never()).save(any());

        // Follower applies once and deduplicates redelivery
        when(cluster.isLeader()).thenReturn(false);
        engine.handleWalCommit(dto);
        engine.handleWalCommit(dto);
        verify(wal, times(1)).save(dto);
    }

    @Test
    void stompPublisherSendsMessagesReconnectsSafelyAndStopsCleanly() {
        EnginePort engine = mock(EnginePort.class);
        when(engine.getClusterID()).thenReturn("node-1");

        StompPublisher publisher = new StompPublisher();
        ReflectionTestUtils.setField(publisher, "engine", engine);
        ReflectionTestUtils.setField(publisher, "stompEndpoint", "ws://localhost:65432/ws/wal");

        // Null arguments are safe no-ops
        publisher.sendMessage(null, new byte[]{1});
        publisher.sendMessage("/app/wal", null);

        // Connected session sends with clusterID header
        StompSession session = mock(StompSession.class);
        WebSocketStompClient client = mock(WebSocketStompClient.class);
        when(session.isConnected()).thenReturn(true);
        ReflectionTestUtils.setField(publisher, "stompSession", session);
        ReflectionTestUtils.setField(publisher, "stompClient", client);

        publisher.sendMessage("/app/wal", new byte[]{1, 2, 3});
        verify(session).send(argThat((StompHeaders h) ->
                "/app/wal".equals(h.getDestination()) && "node-1".equals(h.getFirst("clusterID"))),
                eq(new byte[]{1, 2, 3}));

        when(session.isConnected()).thenReturn(true);
        publisher.stop();
        verify(session).disconnect();
        verify(client).stop();

        // Disconnected session attempts reconnect and does not throw on unreachable endpoint
        when(session.isConnected()).thenReturn(false);
        publisher.sendMessage("/app/wal", new byte[]{4});
    }

    @Test
    void engineOwnerIsIsolatedPerThreadAndResolveStatementsDisposesKieSessionOnError() throws Exception {
        EngineService engine = new EngineService();

        // Thread-local owner isolation
        engine.getOwner().set("USER_A");
        AtomicReference<String> otherThreadOwner = new AtomicReference<>("UNSET");
        Thread t = new Thread(() -> {
            otherThreadOwner.set(engine.getOwner().get());
            engine.getOwner().set("USER_B");
        });
        t.start();
        t.join();
        assertNull(otherThreadOwner.get());
        assertEquals("USER_A", engine.getOwner().get());

        // resolveStatements disposes KieSession in finally even when fireAllRules throws
        KieContainer kieContainer = mock(KieContainer.class);
        KieSession kieSession = mock(KieSession.class);
        ApplicationContext appCtx = mock(ApplicationContext.class);
        cl.telemodem.jdbcservice2.application.output.WALOutputPort wal =
                mock(cl.telemodem.jdbcservice2.application.output.WALOutputPort.class);

        when(kieContainer.newKieSession()).thenReturn(kieSession);
        when(kieSession.getAgenda()).thenThrow(new RuntimeException("drools boom"));
        when(appCtx.getBeansWithAnnotation(any())).thenReturn(Map.of());
        when(wal.rollback(99L)).thenReturn(List.of());

        ReflectionTestUtils.setField(engine, "kieContainer", kieContainer);
        ReflectionTestUtils.setField(engine, "context", appCtx);
        ReflectionTestUtils.setField(engine, "WAL", wal);
        ReflectionTestUtils.setField(engine, "schemas", new ConcurrentHashMap<>());

        QueryContextDTO dto = new QueryContextDTO();
        dto.setQueryId("q-err");
        dto.setOwner("ADMIN");
        dto.setSnapshotId(99L);

        engine.resolveStatements(dto, 1L);
        verify(kieSession, times(1)).dispose();
        verify(wal, times(1)).rollback(99L);
    }
}
