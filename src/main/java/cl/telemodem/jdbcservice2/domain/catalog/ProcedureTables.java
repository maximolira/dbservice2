package cl.telemodem.jdbcservice2.domain.catalog;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.calcite.DataContext;
import org.apache.calcite.rex.RexNode;
import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.context.ApplicationContext;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.services.MetadataService;
import cl.telemodem.jdbcservice2.domain.types.ReadTable;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;

public class ProcedureTables extends ReadTable {

	public ProcedureTables() {
		this.owner = "BASE";
		this.tablename = "PROCEDURES";
	}

	@Override
	public Map<String, SqlTypeName> getTypes() {
		Map<String, SqlTypeName> map = new HashMap<>();
		map.put("PROCEDURE_NAME", SqlTypeName.VARCHAR);
		map.put("PROCEDURE_TYPE", SqlTypeName.VARCHAR);
		map.put("TABLE_CAT", SqlTypeName.VARCHAR);
		map.put("TABLE_SCHEM", SqlTypeName.VARCHAR);
		map.put("MPP_PARTITION", SqlTypeName.VARCHAR);
		return map;
	}

	@Override
	public List<Object[]> select(DataContext root,List<RexNode> filters) {
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		EngineService service =  appCtx.getBean("engineService", EngineService.class);
		MetadataService metadata =  appCtx.getBean("metadataService", MetadataService.class);
		return metadata.getAllProcedures(service.getAllSchemas());
	}

	@Override
	public String getComments() {
		return "tabla de procedures";
	}
	@Override
	public String getTableType() {
		return "TABLE";
	}
}
