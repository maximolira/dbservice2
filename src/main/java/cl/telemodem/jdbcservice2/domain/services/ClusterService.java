package cl.telemodem.jdbcservice2.domain.services;

import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import com.hazelcast.map.IMap;
import cl.telemodem.jdbcservice2.application.input.ClusterPort;
import lombok.Getter;
import lombok.extern.log4j.Log4j2;

@Log4j2
@Service
public class ClusterService implements ClusterPort {

	@Value("${cluster.stomp.endpoint}")
	private String stompEndpointLocal;
	
	@Getter
	@Value("${cluster.entry.endpoint}")
	private String entryEndpointLocal;
	
	@Value("${cluster.clusterID}")
	private String clusterID;
	
	@Getter
	@Value("${cluster.members}")
	private String members;
	
	@Value("${cluster.partitions}")
	private List<String> partitions;
	
	@Getter
	private final AtomicReference<String> leaderClusterID = new AtomicReference<String>();
	@Getter
	private final AtomicReference<String> entryEndpoint = new AtomicReference<String>();
	@Getter
	private final AtomicReference<String> stompEndpoint = new AtomicReference<String>();
	

	@SuppressWarnings("null")
	@Override
	public void becameLeader(String clusterID,IMap<String, String> map) {
		this.leaderClusterID.set(clusterID);
		log.info("Node " + clusterID + " became leader at " + Instant.now());	
		map.put("stompEndpoint", stompEndpointLocal);
		map.put("entryEndpoint",entryEndpointLocal);
		map.put("updatedAt", Long.valueOf(new Date().getTime()).toString());
		entryEndpoint.set(entryEndpointLocal);
		stompEndpoint.set(stompEndpointLocal);
		map.put(clusterID, Long.valueOf(new Date().getTime()).toString());
		map.put(clusterID+"_entry", entryEndpointLocal);
		map.put(clusterID+"_partitions",String.join(",", partitions));
	}
	@SuppressWarnings("null")
	public void continueLeader(String clusterID,IMap<String, String> map) {
		this.leaderClusterID.set(clusterID);
		map.put("stompEndpoint", stompEndpointLocal);
		map.put("entryEndpoint",entryEndpointLocal);
		map.put("updatedAt", Long.valueOf(new Date().getTime()).toString());
		map.put(clusterID+"_entry", entryEndpointLocal);
		map.put(clusterID+"_partitions",String.join(",", partitions));
		log.info("Node " + clusterID + " is leader at " + Instant.now());
		entryEndpoint.set(entryEndpointLocal);
		stompEndpoint.set(stompEndpointLocal);
	}
	@SuppressWarnings("null")
	public void notLeader(String ownClusterID, String leaderClusterID,IMap<String, String> map) {
		this.leaderClusterID.set(leaderClusterID);
		entryEndpoint.set(map.get("entryEndpoint"));
		stompEndpoint.set(map.get("stompEndpoint"));
		map.put(clusterID, Long.valueOf(new Date().getTime()).toString());
		map.put(clusterID+"_entry", entryEndpointLocal);
		map.put(clusterID+"_partitions",String.join(",", partitions));
		log.info("Node " + ownClusterID + " sees leader: " + leaderClusterID + " at "+Instant.now());
	}
	@Override
	public String getEntryEndpointUrl() {
		return entryEndpoint.get();
	}
	@Override
	public String getStompEndpointUrl() {
		return stompEndpoint.get();
	}
	@Override
	public Boolean isLeader() {
		return clusterID != null && clusterID.equals(leaderClusterID.get());
	}
}
