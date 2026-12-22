package cl.telemodem.jdbcservice2.domain.procedures.sp;

import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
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
import cl.telemodem.jdbcservice2.infraestructure.serializers.KryoSerializer;

public class SaveSnapshotProcedure extends ProcedureExecutor implements VolatileProcedure {

	@Override
	public String getComments() {
		return "Procedimiento para guardar un respaldo";
	}

	@Override
	public LinkedHashMap<String, SqlTypeName> getTypes() {
		LinkedHashMap<String, SqlTypeName> map = new LinkedHashMap<>();
		map.put("SNAPSHOT_FILE", SqlTypeName.VARCHAR);
		return map;
	}

	@Override
	public QueryResultIterator run(QueryContextDTO context, Map<String, Object> params, Long snapshot) {
	    String snapFname = params.get("SNAPSHOT_FILE").toString();
	    KryoSerializer kryo = new KryoSerializer();

	    try {
	        // 1. Obtener el EnginePort desde Spring
	        ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
	        cl.telemodem.jdbcservice2.application.input.EnginePort engine =
	                appCtx.getBean(cl.telemodem.jdbcservice2.application.input.EnginePort.class);

	        // 2. Obtener todos los schemas actuales
	        final var schemasNow = engine.getAllSchemas(); // Map<String, JdbcSchema>
	        for (JdbcSchema schema : schemasNow.values()) {
	            for (var table : schema.getTableMap().values()) {
	                if (table instanceof SaveableMutableTable smt
	                        && smt.getProvider() instanceof BinDataProvider binProvider) {
	                    smt.setBinSnapshotLength(binProvider.getFileLength());
	                }
	            }
	        }

	        // 3. Preparar archivo destino
	        Path zipPath = Paths.get(snapFname);
	        if (zipPath.getParent() != null) {
	            Files.createDirectories(zipPath.getParent());
	        }

	        // 4. Escribir schemas al ZIP
	        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
	             java.util.zip.ZipOutputStream zos = new java.util.zip.ZipOutputStream(baos)) {

	            for (var entry : schemasNow.entrySet()) {
	                String schemaName = entry.getKey();
	                JdbcSchema schema = entry.getValue();
	                String fileName = schemaName + ".snapshot";

	                byte[] toWrite = kryo.serialize(schema);

	                ZipEntry zipEntry = new ZipEntry(fileName);
	                zos.putNextEntry(zipEntry);
	                zos.write(toWrite);
	                zos.closeEntry();
	            }

	            zos.finish();
	            Files.write(zipPath, baos.toByteArray());
	        }

	        // 5. Devolver resultado al cliente
	        List<Map<String, Object>> rows = new ArrayList<>();
	        rows.add(Map.of("OUTPUT_CODE", "OK", "SNAPSHOT_FILE", snapFname, "TOTAL_SCHEMAS", schemasNow.size()));

	        return new QueryResultIterator(
				    List.of(Map.of("OUTPUT_CODE", "OK","SNAPSHOT_FILE", snapFname, "TOTAL_SCHEMAS", schemasNow.size())),
				    List.of(
				    		new QueryResultIterator.ColumnMeta("OUTPUT_CODE", "VARCHAR", 2, false),
				    		new QueryResultIterator.ColumnMeta("SNAPSHOT_FILE", "VARCHAR", snapFname.length(), false),
				    		new QueryResultIterator.ColumnMeta("OUTPUT_CODE", "INTEGER", 11, false)
				    		)
			);
	        
	    } catch (Exception e) {
	        throw new RuntimeException("Error creating snapshot to file " + snapFname, e);
	    }
	}



}
