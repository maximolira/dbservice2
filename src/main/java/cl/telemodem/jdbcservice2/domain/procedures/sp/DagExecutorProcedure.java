package cl.telemodem.jdbcservice2.domain.procedures.sp;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.context.ApplicationContext;

import com.fasterxml.jackson.databind.ObjectMapper;

import cl.telemodem.jdbcservice2.domain.core.QueryResultIterator;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.procedures.VolatileProcedure;
import cl.telemodem.jdbcservice2.domain.services.ExternalService;
import cl.telemodem.jdbcservice2.domain.types.ProcedureExecutor;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;

public class DagExecutorProcedure extends ProcedureExecutor implements VolatileProcedure {

	private static final ObjectMapper objectMapper = new ObjectMapper();
	
	@Override
	public String getComments() {
		return "ejecuta un dag en una instancia de DAGSERVER";
	}

	@Override
	public LinkedHashMap<String, SqlTypeName> getTypes() {
		LinkedHashMap<String, SqlTypeName> map = new LinkedHashMap<>();
		map.put("DATASOURCENAME", SqlTypeName.VARCHAR);
		map.put("JARNAME", SqlTypeName.VARCHAR);
		map.put("DAGNAME", SqlTypeName.VARCHAR);
		return map;
	}

	@Override
	public QueryResultIterator run(QueryContextDTO contextq, Map<String, Object> params, Long snapshot) {
		if(this.hasPrivileges("EXECUTE", "BASE")) {	
			String datasourcename = params.get("DATASOURCENAME").toString();
			String jarname = params.get("JARNAME").toString();
			String dagname = params.get("DAGNAME").toString();
			var info = getConnectionInfo(datasourcename);
			HttpClient httpClient = HttpClient.newBuilder().build();
			Map<String, Object> requestBody = new HashMap<>();
			requestBody.put("jarname", jarname);
			requestBody.put("dagname", dagname);
			requestBody.put("args", new HashMap<>());
			
			try {
				String jsonBody = objectMapper.writeValueAsString(requestBody);
				
				HttpRequest request = HttpRequest.newBuilder()
					.uri(URI.create(info.get("URL")+"/api/execute"))
					.POST(HttpRequest.BodyPublishers.ofString(jsonBody))
					.header("Authorization", "Bearer " + info.get("PWD"))
					.header("WFR", "true")
					.header("Content-Type", "application/json")
					.build();
				
				HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
				return new QueryResultIterator(
					    List.of(Map.of("OUTPUT_BODY", response.body())),
					    List.of(new QueryResultIterator.ColumnMeta("OUTPUT_BODY", "VARCHAR", response.body().length(), false))
				);
			} catch (Exception e) {
				throw new IllegalArgumentException("not authorized");
			}
		} else {
			throw new IllegalArgumentException("not authorized");
		}
	}
	private Map<String,String> getConnectionInfo(String datasource){
		Map<String,String> data1 = new HashMap<>();
		ApplicationContext appCtx1 = ApplicationContextUtils.getApplicationContext();
		var service1 =  appCtx1.getBean("externalService", ExternalService.class);
		var registereds1 = service1.getRegisteredDatasources();
		for (Iterator<Map<String, String>> iterator = registereds1.iterator(); iterator.hasNext();) {
			Map<String, String> map = iterator.next();
			if(map.get("NAME").equals(datasource)) {
				data1.put("URL", map.get("URL"));
				data1.put("USER", map.get("USER"));
				data1.put("PWD", map.get("PWD"));
				break;
			}
		}
		return data1;
	}
}
