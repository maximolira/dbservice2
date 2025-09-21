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
import cl.telemodem.jdbcservice2.domain.services.ProfileService;
import cl.telemodem.jdbcservice2.domain.types.ReadTable;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;

public class PrivilegesTable extends ReadTable {

	public PrivilegesTable() {
		this.owner = "BASE";
		this.tablename = "PRIVILEGES";
	}

	@Override
	public Map<String, SqlTypeName> getTypes() {
		Map<String, SqlTypeName> map = new HashMap<>();
		map.put("PRIVILEGE", SqlTypeName.VARCHAR);
		map.put("ON1", SqlTypeName.VARCHAR);
		map.put("TO1", SqlTypeName.VARCHAR);
		map.put("MPP_PARTITION", SqlTypeName.VARCHAR);
		return map;
	}

	@Override
	public List<Object[]> select(DataContext root,List<RexNode> filters) {
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		var service =  appCtx.getBean("profileService", ProfileService.class);
		EngineService engine =  appCtx.getBean("engineService", EngineService.class);
		var priv = service.getPrivileges();
		List<Object[]> list = new ArrayList<>();
		for (Iterator<Map<String, String>> iterator = priv.iterator(); iterator.hasNext();) {
			Map<String, String> map = iterator.next();
			list.add(new Object[]{
				map.get("PRIVILEGE"),
				map.get("ON"),
				map.get("TO"),
				engine.getClusterID()
			});
		}
		return list;
	}

	@Override
	public String getComments() {
		return "Tabla de privilegios";
	}
	@Override
	public String getTableType() {
		return "TABLE";
	}

}
