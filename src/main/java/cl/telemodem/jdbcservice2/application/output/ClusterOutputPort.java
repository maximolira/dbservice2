package cl.telemodem.jdbcservice2.application.output;


public interface ClusterOutputPort extends BackgroundOutputPort {
	public String getEntryUrl(String clusterID);
	public Boolean remoteHearthbeetValidation(String clusterID, Long acceptableIntervalMillis);
	public String getPartitionAttende(String node);
}