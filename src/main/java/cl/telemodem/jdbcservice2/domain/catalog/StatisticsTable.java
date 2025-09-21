package cl.telemodem.jdbcservice2.domain.catalog;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.calcite.DataContext;
import org.apache.calcite.rex.RexNode;
import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.context.ApplicationContext;

import cl.telemodem.jdbcservice2.domain.core.MetricsAspect;
import cl.telemodem.jdbcservice2.domain.types.ReadTable;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;

public class StatisticsTable extends ReadTable {

	public StatisticsTable() {
		this.owner = "BASE";
		this.tablename = "STATISTICS";
	}
	
	@Override
	public List<Object[]> select(DataContext root, List<RexNode> filters) {
	    ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
	    MetricsAspect metrics =  appCtx.getBean("metricsAspect", MetricsAspect.class);
	    var statistics = metrics.getStatistics();
	    return this.formatLinkq(statistics);
	}

	@Override
	public Map<String, SqlTypeName> getTypes() {
		Map<String, SqlTypeName> map = new HashMap<>();
		map.put("QUERY_ID", SqlTypeName.VARCHAR);
		map.put("CREATED_AT", SqlTypeName.VARCHAR);
		map.put("TYPE", SqlTypeName.VARCHAR);
		map.put("METHOD", SqlTypeName.VARCHAR);
		map.put("ELAPSED_NS", SqlTypeName.INTEGER);
		map.put("MEMORY_B", SqlTypeName.INTEGER);
		map.put("MPP_PARTITION", SqlTypeName.VARCHAR);
		return map;
	}

	@Override
	public String getComments() {
		return "Tabla con las estadisticas recolectadas de ejecucion de consultas";
	}

	@Override
	public String getTableType() {
		return "TABLE";
	}
}