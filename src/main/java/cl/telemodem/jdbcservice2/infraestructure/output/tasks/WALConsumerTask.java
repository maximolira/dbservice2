package cl.telemodem.jdbcservice2.infraestructure.output.tasks;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import cl.telemodem.jdbcservice2.application.input.EnginePort;
import cl.telemodem.jdbcservice2.application.output.BackgroundOutputPort;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import lombok.extern.log4j.Log4j2;
import java.util.Iterator;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

@Log4j2
@Service("walConsumer")
public class WALConsumerTask implements BackgroundOutputPort{
	
	@Autowired
    private EnginePort engine;
	
	@Value("${wal.active}")
	private Integer walFlag;
	private volatile boolean running = true;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    

    @Override
    public void start() {
    	if(walFlag.equals(1))
    		executor.submit(this::run);
    }

    public void run() {
        while (running) {
            runOnly();
        }
    }

	public void runOnly() {
		try {
			var values = engine.getItems();
		    if(values != null) {
		    	var offsets = values.getKey();
		    	var listDTO = values.getValue();
		    	Integer index = 0;
		    	for (Iterator<QueryContextDTO> iterator = listDTO.iterator(); iterator.hasNext();) {
					QueryContextDTO queryContextDTO = iterator.next();
					if(!queryContextDTO.getUndone()) {
						handleQuery(queryContextDTO,offsets.get(index));
						index++;	
					}
					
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


    /** Manejo del QueryContextDTO leído del WAL */
    private void handleQuery(QueryContextDTO dto, Long lastReadOffset) {
        log.info("Consumed query from WAL offset:: {} dto::{} node:::{}", lastReadOffset,dto,engine.getClusterID());
        engine.resolveStatements(dto,lastReadOffset);
        CompletableFuture<QueryContextDTO> future = engine.getPending().get(dto.getQueryId());
        if(future != null) future.complete(dto);
    }
    
        
    @Override
    public void stop() {
        running = false;  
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
