package cl.telemodem.jdbcservice2.domain.catalog;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import org.apache.calcite.DataContext;
import org.apache.calcite.rex.RexNode;
import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.context.ApplicationContext;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.types.ReadTable;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;

public class SchemasTable extends ReadTable {

	public SchemasTable() {
		this.owner = "BASE";
		this.tablename = "SCHEMAS";
	}
	
	@Override
	public Map<String, SqlTypeName> getTypes() {
		Map<String, SqlTypeName> map = new HashMap<>();
		map.put("TABLE_SCHEM", SqlTypeName.VARCHAR);
		map.put("TABLE_CAT", SqlTypeName.VARCHAR);
		map.put("SCHEM_LAST_OFFSET", SqlTypeName.VARCHAR);
		map.put("MPP_PARTITION", SqlTypeName.VARCHAR);
		return map;
	}

	@Override
	public List<Object[]> select(DataContext root,List<RexNode> filters) {
		List<Object[]> list = new ArrayList<>();
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		EngineService service =  appCtx.getBean("engineService", EngineService.class);
		var schemas = service.getAllSchemas();
		var keys = schemas.keySet();
		for (Iterator<String> iterator = keys.iterator(); iterator.hasNext();) {
			String schemaName = iterator.next();
			Object[] row = new Object[4];
			row[0] = "BASE";
			row[1] = schemaName;
			row[2] = service.getAllSchemas().get(schemaName).getLastReadOffset().toString();
			row[3] = service.getClusterID();
			list.add(row);
		}
		return list;
	}

	@Override
	public String getComments() {
		return "tabla con los SCHEMAS";
	}
	@Override
	public String getTableType() {
		return "TABLE";
	}
}