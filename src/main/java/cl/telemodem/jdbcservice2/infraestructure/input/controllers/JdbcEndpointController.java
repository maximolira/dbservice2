package cl.telemodem.jdbcservice2.infraestructure.input.controllers;

import java.util.Iterator;

import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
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
import cl.telemodem.jdbcservice2.infraestructure.serializers.ResponseSerializer;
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
        	String derivatedUsername = this.session.getValidatedUsername(authCode);
        	if(derivatedUsername != null) {
        		JSONArray result = new JSONArray();
            	var list = this.engine.executeStatements(queryStatement, derivatedUsername);
            	for (Iterator<QueryContextDTO> iterator = list.iterator(); iterator.hasNext();) {
    				QueryContextDTO queryContextDTO = iterator.next();
    				if(queryContextDTO.getHasError()) {
    					throw queryContextDTO.getException();
    				} else {
    					result.put(serializer.build(queryContextDTO));	
    				}
    				
    			}
            	return ResponseEntity.ok()
            		.contentType(MediaType.APPLICATION_JSON)
            		.body(result.toString());	
        	}
        	throw new IllegalArgumentException("user not authorized");
		} catch (Exception e) {
			return ResponseEntity.internalServerError()
					.contentType(MediaType.APPLICATION_JSON)
					.body(e.getMessage());
		}    
    }

    private String sanitizeBody(String bodyStr) {
        return bodyStr.replace("\n", " ").replace("\r", " ").trim();
    }
}
