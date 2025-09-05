package cl.telemodem.jdbcservice2.infraestructure.output.wal;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import cl.telemodem.jdbcservice2.application.output.WALOutputPort;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.infraestructure.confs.KryoSerializer;
import lombok.extern.log4j.Log4j2;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;


@Log4j2
@Service
public class WALBinOutputAdapter implements WALOutputPort {

    @Value("${wal.filepath}")
    private String walfilepath;

    @Value("${wal.max-size-bytes}") // 10 MB por default
    private long maxFileSize;

    private KryoSerializer kryoSerializer = new KryoSerializer();
    private Long lastReadOffset = 0L;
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

                while (true) {
                    byte[] lenBytes = bis.readNBytes(4);
                    if (lenBytes.length < 4) break; // EOF o archivo truncado
                    int len = bytesToInt(lenBytes);

                    byte[] data = bis.readNBytes(len);
                    if (data.length < len) break; // truncado

                    QueryContextDTO query = kryoSerializer.deserialize(data, QueryContextDTO.class);

                    if (!snapshot.equals(query.getSnapshotId())) {
                        byte[] serialized = kryoSerializer.serialize(query);
                        bos.write(intToBytes(serialized.length));
                        bos.write(serialized);
                    } else {
                        log.debug("Rolled back WAL entry for snapshot {}", snapshot);
                    }
                }
                bos.flush();
            } catch (IOException e) {
                log.error("Error during WAL rollback (writing temp) for snapshot {}", snapshot, e);
                return;
            }

            // Reemplazo atómico
            try {
                Files.move(tempWal.toPath(), wal.toPath(),
                        StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
                log.info("WAL rollback completed, replaced original WAL safely");
            } catch (IOException e) {
                log.error("Critical error replacing WAL file atomically", e);
                // Si falla ATOMIC_MOVE, intentar al menos REPLACE_EXISTING normal
                try {
                    Files.move(tempWal.toPath(), wal.toPath(),
                            StandardCopyOption.REPLACE_EXISTING);
                    log.warn("WAL replaced without atomic guarantee (FS might not support it)");
                } catch (IOException ex) {
                    log.error("Rollback failed, WAL may be inconsistent!", ex);
                }
            }
        }
    }

    
    public Map.Entry<List<Long>, List<QueryContextDTO>> getItems(Integer maxBatchSize) {
        List<QueryContextDTO> list = new ArrayList<>();
        List<Long> offsets = new ArrayList<>();
        try {
            File walFile = walFile();
            if (!walFile.exists()) return null;

            try (RandomAccessFile raf = new RandomAccessFile(walFile, "r")) {
                raf.seek(lastReadOffset);

                while (raf.getFilePointer() < raf.length() && list.size() < maxBatchSize) {
                    byte[] intBuffer = new byte[4];
                    if (raf.read(intBuffer) != 4) break;

                    int size = bytesToInt(intBuffer);
                    byte[] data = new byte[size];
                    if (raf.read(data) != size) break;

                    QueryContextDTO dto = kryoSerializer.deserialize(data, QueryContextDTO.class);
                    lastReadOffset = raf.getFilePointer();
                    list.add(dto);
                    offsets.add(lastReadOffset);
                }

                return list.isEmpty() ? null : new AbstractMap.SimpleEntry<>(offsets, list);
            }
        } catch (Exception e) {
            throw new RuntimeException(e);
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

    private int bytesToInt(byte[] bytes) {
        return ((bytes[0] & 0xFF) << 24)
             | ((bytes[1] & 0xFF) << 16)
             | ((bytes[2] & 0xFF) << 8)
             | (bytes[3] & 0xFF);
    }

}
