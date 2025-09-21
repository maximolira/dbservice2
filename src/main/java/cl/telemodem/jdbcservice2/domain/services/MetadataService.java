package cl.telemodem.jdbcservice2.domain.services;

import java.lang.reflect.InvocationTargetException;
import java.sql.DatabaseMetaData;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import cl.telemodem.jdbcservice2.domain.model.IndexDTO;

import org.apache.calcite.schema.Table;
import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Service;
import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;
import cl.telemodem.jdbcservice2.domain.types.CustomTable;
import cl.telemodem.jdbcservice2.domain.types.SaveableMutableTable;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;
import cl.telemodem.jdbcservice2.infraestructure.output.providers.BinDataProvider;
import cl.telemodem.jdbcservice2.infraestructure.output.providers.HashMapDataProvider;
import lombok.extern.log4j.Log4j2;

@Log4j2
@Service
public class MetadataService {
	
	
	
	public List<Object[]> getColumns(JdbcSchema schema) throws InstantiationException, IllegalAccessException, IllegalArgumentException, InvocationTargetException, NoSuchMethodException, SecurityException {
        List<Object[]> list = new ArrayList<>();
        getTableColumnsBySchema(list, schema);
        return list;
    }
	
	public List<Object[]> getAllColumns(Map<String, JdbcSchema> schemas) throws InstantiationException, IllegalAccessException, IllegalArgumentException, InvocationTargetException, NoSuchMethodException, SecurityException {
        List<Object[]> list = new ArrayList<>();
        getAllTableColumns(schemas, list);
        return list;
    }

	public List<Object[]> getAllIndex(Map<String, JdbcSchema> schemas) throws InstantiationException, IllegalAccessException, IllegalArgumentException, InvocationTargetException, NoSuchMethodException, SecurityException {
        List<Object[]> list = new ArrayList<>();
        getAllTableIndex(schemas, list);
        return list;
    }

		

	
	public List<Object[]> getAllProcedures(Map<String, JdbcSchema> schemas) {
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		EngineService engine =  appCtx.getBean("engineService", EngineService.class);
		List<Object[]> list = new ArrayList<>();
		for (Map.Entry<String, JdbcSchema> entry : schemas.entrySet()) {
            var schema = entry.getValue();
            Set<String> fnames = schema.getFunctionMap().keySet();
            for (Iterator<String> iterator = fnames.iterator(); iterator.hasNext();) {
				String name = iterator.next();
				list.add(new Object[] {"BASE","FUNCTION",entry.getKey() ,name, engine.getClusterID()});		
			}
            var procnames = schema.getProcedures().keySet();
            for (Iterator<String> iterator = procnames.iterator(); iterator.hasNext();) {
				 String procname = iterator.next();
				 String onlyProcName = procname.contains(".") ? procname.substring(procname.lastIndexOf(".") + 1) : procname;
				 list.add(new Object[] {"BASE","SP",entry.getKey() ,onlyProcName,engine.getClusterID()});
			}
		}
		
		return list;
	}
	
	private void getAllTableColumns(Map<String, JdbcSchema> schemas, List<Object[]> list) {
		for (Map.Entry<String, JdbcSchema> entry : schemas.entrySet()) {
            var schema = entry.getValue();
            getTableColumnsBySchema(list, schema);
        }
	}

	private void getAllTableIndex(Map<String, JdbcSchema> schemas, List<Object[]> list) {
		for (Map.Entry<String, JdbcSchema> entry : schemas.entrySet()) {
            var schema = entry.getValue();
            getTableIndexBySchema(list, schema);
        }
	}
	
	
	
	private void getTableIndexBySchema(List<Object[]> list, JdbcSchema schema) {
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		EngineService engine =  appCtx.getBean("engineService", EngineService.class);
		var tables = schema.getTableMap();
		for (Map.Entry<String, Table> entry1 : tables.entrySet()) {
			if(entry1.getValue() instanceof SaveableMutableTable) {
				var table = (SaveableMutableTable) entry1.getValue();
				for (Iterator<IndexDTO> iterator = table.getIndexesList().iterator(); iterator.hasNext();) {
					Integer pos = 1;
					for (String colName : table.getColumnSchema().keySet()) {
					    if (colName.equals(entry1.getValue())) {
					        break;
					    }
					    pos++;
					}
					IndexDTO index = iterator.next();
					list.add(new Object[]{
							false,
							"BASE",
							null,
							table.getTablename().toUpperCase(),
							schema.getName().toUpperCase(),
							index.getValue().toUpperCase(),
							index.getKey().toUpperCase(),
							engine.getClusterID(),
							null,
							null,
							pos,
							0,
							null,
							(table.getProvider() instanceof BinDataProvider) || (table.getProvider() instanceof HashMapDataProvider) ? ((Short) DatabaseMetaData.tableIndexOther).intValue() : ((Short)DatabaseMetaData.tableIndexClustered).intValue(),
							
					});
				}	
			}
			
		}
	}
	
	
	
	
	private void getTableColumnsBySchema(List<Object[]> list, JdbcSchema schema) {
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		var engine =  appCtx.getBean("engineService", EngineService.class);
		var tables = schema.getTableMap();
		for (Map.Entry<String, Table> entry1 : tables.entrySet()) {
			Map<String, SqlTypeName> columns = new HashMap<>();
		    var table = (CustomTable) entry1.getValue();
		    columns = table.getTypes();
			for (Map.Entry<String, SqlTypeName> entry2 : columns.entrySet()) {
				String comments = schema.getColumnComments().get(table.getTablename()+"."+entry2.getKey());
				list.add(new Object[]{
		                false,
		                entry1.getKey(),
		                entry2.getValue(),
		                entry2.getKey(),
		                255,
		                entry2.getValue(),
		                engine.getClusterID(),
		                comments
		                
		        });
		    }
		}
	}
	
	public List<Map<String,Object>> getAllTables(Map<String, JdbcSchema> schemas, Map<String, SqlTypeName> columnTypes) {
        List<Map<String,Object>> list = new ArrayList<>();
        for (Map.Entry<String, JdbcSchema> entry : schemas.entrySet()) {
            var schema = entry.getValue();
            var tables = schema.getTableMap();
            for (Map.Entry<String, Table> entry1 : tables.entrySet()) {
            	var table = entry1.getValue();
               	var customTbl = (CustomTable) table;
               	var gmap = new HashMap<String,Object>();
        		gmap.put("TABLE_COMMENT",customTbl.getComments());
        		gmap.put("TABLE_SCHEM",entry.getKey());
        		gmap.put("TABLE_NAME",entry1.getKey());
        		gmap.put("TABLE_TYPE",customTbl.getTableType());
        		list.add(gmap);
            }
        }
        return list;
    }
}
