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
import cl.telemodem.jdbcservice2.domain.services.ExternalService;
import cl.telemodem.jdbcservice2.domain.types.ReadTable;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;

public class ServicesTable extends ReadTable {

	public ServicesTable() {
		this.owner = "BASE";
		this.tablename = "SERVICES";
	}
	
	@Override
	public String getComments() {
		return "tabla con coneccion externas";
	}

	@Override
	public Map<String, SqlTypeName> getTypes() {
		Map<String, SqlTypeName> map = new HashMap<>();
		map.put("NAME", SqlTypeName.VARCHAR);
		map.put("URL", SqlTypeName.VARCHAR);
		map.put("USER", SqlTypeName.VARCHAR);
		map.put("MPP_PARTITION", SqlTypeName.VARCHAR);
		return map;
	}

	@Override
	public List<Object[]> select(DataContext root, List<RexNode> filters) {
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		var service =  appCtx.getBean("externalService", ExternalService.class);
		EngineService engine =  appCtx.getBean("engineService", EngineService.class);
		var priv = service.getRegisteredDatasources();
		List<Object[]> list = new ArrayList<>();
		for (Iterator<Map<String, String>> iterator = priv.iterator(); iterator.hasNext();) {
			Map<String, String> map = iterator.next();
			list.add(new Object[]{
				map.get("USER"),
				map.get("URL"),
				map.get("NAME"),
				engine.getClusterID()
			});
		}
		return list;
	}
	@Override
	public String getTableType() {
		return "TABLE";
	}
}
