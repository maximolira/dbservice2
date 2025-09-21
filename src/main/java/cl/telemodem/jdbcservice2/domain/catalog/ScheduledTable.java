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
import cl.telemodem.jdbcservice2.domain.services.SchedulerService;
import cl.telemodem.jdbcservice2.domain.types.ReadTable;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;

public class ScheduledTable extends ReadTable {

	public ScheduledTable() {
		this.owner = "BASE";
		this.tablename = "SCHEDULED";
	}

	@Override
	public Map<String, SqlTypeName> getTypes() {
		Map<String, SqlTypeName> map = new HashMap<>();
		map.put("NAME", SqlTypeName.VARCHAR);
		map.put("SQL", SqlTypeName.VARCHAR);
		map.put("CRON", SqlTypeName.VARCHAR);
		map.put("MPP_PARTITION", SqlTypeName.VARCHAR);
		return map;
	}

	@Override
	public List<Object[]> select(DataContext root, List<RexNode> filters) {
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		var service =  appCtx.getBean("schedulerService", SchedulerService.class);
		EngineService engine =  appCtx.getBean("engineService", EngineService.class);
		var priv = service.getScheduled();
		List<Object[]> list = new ArrayList<>();
		for (Iterator<Map<String, String>> iterator = priv.iterator(); iterator.hasNext();) {
			Map<String, String> map = iterator.next();
			list.add(new Object[]{
				map.get("CRON"),
				engine.getClusterID(),
				map.get("NAME"),
				map.get("SQL")
			});
		}
		return list;
	}

	@Override
	public String getComments() {
		return "Script calendarizados";
	}
	@Override
	public String getTableType() {
		return "TABLE";
	}
}