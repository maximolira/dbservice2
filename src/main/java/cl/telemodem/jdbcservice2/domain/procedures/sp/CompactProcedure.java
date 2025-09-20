package cl.telemodem.jdbcservice2.domain.procedures.sp;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import cl.telemodem.jdbcservice2.domain.procedures.VolatileProcedure;
import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.context.ApplicationContext;

import cl.telemodem.jdbcservice2.domain.core.QueryResultIterator;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.types.MutableTable;
import cl.telemodem.jdbcservice2.domain.types.ProcedureExecutor;
import cl.telemodem.jdbcservice2.domain.types.SaveableMutableTable;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;

public class CompactProcedure extends ProcedureExecutor implements VolatileProcedure {
	

	@Override
	public String getComments() {
		return "Compactar el archivos binario de una tabla";
	}

	@Override
	public LinkedHashMap<String, SqlTypeName> getTypes() {
		LinkedHashMap<String, SqlTypeName> map = new LinkedHashMap<>();
		map.put("SCHEMA", SqlTypeName.VARCHAR);
		map.put("TABLENAME", SqlTypeName.VARCHAR);
		return map;
	}

	@Override
	public QueryResultIterator run(QueryContextDTO contextq, Map<String, Object> params,Long snapshot) {
		String schema = params.get("SCHEMA").toString().toUpperCase().trim();
		String tablename = params.get("TABLENAME").toString().toUpperCase().trim();
		if(this.hasPrivileges("COMPACT", "BASE")) {
			ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
			var engine =  appCtx.getBean("engineService", EngineService.class);
			var schemaObj = engine.getAllSchemas().get(schema);
			var table = (MutableTable) schemaObj.getTable(tablename);
			table.compact();
			try {
				((SaveableMutableTable) table).reconstructIndexes();
				
				return new QueryResultIterator(
					    List.of(Map.of("OUTPUT_CODE", "OK")),
					    List.of(new QueryResultIterator.ColumnMeta("OUTPUT_CODE", "VARCHAR", 2, false))
				);
					
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		} else {
			throw new IllegalArgumentException("not authorized");
		}
		
		
	}
}