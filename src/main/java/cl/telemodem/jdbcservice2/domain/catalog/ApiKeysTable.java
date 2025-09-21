package cl.telemodem.jdbcservice2.domain.catalog;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.calcite.DataContext;
import org.apache.calcite.rex.RexNode;
import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.context.ApplicationContext;
import cl.telemodem.jdbcservice2.domain.services.ExternalService;
import cl.telemodem.jdbcservice2.domain.types.ReadTable;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;

public class ApiKeysTable extends ReadTable {

	public ApiKeysTable() {
		this.owner = "BASE";
		this.tablename = "API_KEYS";
	}
	
	@Override
	public List<Object[]> select(DataContext root, List<RexNode> filters) {
	    ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
	    ExternalService service =  appCtx.getBean("externalService", ExternalService.class);
	    var lisApis = service.getApikeys();
	    return this.formatLinkq(lisApis);
	}

	@Override
	public Map<String, SqlTypeName> getTypes() {
		Map<String, SqlTypeName> map = new HashMap<>();
		map.put("NAME", SqlTypeName.VARCHAR);
		map.put("API_KEY", SqlTypeName.VARCHAR);
		map.put("SCHEMA", SqlTypeName.VARCHAR);
		map.put("MPP_PARTITION", SqlTypeName.VARCHAR);
		return map;
	}

	@Override
	public String getComments() {
		return "Tabla con los api keys";
	}

	@Override
	public String getTableType() {
		return "TABLE";
	}
}