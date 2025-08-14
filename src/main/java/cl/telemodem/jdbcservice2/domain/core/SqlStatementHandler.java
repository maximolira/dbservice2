package cl.telemodem.jdbcservice2.domain.core;

import java.sql.SQLException;

import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.context.ApplicationContext;

import cl.telemodem.jdbcservice2.domain.model.ProviderStatementDTO;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;
import net.sf.jsqlparser.JSQLParserException;


public abstract class SqlStatementHandler {
    protected abstract ProviderStatementDTO parse(QueryContextDTO query) throws Exception;
    protected abstract void run(QueryContextDTO query, ProviderStatementDTO statementDTO) throws SQLException;
    protected abstract Boolean isAbleTo(QueryContextDTO query) throws JSQLParserException;
    
    public void execute(QueryContextDTO query) {
        try {
        	var statementDTO = this.parse(query);
            if(isAbleTo(query)) {
            	this.run(query,statementDTO);	
            } else {
            	throw new IllegalAccessError("Unauthorized");
            }	
		} catch (Exception e) {
			e.printStackTrace();
			throw new IllegalAccessError("not authorized");
		}
    	
    }
    protected SqlTypeName mapSqlTypeToCalciteType(String sqlType) {
        ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
        EngineService engine = appCtx.getBean("engineService", EngineService.class);
        return engine.supportedDataTypes().stream()
            .filter(i -> sqlType.trim().equalsIgnoreCase((String) i.get("name")))
            .findFirst()
            .map(i -> {
                String typeName = (String) i.get("name");
                return SqlTypeName.valueOf(typeName);
            })
            .orElseThrow(() -> new IllegalArgumentException("Unsupported SQL type: " + sqlType));
    }
}
