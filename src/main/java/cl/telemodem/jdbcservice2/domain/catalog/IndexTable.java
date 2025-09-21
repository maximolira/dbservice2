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
import cl.telemodem.jdbcservice2.domain.services.MetadataService;
import cl.telemodem.jdbcservice2.domain.types.ReadTable;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;

public class IndexTable extends ReadTable {

	
	public IndexTable() {
		this.owner = "BASE";
		this.tablename = "INDEXES";
	}
	
	@Override
	public String getComments() {
		return "tabla de indices";
	}

	@Override
	public Map<String, SqlTypeName> getTypes() {
		Map<String, SqlTypeName> map = new HashMap<>();
		map.put("TABLE_CAT", SqlTypeName.VARCHAR);
		map.put("TABLE_SCHEM", SqlTypeName.VARCHAR);
		map.put("TABLE_NAME", SqlTypeName.VARCHAR);
		map.put("NON_UNIQUE", SqlTypeName.VARCHAR);
		map.put("INDEX_QUALIFIER", SqlTypeName.VARCHAR);
		map.put("INDEX_NAME", SqlTypeName.VARCHAR);
		map.put("TYPE", SqlTypeName.VARCHAR);
		map.put("ORDINAL_POSITION", SqlTypeName.VARCHAR);
		map.put("COLUMN_NAME", SqlTypeName.VARCHAR);
		
		map.put("ASC_OR_DESC", SqlTypeName.VARCHAR);
		map.put("CARDINALITY", SqlTypeName.INTEGER);
		
		map.put("PAGES", SqlTypeName.INTEGER);
		map.put("FILTER_CONDITION", SqlTypeName.VARCHAR);
		map.put("MPP_PARTITION", SqlTypeName.VARCHAR);
		return map;
	}

	@Override
	public List<Object[]> select(DataContext root, List<RexNode> filters) {
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		MetadataService metadata =  appCtx.getBean("metadataService", MetadataService.class);
		EngineService service =  appCtx.getBean("engineService", EngineService.class);
		try {
			return metadata.getAllIndex(service.getAllSchemas());	
		} catch (Exception e) {
			e.printStackTrace();
			return new ArrayList<>();
		}
	}

	@Override
	public String getTableType() {
		return "TABLE";
	}
}
