package cl.telemodem.jdbcservice2.infraestructure.output.tasks;

import com.hazelcast.core.HazelcastInstance;
import com.hazelcast.map.IMap;

import cl.telemodem.jdbcservice2.application.input.ClusterPort;
import cl.telemodem.jdbcservice2.application.output.ClusterOutputPort;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.infraestructure.serializers.KryoSerializer;
import lombok.extern.log4j.Log4j2;

import java.lang.reflect.Type;
import java.util.Arrays;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.messaging.converter.ByteArrayMessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

@Service("leaderElectionTask")
@Log4j2
public class LeaderElectionTask implements ClusterOutputPort {

    private static final String LEADER_KEY = "cluster-leader";

    private final HazelcastInstance hazelcastInstance;

    @Autowired 
    private ClusterPort clusterService;

    @Autowired
    private EngineService engine;

    @Value("${cluster.members}")
    private List<String> members;

    @Value("${cluster.clusterID}")
    private String clusterID;

    private ScheduledExecutorService scheduler;
    private volatile StompSession stompSession;

    @Autowired
    public LeaderElectionTask(HazelcastInstance hazelcastInstance) {
        this.hazelcastInstance = hazelcastInstance;
    }

    @Override
    public void start() {
        scheduler = Executors.newSingleThreadScheduledExecutor();
        scheduler.scheduleAtFixedRate(this::attemptLeadership, 0, 60, TimeUnit.SECONDS);
    }

    @Override
    public void stop() {
        if (scheduler != null && !scheduler.isShutdown()) {
            log.info("Shutting down LeaderElectionTask...");
            scheduler.shutdown();
            try {
                if (!scheduler.awaitTermination(5, TimeUnit.SECONDS)) {
                    scheduler.shutdownNow();
                }
            } catch (InterruptedException e) {
                scheduler.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
        disconnectStomp();
    }

    private void attemptLeadership() {
        IMap<String, String> map = hazelcastInstance.getMap("leader-map");
        map.lock(LEADER_KEY);
        try {
            String currentLeader = map.get(LEADER_KEY);

            if (currentLeader == null) {
                map.put(LEADER_KEY, clusterID);
                clusterService.becameLeader(clusterID, map);
                reconnectStomp(clusterID);
            } else if (currentLeader.equals(clusterID)) {
                clusterService.continueLeader(clusterID, map);
            } else {
                clusterService.notLeader(clusterID, currentLeader, map);
                reconnectStomp(currentLeader);
            }

        } catch (InterruptedException | ExecutionException | TimeoutException e) {
            log.error("Error en attemptLeadership", e);
        } finally {
            map.unlock(LEADER_KEY);
        }
    }

    private synchronized void reconnectStomp(String targetCluster) throws InterruptedException, ExecutionException, TimeoutException {
        disconnectStomp();

        WebSocketStompClient stompClient = new WebSocketStompClient(new StandardWebSocketClient());
        stompClient.setMessageConverter(new ByteArrayMessageConverter());
        WebSocketHttpHeaders handshakeHeaders = new WebSocketHttpHeaders(new HttpHeaders());
        StompHeaders connectHeaders = new StompHeaders();

        String url = clusterService.getStompEndpointUrl();


        stompSession = stompClient.connectAsync(url, handshakeHeaders, connectHeaders, new StompSessionHandlerAdapter() {})
                .get(60, TimeUnit.SECONDS);

        stompSession.subscribe("/topic/wal", new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return byte[].class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                QueryContextDTO dto = new KryoSerializer().deserialize((byte[]) payload, QueryContextDTO.class);
                log.info("evento dentro del cluster:: {}", dto);
                engine.handleWalCommit(dto);
            }
        });

        log.info("Suscrito a nodo líder {} vía STOMP", targetCluster);
    }

    private synchronized void disconnectStomp() {
        if (stompSession != null && stompSession.isConnected()) {
            try {
                stompSession.disconnect();
                log.info("Desconectado del STOMP anterior");
            } catch (Exception e) {
                log.warn("Error desconectando STOMP", e);
            } finally {
                stompSession = null;
            }
        }
    }

    @Override
    public String getEntryUrl(String clusterID) {
        IMap<String, String> map = hazelcastInstance.getMap("leader-map");
        return map.get(clusterID + "_entry");
    }

    @Override
    public String getPartitionAttende(String node) {
        IMap<String, String> map = hazelcastInstance.getMap("leader-map");
        String nodeReturned = "";
        Long intervalShort = Long.MAX_VALUE;
        for (Iterator<String> iterator = members.iterator(); iterator.hasNext();) {
            String nodem = iterator.next();
            if (!nodem.equals(node)) {
                String value = map.get(nodem + "_partitions");
                List<String> partitions = (value != null && !value.isEmpty())
                        ? Arrays.asList(value.split(","))
                        : Collections.emptyList();
                if (partitions.contains(node)) {
                    String valueHb = map.get(nodem);
                    Long lastHeartbeat = Long.parseLong(valueHb);
                    if (intervalShort > lastHeartbeat) {
                        intervalShort = lastHeartbeat;
                        nodeReturned = nodem;
                    }
                }
            }
        }
        return nodeReturned;
    }

    @Override
    public Boolean remoteHearthbeetValidation(String clusterID, Long acceptableIntervalMillis) {
        IMap<String, String> map = hazelcastInstance.getMap("leader-map");
        String value = map.get(clusterID);
        if (value == null) {
            return false;
        }
        Long lastHeartbeat = Long.parseLong(value);
        Long now = System.currentTimeMillis();
        return (now - lastHeartbeat) <= acceptableIntervalMillis;
    }
}
