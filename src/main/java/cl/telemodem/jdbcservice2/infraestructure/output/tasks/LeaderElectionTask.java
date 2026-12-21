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
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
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
    
    @Value("${cluster.clusterID}")
    private String clusterID;
    
    private java.util.concurrent.ScheduledExecutorService scheduler;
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
            scheduler.shutdown(); // no acepta nuevas tareas
            try {
                if (!scheduler.awaitTermination(5, TimeUnit.SECONDS)) {
                    log.warn("Scheduler did not terminate in 5 seconds, forcing shutdown...");
                    scheduler.shutdownNow(); // fuerza la detención
                }
            } catch (InterruptedException e) {
                log.error("Interrupted while shutting down scheduler", e);
                scheduler.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
    }
    
    @SuppressWarnings("null")
	private void attemptLeadership() {
        IMap<String, String> map = hazelcastInstance.getMap("leader-map");

        // Si no hay líder o líder expiró
        map.lock(LEADER_KEY);
        try {
            String currentLeader = map.get(LEADER_KEY);
            
            if (currentLeader == null) {
                // Nos convertimos en líder
                map.put(LEADER_KEY, clusterID);
                clusterService.becameLeader(clusterID,map);
            } else if (currentLeader.equals(clusterID)) {
            	clusterService.continueLeader(clusterID,map);
            } else {
            	clusterService.notLeader(clusterID, currentLeader,map);
            }
            offer();
        } catch (InterruptedException e) {
			// TODO Auto-generated catch block
			e.printStackTrace();
		} catch (ExecutionException e) {
			// TODO Auto-generated catch block
			e.printStackTrace();
		} catch (TimeoutException e) {
			// TODO Auto-generated catch block
			e.printStackTrace();
		} finally {
            map.unlock(LEADER_KEY);
        }
    }
    public void offer() throws InterruptedException, ExecutionException, TimeoutException {
        WebSocketStompClient stompClient = new WebSocketStompClient(new StandardWebSocketClient());
        stompClient.setMessageConverter(new ByteArrayMessageConverter());
        WebSocketHttpHeaders handshakeHeaders = new WebSocketHttpHeaders(new HttpHeaders());
        StompHeaders connectHeaders = new StompHeaders();
        StompSession session = stompClient.connectAsync(
                clusterService.getStompEndpointUrl(),
                handshakeHeaders,
                connectHeaders,
                new StompSessionHandlerAdapter() {}
        ).get(60, TimeUnit.SECONDS);
        session.subscribe("/topic/wal", new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return byte[].class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
            	QueryContextDTO dto = new KryoSerializer().deserialize((byte[]) payload, QueryContextDTO.class);
            	log.info("evento dentro del cluster:: {}",dto);
            	engine.handleWalCommit(dto);
            }
        });
    }

	@Override
	public String getEntryUrl(String clusterID) {
		IMap<String, String> map = hazelcastInstance.getMap("leader-map");
		return map.get(clusterID+"_entry");
	}
}
