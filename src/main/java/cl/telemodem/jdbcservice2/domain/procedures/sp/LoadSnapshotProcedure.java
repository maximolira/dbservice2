package cl.telemodem.jdbcservice2.domain.procedures.sp;

import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.context.ApplicationContext;
import cl.telemodem.jdbcservice2.domain.core.QueryResultIterator;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.procedures.VolatileProcedure;
import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;
import cl.telemodem.jdbcservice2.domain.types.ProcedureExecutor;
import cl.telemodem.jdbcservice2.domain.types.SaveableMutableTable;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;
import cl.telemodem.jdbcservice2.infraestructure.output.providers.BinDataProvider;
import cl.telemodem.jdbcservice2.infraestructure.output.providers.ColumnarDataProvider;
import cl.telemodem.jdbcservice2.infraestructure.output.providers.HashMapDataProvider;
import cl.telemodem.jdbcservice2.infraestructure.output.wal.WALBinOutputAdapter;
import cl.telemodem.jdbcservice2.infraestructure.serializers.KryoSerializer;

public class LoadSnapshotProcedure extends ProcedureExecutor implements VolatileProcedure {

	@Override
	public String getComments() {
		return "Procedimiento para cargar un respaldo de tipo snapshot";
	}

	@Override
	public LinkedHashMap<String, SqlTypeName> getTypes() {
		LinkedHashMap<String, SqlTypeName> map = new LinkedHashMap<>();
		map.put("SNAPSHOT_FILE", SqlTypeName.VARCHAR);
		return map;
	}

	@Override
	public QueryResultIterator run(QueryContextDTO context, Map<String, Object> params, Long snapshot) {
	    if (params == null || params.get("SNAPSHOT_FILE") == null) {
	        throw new IllegalArgumentException("SNAPSHOT_FILE parameter is required");
	    }
	    String snapFname = params.get("SNAPSHOT_FILE").toString();
	    KryoSerializer kryo = new KryoSerializer();
	    Map<String, JdbcSchema> loadedSchemas = new LinkedHashMap<>();
	    Path zipPath = Paths.get(snapFname);
	    Long lastOffset = 0L;
	    if (!Files.exists(zipPath)) {
	        throw new RuntimeException("Snapshot file not found: " + snapFname);
	    }
	    try (ZipInputStream zis = new ZipInputStream(Files.newInputStream(zipPath))) {
	        ZipEntry entry;
	        while ((entry = zis.getNextEntry()) != null) {
	            if (entry.isDirectory() || !entry.getName().endsWith(".snapshot")) {
	                zis.closeEntry();
	                continue;
	            }
	            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
	            byte[] tmp = new byte[8192];
	            int n;
	            while ((n = zis.read(tmp)) != -1) {
	                buffer.write(tmp, 0, n);
	            }
	            byte[] data = buffer.toByteArray();
	            JdbcSchema schema = kryo.deserialize(data, JdbcSchema.class);
	            lastOffset = lastOffset < schema.getLastReadOffset() ? schema.getLastReadOffset():lastOffset;
	            String schemaName = entry.getName().replace(".snapshot", "");
	            loadedSchemas.put(schemaName, schema);
	            zis.closeEntry();
	        }
	        
	        var shemaNames = new ArrayList<>(loadedSchemas.keySet());
	        for (Iterator<String> iterator = shemaNames.iterator(); iterator.hasNext();) {
				String schemaName = iterator.next();
				var schema = loadedSchemas.get(schemaName);
				var tablasMap = schema.getTableMap();
				var tableNames = new ArrayList<>(tablasMap.keySet());
				for (Iterator<String> iterator2 = tableNames.iterator(); iterator2.hasNext();) {
					String tablename = iterator2.next();
					if(tablasMap.get(tablename) instanceof SaveableMutableTable) {
						SaveableMutableTable table = (SaveableMutableTable) tablasMap.get(tablename);
						if(table.getTableType().equals("BIN")) {
							table.attach(new BinDataProvider(tablename));
						} else if(table.getTableType().equals("COLUMNS")) {
							table.attach(new ColumnarDataProvider());
						} else if(table.getTableType().equals("HASHMAP")) {
							table.attach(new HashMapDataProvider());
						}
						table.reconstructIndexes();
					}
				}
			}
	        ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
			var engine = appCtx.getBean("engineService", cl.telemodem.jdbcservice2.domain.services.EngineService.class);
			engine.connect(loadedSchemas);
			var walAdapter =  appCtx.getBean("wALBinOutputAdapter", WALBinOutputAdapter.class);
			walAdapter.setLastReadOffset(lastOffset);
			return new QueryResultIterator(
				    List.of(Map.of("OUTPUT_CODE", "OK")),
				    List.of(new QueryResultIterator.ColumnMeta("OUTPUT_CODE", "VARCHAR", 2, false))
			);
	    } catch (Exception e) {
	        throw new RuntimeException("Error loading snapshot from file " + snapFname, e);
	    }
	}


}
