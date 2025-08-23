package cl.telemodem.jdbcservice2.domain.procedures.sp;

import java.util.HashMap;
import java.util.Map;

import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.context.ApplicationContext;

import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.types.MutableTable;
import cl.telemodem.jdbcservice2.domain.types.ProcedureExecutor;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;

public class CompactProcedure extends ProcedureExecutor {
	public Object run(String schema,String tablename) {
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		var engine =  appCtx.getBean("engineService", EngineService.class);
		var schemaObj = engine.getAllSchemas().get(schema);
		var table = (MutableTable) schemaObj.getTable(tablename);
		table.compact();
		return true;	 
    }

	@Override
	public String getComments() {
		return "Compactar el/los archivoa binario de una tabla";
	}

	@Override
	public Map<String, SqlTypeName> getTypes() {
		Map<String, SqlTypeName> map = new HashMap<>();
		map.put("SCHEMA", SqlTypeName.VARCHAR);
		map.put("TABLENAME", SqlTypeName.VARCHAR);
		return map;
	}
}