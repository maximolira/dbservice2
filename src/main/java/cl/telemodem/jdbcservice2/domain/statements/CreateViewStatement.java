package cl.telemodem.jdbcservice2.domain.statements;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import org.springframework.context.ApplicationContext;

import cl.telemodem.jdbcservice2.domain.core.DroolsGlobal;
import cl.telemodem.jdbcservice2.domain.core.SqlStatementHandler;
import cl.telemodem.jdbcservice2.domain.model.ProviderStatementDTO;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.model.StatementDTO;
import cl.telemodem.jdbcservice2.domain.services.ExternalService;
import cl.telemodem.jdbcservice2.domain.types.ExternalView;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.create.view.CreateView;

@DroolsGlobal
public class CreateViewStatement extends SqlStatementHandler  {

	@Override
	protected ProviderStatementDTO parse(StatementDTO query) throws Exception {
		ProviderStatementDTO dto = new ProviderStatementDTO();
		String sqlQuery = query.getQuery().trim();
	    java.util.regex.Pattern pattern = java.util.regex.Pattern.compile("(?i)WITH\\s*\\(\\s*['\"]?(\\w+)['\"]?\\s*\\)\\s*$");
	    java.util.regex.Matcher matcher = pattern.matcher(sqlQuery);
	    if (!matcher.find()) {
	        throw new IllegalArgumentException("SQL query must contain a WITH('datasourcename') clause at the end.");
	    }
	    String datasourceName = matcher.group(1); // el nombre del datasource
	    String cleanedQuery = sqlQuery.substring(0, matcher.start()).trim();
	    net.sf.jsqlparser.statement.Statement stmt = CCJSqlParserUtil.parse(cleanedQuery);
	    CreateView cv = (CreateView) stmt;
	    if(cv.getView().getFullyQualifiedName().contains(".")) {
	    	String name = cv.getView().getFullyQualifiedName().split("\\.")[1];
	        String owner1 = cv.getView().getFullyQualifiedName().split("\\.")[0];
	        dto.setViewname(name);
		    dto.setSchema(owner1);
	    } else {
	    	dto.setViewname(cv.getView().getFullyQualifiedName());
		    dto.setSchema(engine.getOwner().get().trim().toUpperCase());
	    }
	    String sql = cv.getSelect().toString();
	    dto.setDatasourcename(datasourceName);
	    dto.setViewSQL(sql);
	    return dto;
	}

	@Override
	protected void run(StatementDTO query, ProviderStatementDTO statementDTO,QueryContextDTO context) throws Exception {
		var schema = engine.getAllSchemas().get(statementDTO.getSchema().toUpperCase());
        if(schema.getLastReadOffset()	<= query.getOffset()) {        
	        if(!schema.getTableMap().containsKey(statementDTO.getViewname().toUpperCase().trim())) {
	        	var connectionInfo = getJDBCConnectionInfo(statementDTO.getDatasourcename());
	        	var table = new ExternalView(
	        			statementDTO.getSchema().toUpperCase(), 
	        			statementDTO.getViewname().toUpperCase().trim(), 
	        			connectionInfo.get("URL"), connectionInfo.get("USER"), connectionInfo.get("PWD"), statementDTO.getViewSQL());
        		schema.getTableMap().put(statementDTO.getViewname().toUpperCase().trim(), table);
        		schema.setLastReadOffset(query.getOffset());
        		engine.getAllSchemas().put(statementDTO.getSchema().toUpperCase(), schema);
	        }
        }
	}

	
	public Map<String,String> getJDBCConnectionInfo(String datasource){
		Map<String,String> data = new HashMap<>();
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		var service =  appCtx.getBean("externalService", ExternalService.class);
		var registereds = service.getRegisteredDatasources();
		for (Iterator<Map<String, String>> iterator = registereds.iterator(); iterator.hasNext();) {
			Map<String, String> map = iterator.next();
			if(map.get("NAME").equals(datasource)) {
				data.put("URL", map.get("URL"));
				data.put("USER", map.get("USER"));
				data.put("PWD", map.get("PWD"));
				break;
			}
		}
		return data;
	}
	
	
	@Override
	public Boolean isAbleTo(QueryContextDTO query) throws Exception {
		StatementDTO dto = modelMapper.map(query, StatementDTO.class);
		var rsp = this.parse(dto);
		return (pservice.isAbleTo("CREATE", rsp.getSchema(),  query.getOwner().toUpperCase().trim()));
	}

}
