package cl.telemodem.jdbcservice2.application.input;

import com.hazelcast.map.IMap;

public interface ClusterPort {
	public void becameLeader(String clusterID, IMap<String, String> map);
	public void continueLeader(String clusterID, IMap<String, String> map);
	public void notLeader(String ownClusterID, String leaderClusterID, IMap<String, String> map);
	public String getEntryEndpointUrl();
	public String getStompEndpointUrl();
	public Boolean isLeader();
	public String getMembers();
	public String getEntryEndpointLocal();
}
