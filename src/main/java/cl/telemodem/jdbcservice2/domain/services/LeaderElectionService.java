package cl.telemodem.jdbcservice2.domain.services;

import com.hazelcast.core.HazelcastInstance;
import com.hazelcast.map.IMap;

import lombok.extern.log4j.Log4j2;

import java.time.Instant;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
@Log4j2
public class LeaderElectionService {

    private static final String LEADER_KEY = "cluster-leader";
    private final HazelcastInstance hazelcastInstance;
    private final String nodeId = "node1";

    @Autowired
    public LeaderElectionService(HazelcastInstance hazelcastInstance) {
        this.hazelcastInstance = hazelcastInstance;
    }

    public void start() {
        Executors.newSingleThreadScheduledExecutor().scheduleAtFixedRate(this::attemptLeadership, 0, 5, TimeUnit.SECONDS);
    }

    private void attemptLeadership() {
        IMap<String, String> map = hazelcastInstance.getMap("leader-map");

        // Si no hay líder o líder expiró
        map.lock(LEADER_KEY);
        try {
            String currentLeader = map.get(LEADER_KEY);
            if (currentLeader == null) {
                // Nos convertimos en líder
                map.put(LEADER_KEY, nodeId);
                log.info("Node " + nodeId + " became leader at " + Instant.now());
            } else if (currentLeader.equals(nodeId)) {
                log.info("Node " + nodeId + " is leader at " + Instant.now());
            } else {
            	log.info("Node " + nodeId + " sees leader: " + currentLeader);
            }
        } finally {
            map.unlock(LEADER_KEY);
        }
    }
}
