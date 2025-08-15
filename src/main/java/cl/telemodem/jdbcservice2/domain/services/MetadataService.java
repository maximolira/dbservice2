package cl.telemodem.jdbcservice2.domain.services;

import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import cl.telemodem.jdbcservice2.domain.core.CustomTable;
import org.apache.calcite.schema.Table;
import org.apache.calcite.schema.impl.ScalarFunctionImpl;
import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.stereotype.Service;
import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;
import cl.telemodem.jdbcservice2.domain.types.ProcedureExecutor;
import lombok.extern.log4j.Log4j2;

@Log4j2
@Service
public class MetadataService {
	
	
	
	public List<Object[]> getColumns(JdbcSchema schema) throws InstantiationException, IllegalAccessException, IllegalArgumentException, InvocationTargetException, NoSuchMethodException, SecurityException {
        List<Object[]> list = new ArrayList<>();
        getProceduresColumnsBySchema(list, schema);
        getTableColumnsBySchema(list, schema);
        return list;
    }
	
	public List<Object[]> getAllColumns(Map<String, JdbcSchema> schemas) throws InstantiationException, IllegalAccessException, IllegalArgumentException, InvocationTargetException, NoSuchMethodException, SecurityException {
        List<Object[]> list = new ArrayList<>();
        getAllProceduresColumns(schemas,list);
        getAllTableColumns(schemas, list);
        return list;
    }

	private void getAllProceduresColumns(Map<String, JdbcSchema> schemas, List<Object[]> list) throws InstantiationException, IllegalAccessException, IllegalArgumentException, InvocationTargetException, NoSuchMethodException, SecurityException {
		for (Map.Entry<String, JdbcSchema> entry : schemas.entrySet()) {
            var schema = entry.getValue();
            getProceduresColumnsBySchema(list, schema);
		}
	}

	private void getProceduresColumnsBySchema(List<Object[]> list, JdbcSchema schema)
			throws InstantiationException, IllegalAccessException, InvocationTargetException, NoSuchMethodException {
		var fnames = schema.getFunctionNames();
		for (Iterator<String> iterator = fnames.iterator(); iterator.hasNext();) {
			String fname = iterator.next();
			var fnt = (ScalarFunctionImpl) new ArrayList<>(schema.getFunctions(fname)).get(0);
			for (int i = 0; i < fnt.getParameters().size(); i++) {
				var parm = fnt.getParameters().get(i);				
				Class<?> declaringClass = fnt.method.getDeclaringClass();
				ProcedureExecutor proc = (ProcedureExecutor) declaringClass.getDeclaredConstructor().newInstance();
				Map<String, SqlTypeName> typesMap = proc.getTypes();
				String sqlType = typesMap.get(parm.getName().toUpperCase()).getName();
				String comment1 = schema.getColumnComments().get(fname+"."+parm.getName().toUpperCase().trim());
				list.add(new Object[]{
		                false,
		                fname,
		                sqlType,
		                parm.getName().toUpperCase().trim(),
		                255,
		                "PROCEDURE",
		                comment1
		        });
			}
		}
	}

	public List<Object[]> getAllProcedures(Map<String, JdbcSchema> schemas) {
		List<Object[]> list = new ArrayList<>();
		for (Map.Entry<String, JdbcSchema> entry : schemas.entrySet()) {
            var schema = entry.getValue();
            Set<String> fnames = schema.getFunctionMap().keySet();
            
            for (Iterator<String> iterator = fnames.iterator(); iterator.hasNext();) {
				String name = iterator.next();
				list.add(new Object[] {"BASE","SP",entry.getKey() ,name});		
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

	private void getTableColumnsBySchema(List<Object[]> list, JdbcSchema schema) {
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
        		gmap.put("TABLE_TYPE","INMUTABLE TABLE");
        		gmap.put("TABLE_LINK","");
        		list.add(gmap);
            }
        }
        return list;
    }
}
