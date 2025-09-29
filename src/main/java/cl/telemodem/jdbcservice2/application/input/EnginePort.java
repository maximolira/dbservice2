package cl.telemodem.jdbcservice2.application.input;

import java.io.File;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;

public interface EnginePort {
	public List<QueryContextDTO> executeStatements(String originalSql, String owner, Boolean isBG,Boolean direct);
	public List<QueryContextDTO> executeStatements(String originalSql,String owner,Boolean direct);
	public List<QueryContextDTO> executeStatements(String originalSql,String owner);
	public Map<String, JdbcSchema> getAllSchemas();
	public File walFile();
	public Map.Entry<List<Long>,List<QueryContextDTO>> getItems();
	public ConcurrentHashMap<String, CompletableFuture<QueryContextDTO>> getPending();
	public void resolveStatements(QueryContextDTO queryDTO, Long lastReadOffset);
	public void handleWalCommit(QueryContextDTO dto);
	public String getClusterID();
}
