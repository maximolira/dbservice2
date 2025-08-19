package cl.telemodem.jdbcservice2.infraestructure.output.wal;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import cl.telemodem.jdbcservice2.application.output.WALOutputPort;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.infraestructure.confs.KryoSerializer;
import lombok.extern.log4j.Log4j2;

import java.io.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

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

    private File checkpointFile() {
        return new File(walfilepath, "wal.checkpoint");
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

    
    /** Recupera todos los queries de WAL rotados + actual */
    public List<QueryContextDTO> recover() {
        List<QueryContextDTO> queries = new ArrayList<>();
        synchronized (lock) {
            File dir = new File(walfilepath);
            File[] files = dir.listFiles((d, name) -> name.equals("wal.log") || (name.startsWith("wal-") && name.endsWith(".log")));
            if (files == null || files.length == 0) return queries;

            Arrays.sort(files, Comparator.comparing(File::getName));

            for (File file : files) {
                try (FileInputStream fis = new FileInputStream(file);
                     BufferedInputStream bis = new BufferedInputStream(fis)) {

                    byte[] intBuffer = new byte[4];
                    while (bis.read(intBuffer) == 4) {
                        int size = bytesToInt(intBuffer);
                        byte[] data = new byte[size];
                        if (bis.read(data) != size) break;
                        QueryContextDTO query = kryoSerializer.deserialize(data, QueryContextDTO.class);
                        queries.add(query);
                    }

                } catch (IOException e) {
                    log.error("Error reading WAL file: " + file.getName(), e);
                }
            }
        }
        return queries;
    }

    
    /** Guardar checkpoint */
    public void checkpoint(int lastIndex) {
        synchronized (lock) {
            try (FileWriter fw = new FileWriter(checkpointFile(), false)) {
                fw.write(String.valueOf(lastIndex));
            } catch (IOException e) {
                log.error("Error writing checkpoint", e);
            }

            cleanupOldWALs();
        }
    }

    /** Cargar checkpoint */
    public int loadCheckpoint() {
        File file = checkpointFile();
        if (!file.exists()) return -1;
        try (BufferedReader br = new BufferedReader(new FileReader(file))) {
            return Integer.parseInt(br.readLine());
        } catch (IOException | NumberFormatException e) {
            log.error("Error reading checkpoint", e);
            return -1;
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

    /** Mantener solo el WAL rotado más reciente */
    private void cleanupOldWALs() {
        File dir = new File(walfilepath);
        File[] files = dir.listFiles((d, name) -> name.startsWith("wal-") && name.endsWith(".log"));
        if (files == null || files.length == 0) return;

        Arrays.sort(files, Comparator.comparingLong(f -> Long.parseLong(f.getName().substring(4, f.getName().length() - 4))));

        for (int i = 0; i < files.length - 1; i++) {
            boolean deleted = files[i].delete();
            if (!deleted) log.warn("Failed to delete old WAL file: " + files[i].getName());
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
        return ((bytes[0] & 0xFF) << 24) |
               ((bytes[1] & 0xFF) << 16) |
               ((bytes[2] & 0xFF) << 8) |
               (bytes[3] & 0xFF);
    }
}
