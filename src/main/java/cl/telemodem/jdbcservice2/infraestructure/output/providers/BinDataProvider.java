package cl.telemodem.jdbcservice2.infraestructure.output.providers;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import cl.telemodem.jdbcservice2.domain.model.ProviderInfoDTO;
import org.springframework.context.ApplicationContext;

import cl.telemodem.jdbcservice2.application.output.DataProviderOutputPort;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;
import cl.telemodem.jdbcservice2.infraestructure.serializers.KryoSerializer;

public class BinDataProvider implements DataProviderOutputPort {

	private KryoSerializer serializador = new KryoSerializer();
	private File file;
	private final Object fileLock = new Object();

	public BinDataProvider(String tablename){
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		var engine =  appCtx.getBean("engineService", EngineService.class);
		String tablesFilepath = engine.getTablesFilepath();
		this.file = new File(tablesFilepath, "bin-"+tablename+".data");
		try {
            if (file.getParentFile() != null && !file.getParentFile().exists()) {
                file.getParentFile().mkdirs();
            }
            if (!file.exists()) {
                file.createNewFile();
            }
        } catch (IOException e) {
            throw new RuntimeException("Error creating file", e);
        }
	}
	
	@Override
	@SuppressWarnings("unchecked")
	public List<ProviderInfoDTO> getData(int offset, int chunkSize) {
	    synchronized (fileLock) {
	    List<ProviderInfoDTO> result = new ArrayList<>();
	    if (!file.exists() || chunkSize <= 0 || offset < 0) return result;

	    try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
	        int validIndex = 0;

	        while (raf.getFilePointer() < raf.length() && result.size() < chunkSize) {
	            long recordStart = raf.getFilePointer(); // <-- offset real del registro

	            byte flag = raf.readByte();
	            int size = raf.readInt();
	            byte[] data = new byte[size];
	            raf.readFully(data);

	            if (flag == 1) { // solo registros válidos
	                if (validIndex >= offset) {
	                    Map<String, Object> obj = (Map<String, Object>) serializador.deserialize(data, Map.class);
	                    var dto = new ProviderInfoDTO();
	                    dto.setKey(recordStart); 
	                    dto.setValue(obj);
	                    result.add(dto);
	                }
	                validIndex++;
	            }
	        }
	    } catch (IOException e) {
	        throw new RuntimeException("Error reading objects", e);
	    }
	    return result;
	    }
	}

	@Override
	public List<Long> addAll(List<Map<String, Object>> newRows) {
	    synchronized (fileLock) {
	    List<Long> offsets = new ArrayList<>(newRows.size());
	    try (RandomAccessFile raf = new RandomAccessFile(file, "rw")) {
	        raf.seek(raf.length()); // append al final

	        for (Map<String, Object> row : newRows) {
	            long offset = raf.getFilePointer(); 
	            offsets.add(offset);
	            byte[] data = serializador.serialize(row);
	            raf.writeByte(1);         // flag válido
	            raf.writeInt(data.length); 
	            raf.write(data);
	        }
	    } catch (IOException e) {
	        throw new RuntimeException("Error writing objects", e);
	    }
	    return offsets; // posición de cada registro en el archivo
	    }
	}
	
	@Override
	public void update(Map<String, Object> row, Long offset) {
	    if (offset == null || offset < 0) return;
	    synchronized (fileLock) {
	    try (RandomAccessFile raf = new RandomAccessFile(file, "rw")) {
	        raf.seek(offset);
            raf.writeByte(0);
	    } catch (IOException e) {
	        throw new RuntimeException("Error updating record", e);
	    }
	    }
	}

	@Override
	public void close() {
		synchronized (fileLock) {
			this.file.delete();
		}
	}
	public void compact() {
	    synchronized (fileLock) {
	    File tempFile = new File(file.getAbsolutePath() + ".tmp");
	    try (RandomAccessFile raf = new RandomAccessFile(file, "r");
	         RandomAccessFile tempRaf = new RandomAccessFile(tempFile, "rw")) {
	        while (raf.getFilePointer() < raf.length()) {
	            byte flag = raf.readByte();
	            int size = raf.readInt();
	            byte[] data = new byte[size];
	            raf.readFully(data);
	            if (flag == 1) { // solo copiamos registros válidos
	                tempRaf.writeByte(1);
	                tempRaf.writeInt(size);
	                tempRaf.write(data);
	            }
	        }

	    } catch (IOException e) {
	        throw new RuntimeException("Error compacting file", e);
	    }
	    if (!file.delete() || !tempFile.renameTo(file)) {
	        throw new RuntimeException("Error replacing original file during compaction");
	    }
	    }
	}

	@Override
	@SuppressWarnings("unchecked")
	public Map<String, Object> getData(Long offset) {
	    if (offset == null || offset < 0 || !file.exists()) {
	        return null;
	    }
	    synchronized (fileLock) {
	    try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
	        raf.seek(offset); // me posiciono en el inicio del registro
	        byte flag = raf.readByte();
	        int size = raf.readInt();
	        byte[] data = new byte[size];
	        raf.readFully(data);

	        if (flag == 1) { // válido
	            return (Map<String, Object>) serializador.deserialize(data, Map.class);
	        } else {
	            return null; // registro marcado como inválido
	        }
	    } catch (IOException e) {
	        throw new RuntimeException("Error reading record at offset " + offset, e);
	    }
	    }
	}

	@Override
	public Long last() {
		 synchronized (fileLock) {
		 if (!file.exists() || file.length() == 0) {
		        return -1L; // archivo vacío
		 }
		 try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
		        return raf.length();
		 } catch (IOException e) {
		        throw new RuntimeException("Error getting last offset", e);
		 }
		 }
	}

	@Override
	public void rollback(Long offset) {
		if (offset == null || offset < 0) return;
		synchronized (fileLock) {
		try (RandomAccessFile raf = new RandomAccessFile(file, "rw")) {
	        raf.seek(offset);
            raf.writeByte(0);
	    } catch (IOException e) {
	        throw new RuntimeException("Error updating record", e);
	    }
		}
	}

}
