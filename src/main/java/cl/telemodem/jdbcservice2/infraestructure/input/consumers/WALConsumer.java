package cl.telemodem.jdbcservice2.infraestructure.input.consumers;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import cl.telemodem.jdbcservice2.application.input.EnginePort;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.log4j.Log4j2;
import java.util.Iterator;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

@Log4j2
@Service
public class WALConsumer {
	
	@Autowired
    private EnginePort engine;
	
	@Value("${wal.active}")
	private Integer walFlag;
	
	@Value("${workers.partitions}")
	private Integer partitions;
	
	private volatile boolean running = true;
    private ExecutorService executor;
    

    @PostConstruct
    public void start() {
        if (walFlag.equals(1)) {
        	executor = Executors.newFixedThreadPool(partitions); 
            for (int i = 0; i < partitions; i++) {
                final int partitionId = i;
                executor.submit(() -> runWorker(partitionId));
            }
        }
    }

    public void runWorker(Integer partitionId) {
        while (running) {
            try {
            	var values = engine.getItems();
                if(values != null) {
                	var offsets = values.getKey();
                	var listDTO = values.getValue();
                	Integer index = 0;
                	for (Iterator<QueryContextDTO> iterator = listDTO.iterator(); iterator.hasNext();) {
        				QueryContextDTO queryContextDTO = iterator.next();
        				queryContextDTO.setPartition(partitionId);
        				handleQuery(queryContextDTO,offsets.get(index));
        				index++;
        			}	
                }	
			} catch (Exception e) {
				e.printStackTrace();
			}
        	try {
                TimeUnit.MILLISECONDS.sleep(50); // Polling
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }


    /** Manejo del QueryContextDTO leído del WAL */
    private void handleQuery(QueryContextDTO dto, Long lastReadOffset) {
        log.info("Consumed query from WAL offset:: {} dto::{}", lastReadOffset,dto);
        engine.resolveStatements(dto,lastReadOffset);
        CompletableFuture<QueryContextDTO> future = engine.getPending().remove(dto.getQueryId());
        if(future != null) future.complete(dto);
    }
    
        
    @PreDestroy
    public void stop() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(3, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
        }
    }
    
  }
