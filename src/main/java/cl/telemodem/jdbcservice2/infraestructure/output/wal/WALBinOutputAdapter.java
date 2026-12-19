package cl.telemodem.jdbcservice2.infraestructure.output.wal;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import cl.telemodem.jdbcservice2.application.output.WALOutputPort;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.infraestructure.serializers.KryoSerializer;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.log4j.Log4j2;
import java.io.*;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;


@Log4j2
@Service("wALBinOutputAdapter")
public class WALBinOutputAdapter implements WALOutputPort {

    @Value("${wal.filepath}")
    private String walfilepath;

    @Value("${wal.max-size-bytes}") // 10 MB por default
    private long maxFileSize;

    private KryoSerializer kryoSerializer = new KryoSerializer();
    
    @Getter
    @Setter
    private Long lastReadOffset = 0L;
    private final Object lock = new Object();

    public File walFile() {
        return new File(walfilepath, "wal.log");
    }
    /** Commit de un query al WAL, thread-safe */
    public byte[] commit(QueryContextDTO query) {
        synchronized (lock) {
            try {
                rotateIfNeeded();
                try (FileOutputStream fos = new FileOutputStream(walFile(), true);
                     BufferedOutputStream bos = new BufferedOutputStream(fos)) {
                    byte[] data = kryoSerializer.serialize(query);
                    bos.write(intToBytes(data.length));
                    bos.write(data);
                    bos.flush();
                    return data;
                }
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }
    }

    @Override
    public List<String> rollback(Long snapshot) {
    	List<String> queryIds = new ArrayList<>();
        synchronized (lock) {
            File wal = walFile();
            if (!wal.exists()) return null;

            try (RandomAccessFile raf = new RandomAccessFile(wal, "rw")) {
                long pointer = 0;

                while (pointer < raf.length()) {
                    raf.seek(pointer);

                    // Leer tamaño
                    byte[] lenBytes = new byte[4];
                    if (raf.read(lenBytes) != 4) break;
                    int len = bytesToInt(lenBytes);

                    // Leer datos
                    byte[] data = new byte[len];
                    if (raf.read(data) != len) break;

                    // Deserializar
                    QueryContextDTO query = kryoSerializer.deserialize(data, QueryContextDTO.class);

                    // Si coincide el snapshot, marcar undone
                    if (snapshot.equals(query.getSnapshotId()) && (!query.getUndone())) {
                        query.setUndone(true);
                        queryIds.add(query.getQueryId());
                        byte[] serialized = kryoSerializer.serialize(query);

                        if (serialized.length != len) {
                            // Idealmente el tamaño debe ser igual para no romper offsets.
                            // Si cambia el tamaño, se debería crear un WAL temporal o reservar un padding fijo.
                            throw new IOException("Rollback cannot modify entry size in-place");
                        }

                        // Escribir de nuevo en el mismo offset
                        raf.seek(pointer + 4); // saltar el int que indica tamaño
                        raf.write(serialized);

                        log.info("Rolled back WAL entry for snapshot {}", snapshot);
                    }

                    pointer = raf.getFilePointer();
                }

            } catch (IOException e) {
                log.error("Error during WAL rollback for snapshot {}", snapshot, e);
            }
        }
		return queryIds;
    }

    
    public Map.Entry<List<Long>, List<QueryContextDTO>> getItems(Integer maxBatchSize) {
        List<QueryContextDTO> list = new ArrayList<>();
        List<Long> offsets = new ArrayList<>();
        synchronized (lock) {
            try {
                File walFile = walFile();
                if (!walFile.exists()) return null;
                try (RandomAccessFile raf = new RandomAccessFile(walFile, "r")) {
                    if (lastReadOffset > raf.length()) {
                        lastReadOffset = 0L;
                    }
                    raf.seek(lastReadOffset);
                    while (raf.getFilePointer() < raf.length() && list.size() < maxBatchSize) {
                        byte[] intBuffer = new byte[4];
                        if (raf.read(intBuffer) != 4) break;
                        int size = bytesToInt(intBuffer);
                        long remaining = raf.length() - raf.getFilePointer();
                        if (size <= 0 || size > remaining) {
                            log.warn("Corrupt or truncated WAL entry size {} (remaining {})", size, remaining);
                            break;
                        }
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
    }
    
    
    /** Rotación automática del WAL actual si supera el tamaño máximo */
    private void rotateIfNeeded() {
        File file = walFile();
        if (file.exists() && file.length() >= maxFileSize) {
            File rotated = new File(walfilepath, "wal-" + System.currentTimeMillis() + ".log");
            boolean ok = file.renameTo(rotated);
            if (ok) {
                lastReadOffset = 0L;
            } else {
                log.warn("Failed to rotate WAL file");
            }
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
	@Override
	public void save(QueryContextDTO dto) {
		synchronized (lock) {
            try {
                rotateIfNeeded();
                try (FileOutputStream fos = new FileOutputStream(walFile(), true);
                     BufferedOutputStream bos = new BufferedOutputStream(fos)) {
                    byte[] data = kryoSerializer.serialize(dto);
                    bos.write(intToBytes(data.length));
                    bos.write(data);
                    bos.flush();
                }
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }
	}

}
