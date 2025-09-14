package cl.telemodem.jdbcservice2.domain.types;

import java.sql.ResultSet;
import java.util.LinkedHashMap;
import java.util.List;

import java.util.Map;

import javax.sql.rowset.CachedRowSet;
import javax.sql.rowset.RowSetMetaDataImpl;
import javax.sql.rowset.RowSetProvider;

import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.context.ApplicationContext;
import cl.telemodem.jdbcservice2.domain.core.QueryResultIterator;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.services.ProfileService;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;

public abstract class ProcedureExecutor {
	public abstract String getComments();
	public abstract LinkedHashMap<String,SqlTypeName> getTypes();

	public abstract QueryResultIterator run(QueryContextDTO contextq, Map<String,Object> params,Long snapshot);
	
	public Boolean hasPrivileges(String privilege,String schema) {
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		var cservice =  appCtx.getBean("engineService", EngineService.class);
		var service =  appCtx.getBean("profileService", ProfileService.class);
		return service.isAbleTo(privilege, schema,cservice.getOwner().get());
	}
	
	
	protected ResultSet generateResultSet(List<Map<String, Object>> data) throws Exception {
        CachedRowSet rowSet = RowSetProvider.newFactory().createCachedRowSet();
        if (data.isEmpty()) {
            return rowSet;
        }
        RowSetMetaDataImpl meta = new RowSetMetaDataImpl();
        int columnCount = data.get(0).size();
        meta.setColumnCount(columnCount);
        int i = 1;
        for (String columnName : data.get(0).keySet()) {
            meta.setColumnName(i, columnName);
            meta.setColumnLabel(i, columnName);
            meta.setColumnType(i, java.sql.Types.VARCHAR); // puedes mapear mejor según el tipo
            i++;
        }
        rowSet.setMetaData(meta);
        for (Map<String, Object> row : data) {
            rowSet.moveToInsertRow();
            i = 1;
            for (Object value : row.values()) {
                rowSet.updateObject(i++, value);
            }
            rowSet.insertRow();
            rowSet.moveToCurrentRow();
        }
        rowSet.beforeFirst();
        return rowSet;
    }
	
}
