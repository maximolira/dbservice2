package cl.telemodem.jdbcservice2.infraestructure.output.tasks;

import com.hazelcast.core.HazelcastInstance;
import com.hazelcast.map.IMap;

import cl.telemodem.jdbcservice2.application.input.ClusterPort;
import cl.telemodem.jdbcservice2.application.output.BackgroundOutputPort;
import lombok.extern.log4j.Log4j2;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service("leaderElectionTask")
@Log4j2
public class LeaderElectionTask implements BackgroundOutputPort {

    private static final String LEADER_KEY = "cluster-leader";
    private final HazelcastInstance hazelcastInstance;

    @Autowired 
    private ClusterPort clusterService;
    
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
        } finally {
            map.unlock(LEADER_KEY);
        }
    }
}
