package cl.telemodem.jdbcservice2.domain.catalog;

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

public class DatatypesTable extends ReadTable {

	public DatatypesTable() {
		this.owner = "BASE";
		this.tablename = "DATATYPES";
	}
	
	@Override
	public List<Object[]> select(DataContext root, List<RexNode> filters) {
	    ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		EngineService service =  appCtx.getBean("engineService", EngineService.class);
	    var typesSupported = service.supportedDataTypes();
	    return this.formatLinkq(typesSupported);
	}

	@Override
	public Map<String, SqlTypeName> getTypes() {
		Map<String, SqlTypeName> map = new HashMap<>();
		map.put("TYPE_NAME", SqlTypeName.VARCHAR);
		map.put("DATA_TYPE", SqlTypeName.INTEGER);
		map.put("PRECISION", SqlTypeName.INTEGER);
		map.put("MPP_PARTITION", SqlTypeName.VARCHAR);
		return map;
	}

	@Override
	public String getComments() {
		return "Tabla con los tipos de dato soportados";
	}

	@Override
	public String getTableType() {
		return "TABLE";
	}
}