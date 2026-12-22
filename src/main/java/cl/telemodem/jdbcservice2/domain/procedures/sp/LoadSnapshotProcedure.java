package cl.telemodem.jdbcservice2.domain.procedures.sp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.context.ApplicationContext;
import cl.telemodem.jdbcservice2.domain.core.QueryResultIterator;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.procedures.VolatileProcedure;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.types.ProcedureExecutor;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;
import cl.telemodem.jdbcservice2.infraestructure.output.wal.WALBinOutputAdapter;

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
	    Path zipPath = Paths.get(snapFname);
	    if (!Files.exists(zipPath)) {
	        throw new RuntimeException("Snapshot file not found: " + snapFname);
	    }
	    try {
	        EngineService.SnapshotData data = EngineService.deserializeAndPrepareSnapshot(zipPath);
	        ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
			var engine = appCtx.getBean("engineService", EngineService.class);
			engine.connect(data.schemas());
			var walAdapter = appCtx.getBean("wALBinOutputAdapter", WALBinOutputAdapter.class);
			walAdapter.setLastReadOffset(data.lastOffset());
			return new QueryResultIterator(
				    List.of(Map.of("OUTPUT_CODE", "OK")),
				    List.of(new QueryResultIterator.ColumnMeta("OUTPUT_CODE", "VARCHAR", 2, false))
			);
	    } catch (Exception e) {
	        throw new RuntimeException("Error loading snapshot from file " + snapFname, e);
	    }
	}


}
