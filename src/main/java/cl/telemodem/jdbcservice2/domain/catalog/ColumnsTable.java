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

public class ColumnsTable extends ReadTable {
	
	private static final String TABLE_NAME = "TABLE_NAME";
	
	public ColumnsTable() {
		this.owner = "BASE";
		this.tablename = "COLUMNS";
	}
	
	

	@Override
	public Map<String, SqlTypeName> getTypes() {
		Map<String, SqlTypeName> map = new HashMap<>();
		map.put(TABLE_NAME, SqlTypeName.VARCHAR);
		map.put("COLUMN_TYPE", SqlTypeName.VARCHAR);
		map.put("COLUMN_NAME", SqlTypeName.VARCHAR);
		map.put("TYPE_NAME", SqlTypeName.VARCHAR);
		map.put("SIZE", SqlTypeName.INTEGER);
		map.put("IS_NULLABLE", SqlTypeName.BOOLEAN);
		map.put("COLUMN_COMMENT", SqlTypeName.VARCHAR);
		map.put("MPP_PARTITION", SqlTypeName.VARCHAR);
		return map;
	}


	@Override
	public List<Object[]> select(DataContext root,List<RexNode> filters) {
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		MetadataService metadata =  appCtx.getBean("metadataService", MetadataService.class);
		EngineService service =  appCtx.getBean("engineService", EngineService.class);
		try {
			return metadata.getAllColumns(service.getAllSchemas());	
		} catch (Exception e) {
			e.printStackTrace();
			return new ArrayList<>();
		}
	}



	@Override
	public String getComments() {
		return "tabla de columnas";
	}

	@Override
	public String getTableType() {
		return "TABLE";
	}
}
