package cl.telemodem.jdbcservice2.infraestructure.input.controllers;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import cl.telemodem.jdbcservice2.application.input.EnginePort;
import cl.telemodem.jdbcservice2.application.input.SessionPort;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.infraestructure.output.ResponseSerializer;
import lombok.extern.log4j.Log4j2;

@Log4j2
@RestController
@RequestMapping("/jdbc")
@CrossOrigin(origins = "*")
public class JdbcEndpointController {

	@Autowired
	private SessionPort session;
	
	@Autowired
	private EnginePort engine;
	
	private ResponseSerializer serializer = new ResponseSerializer();
	
    @PostMapping("/execute")
    public ResponseEntity<String> execute(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestBody String bodyStr) throws Exception {

        var body = sanitizeBody(bodyStr);
        String queryStatement = new JSONObject(body).getString("sql");
        log.info("header: {}", authorizationHeader);
        String authCode = authorizationHeader.substring(7);
        try {
        	JSONObject session = this.session.getSession(authCode);
        	if (this.session.validate(authCode, engine.getAllSchemas())) {
        		JSONArray result = new JSONArray();
        		if(queryStatement.startsWith("CREATE PROCEDURE") || queryStatement.startsWith("REPLACE PROCEDURE")) {
        			QueryContextDTO queryDTO = engine.executeStatements(queryStatement,session.getString("username"));
                    result.put(serializer.build(queryDTO));
        		} else {
        			String[] sqlStatements = queryStatement.split(";");
                    for (String originalSql : sqlStatements) {
                        QueryContextDTO queryDTO = engine.executeStatements(originalSql,session.getString("username"));
                        result.put(serializer.build(queryDTO));
                    }	
        		}
                return ResponseEntity.ok(result.toString());            
            } else {
                throw new IllegalArgumentException("user not authorized");
            }
		} catch (JSONException e) {
			throw new IllegalArgumentException("user not authorized");
		}
        
        
    }

    private String sanitizeBody(String bodyStr) {
        return bodyStr.replace("\n", " ").replace("\r", " ").trim();
    }
}
