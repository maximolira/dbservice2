package cl.telemodem.jdbcservice2.domain.catalog;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.apache.calcite.DataContext;
import org.apache.calcite.rex.RexNode;
import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.context.ApplicationContext;

import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.types.ReadTable;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;

public class CatalogTable extends ReadTable {

	public CatalogTable() {
		this.owner = "BASE";
		this.tablename = "CATALOG";
	}
	
	@Override
	public List<Object[]> select(DataContext root,List<RexNode> filters) {
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		var engine =  appCtx.getBean("engineService", EngineService.class);
		List<Object[]> list = new ArrayList<>();
		Object[] row = new Object[2];
		row[0] = "BASE";
		row[1] = engine.getClusterID();
		list.add(row);
		return list;
	}
	

	@Override
	public Map<String, SqlTypeName> getTypes() {
		Map<String, SqlTypeName> map = new HashMap<>();
		map.put("MPP_PARTITION", SqlTypeName.VARCHAR);
		map.put("TABLE_CAT", SqlTypeName.VARCHAR);
		return map;
	}

	@Override
	public String getComments() {
		return "Tabla con el CATALOGO";
	}

	@Override
	public String getTableType() {
		return "TABLE";
	}

	
}