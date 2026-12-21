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
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.log4j.Log4j2;

@Log4j2
@RestController
@RequestMapping("/jdbc")
@CrossOrigin(origins = "*")
@Tag(name = "SQL Execution", description = "Ejecución de sentencias SQL vía REST")
public class JdbcEndpointController {

	@Autowired
	private SessionPort session;
	
	@Autowired
	private EnginePort engine;
	
	private ResponseSerializer serializer = new ResponseSerializer();
	
    @PostMapping("/execute")
    @Operation(
            summary = "Ejecutar sentencia(s) SQL",
            description = "Ejecuta una o más sentencias SQL separadas por punto y coma autenticándose mediante API Key Bearer.",
            security = @SecurityRequirement(name = "bearerAuth"),
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    content = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            examples = @ExampleObject(value = "{\"sql\": \"SELECT * FROM BASE.TABLES\"}")
                    )
            ),
            responses = {
                    @ApiResponse(responseCode = "200", description = "Consulta ejecutada correctamente"),
                    @ApiResponse(responseCode = "401", description = "Header Authorization faltante o inválido"),
                    @ApiResponse(responseCode = "500", description = "Error ejecutando la sentencia SQL")
            }
    )
    public ResponseEntity<String> execute(
            @RequestHeader(value = "Authorization", required = false) String authorizationHeader,
            @RequestBody String bodyStr) {
        try {
            if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ") || authorizationHeader.length() <= 7) {
                return ResponseEntity.status(401)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(new JSONObject().put("error", "Missing or invalid Authorization header").toString());
            }
            var body = sanitizeBody(bodyStr);
            String queryStatement = new JSONObject(body).getString("sql");
            String authCode = authorizationHeader.substring(7);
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
			String msg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
			return ResponseEntity.internalServerError()
					.contentType(MediaType.APPLICATION_JSON)
					.body(new JSONObject().put("error", msg).toString());
		}    
    }

    private String sanitizeBody(String bodyStr) {
        return bodyStr.replace("\n", " ").replace("\r", " ").trim();
    }
}
