package cl.telemodem.jdbcservice2.infraestructure.input.consumers;


import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import cl.telemodem.jdbcservice2.application.input.EnginePort;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.infraestructure.confs.KryoSerializer;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.log4j.Log4j2;
import java.io.File;
import java.io.RandomAccessFile;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

@Log4j2
@Service
public class WALConsumer {

    private KryoSerializer kryoSerializer = new KryoSerializer();
	
	@Autowired
    private EnginePort engine;
	
	@Value("${wal.active}")
	private Integer walFlag;
	
	private volatile boolean running = true;
	private long lastReadOffset = 0L;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    @PostConstruct
    public void start() {
    	if(walFlag.equals(1))
    		executor.submit(this::run);
    }


    public void run() {
        while (running) {
            try {
                File walFile = engine.walFile();

                // Si el archivo no existe, esperamos y reintentamos
                if (!walFile.exists()) {
                    TimeUnit.SECONDS.sleep(1);
                    continue;
                }

                try (RandomAccessFile raf = new RandomAccessFile(walFile, "r")) {
                    raf.seek(lastReadOffset);

                    while (raf.getFilePointer() < raf.length()) {
                        byte[] intBuffer = new byte[4];
                        if (raf.read(intBuffer) != 4) break;

                        int size = bytesToInt(intBuffer);
                        byte[] data = new byte[size];
                        if (raf.read(data) != size) break;

                        QueryContextDTO dto = kryoSerializer.deserialize(data, QueryContextDTO.class);
                        handleQuery(dto,lastReadOffset);

                        lastReadOffset = raf.getFilePointer();
                    }
                }

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                log.error("Error reading WAL in consumer", e);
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
    }

    private int bytesToInt(byte[] bytes) {
        return ((bytes[0] & 0xFF) << 24) |
               ((bytes[1] & 0xFF) << 16) |
               ((bytes[2] & 0xFF) << 8) |
               (bytes[3] & 0xFF);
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
