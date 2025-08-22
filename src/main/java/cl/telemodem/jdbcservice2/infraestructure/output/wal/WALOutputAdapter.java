package cl.telemodem.jdbcservice2.infraestructure.output.wal;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import cl.telemodem.jdbcservice2.application.output.WALOutputPort;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.infraestructure.confs.KryoSerializer;
import lombok.extern.log4j.Log4j2;
import java.io.*;

@Log4j2
@Service
public class WALOutputAdapter implements WALOutputPort {

    @Value("${wal.filepath}")
    private String walfilepath;

    @Value("${wal.max-size-bytes}") // 10 MB por default
    private long maxFileSize;

    private KryoSerializer kryoSerializer = new KryoSerializer();

    private final Object lock = new Object();

    public File walFile() {
        return new File(walfilepath, "wal.log");
    }
    /** Commit de un query al WAL, thread-safe */
    public void commit(QueryContextDTO query) {
        synchronized (lock) {
            try {
                rotateIfNeeded();
                try (FileOutputStream fos = new FileOutputStream(walFile(), true);
                     BufferedOutputStream bos = new BufferedOutputStream(fos)) {
                    byte[] data = kryoSerializer.serialize(query);
                    bos.write(intToBytes(data.length));
                    bos.write(data);
                    bos.flush();
                }
            } catch (IOException e) {
                log.error("Error writing WAL", e);
            }
        }
    }

    
    /** Rotación automática del WAL actual si supera el tamaño máximo */
    private void rotateIfNeeded() {
        File file = walFile();
        if (file.exists() && file.length() >= maxFileSize) {
            File rotated = new File(walfilepath, "wal-" + System.currentTimeMillis() + ".log");
            boolean ok = file.renameTo(rotated);
            if (!ok) log.warn("Failed to rotate WAL file");
        }
    }

    private byte[] intToBytes(int value) {
        return new byte[]{
                (byte) (value >> 24),
                (byte) (value >> 16),
                (byte) (value >> 8),
                (byte) value
        };
    }

}
