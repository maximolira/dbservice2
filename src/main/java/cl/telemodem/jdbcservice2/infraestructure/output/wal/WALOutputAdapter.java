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

    @Override
    public void rollback(Long snapshot) {
        synchronized (lock) {
            File wal = walFile();
            if (!wal.exists()) return;

            File tempWal = new File(walfilepath, "wal-temp-" + System.currentTimeMillis() + ".log");

            try (FileInputStream fis = new FileInputStream(wal);
                 BufferedInputStream bis = new BufferedInputStream(fis);
                 FileOutputStream fos = new FileOutputStream(tempWal);
                 BufferedOutputStream bos = new BufferedOutputStream(fos)) {

                while (bis.available() > 0) {
                    byte[] lenBytes = bis.readNBytes(4);
                    if (lenBytes.length < 4) break; // archivo corrupto parcial
                    int len = bytesToInt(lenBytes);

                    byte[] data = bis.readNBytes(len);
                    if (data.length < len) break; // archivo corrupto parcial

                    QueryContextDTO query = kryoSerializer.deserialize(data,QueryContextDTO.class);

                    if (!snapshot.equals(query.getSnapshotId())) {
                        byte[] serialized = kryoSerializer.serialize(query);
                        bos.write(intToBytes(serialized.length));
                        bos.write(serialized);
                    } else {
                        log.debug("Rolled back WAL entry for snapshot {}", snapshot);
                    }
                }
                bos.flush();

                // Reemplazar WAL original con el temporal
                if (!wal.delete()) log.warn("Failed to delete original WAL file");
                if (!tempWal.renameTo(wal)) log.warn("Failed to rename temp WAL file");

            } catch (IOException e) {
                log.error("Error during WAL rollback for snapshot " + snapshot, e);
            }
        }
    }

    private int bytesToInt(byte[] bytes) {
        return ((bytes[0] & 0xFF) << 24)
             | ((bytes[1] & 0xFF) << 16)
             | ((bytes[2] & 0xFF) << 8)
             | (bytes[3] & 0xFF);
    }

}
