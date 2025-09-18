package cl.telemodem.jdbcservice2.domain.mpp;

public interface ClusterRouter {
	String resolveTargetNode(String mvccRowId);
}
