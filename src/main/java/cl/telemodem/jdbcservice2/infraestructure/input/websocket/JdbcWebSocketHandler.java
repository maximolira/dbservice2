package cl.telemodem.jdbcservice2.infraestructure.input.websocket;

import java.io.IOException;
import java.util.Iterator;

import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import cl.telemodem.jdbcservice2.application.input.EnginePort;
import cl.telemodem.jdbcservice2.application.input.SessionPort;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.infraestructure.confs.ResponseSerializer;
import lombok.extern.log4j.Log4j2;

@Log4j2
@Component
public class JdbcWebSocketHandler extends TextWebSocketHandler {

    private final SessionPort session;
    private final EnginePort engine;
    private final ResponseSerializer serializer;

    public JdbcWebSocketHandler(SessionPort session, EnginePort engine, ResponseSerializer serializer) {
        this.session = session;
        this.engine = engine;
        this.serializer = serializer;
    }
    @Override
    public void afterConnectionEstablished(WebSocketSession webSocketSession) {
        log.info("Nueva conexión establecida: {}", webSocketSession.getId());
        String query = webSocketSession.getUri().getQuery();
        if (query == null || !query.startsWith("token=")) {
            log.warn("Conexión sin token, cerrando...");
            closeConnectionError(webSocketSession);
        }
        String authCode = query.substring("token=".length());
        JSONObject userSession = this.session.getSession(authCode);
        if (!this.session.validate(authCode, engine.getAllSchemas())) {
        	log.warn("Token no autorizado, cerrando...");
        	closeConnectionError(webSocketSession);
        }
        webSocketSession.getAttributes().put("username",userSession.getString("username"));
    }
	private void closeConnectionError(WebSocketSession webSocketSession) {
		try {
			webSocketSession.close(CloseStatus.NOT_ACCEPTABLE.withReason("Missing token"));
			return;
		} catch (IOException e) {
			throw new RuntimeException(e);
		}
	}
    @Override
    public void afterConnectionClosed(WebSocketSession webSocketSession, CloseStatus status) {
        log.info("Conexión cerrada: {}, razón: {}", webSocketSession.getId(), status);
    }

    
    @Override
    public void handleTextMessage(WebSocketSession webSocketSession, TextMessage message) {
    	String username = (String) webSocketSession.getAttributes().get("username");
    	try {
            String payload = sanitizeBody(message.getPayload());
            JSONObject request = new JSONObject(payload);
            JSONArray result = new JSONArray();
            String queryStatement = request.getString("sql");
            log.info("WebSocket consulta recibida. sql={}", queryStatement);
            var list = this.engine.executeStatements(queryStatement, username);
            for (Iterator<QueryContextDTO> iterator = list.iterator(); iterator.hasNext();) {
                    QueryContextDTO queryContextDTO = iterator.next();
                    if(queryContextDTO.getHasError()) {
    					throw queryContextDTO.getException();
    				} else {
    					result.put(serializer.build(queryContextDTO));	
    				}
            }
            sendSafe(webSocketSession, result.toString());
        } catch (Exception | IllegalAccessError e) {
        	log.error("Error ejecutando consulta para usuario {}: {}", username, e.getMessage(), e);
        	JSONArray arr = new JSONArray();
        	JSONObject errorMsg = new JSONObject();
            errorMsg.put("error", e.getMessage());
            arr.put(errorMsg);
            sendSafe(webSocketSession, arr.toString());
        }
    }
    

    private String sanitizeBody(String bodyStr) {
        return bodyStr.replace("\n", " ").replace("\r", " ").trim();
    }

    private void sendSafe(WebSocketSession session, String msg) {
        int chunkSize = 8 * 1024; // 8 KB por chunk
        int length = msg.length();
        int start = 0;

        try {
            while (start < length) {
                int end = Math.min(start + chunkSize, length);
                String part = msg.substring(start, end);
                session.sendMessage(new TextMessage(part));
                start = end;
            }
            session.sendMessage(new TextMessage("END_OF_RESPONSE"));
        } catch (Exception e) {
            log.error("Error sending WebSocket message chunk", e);
        }
    }
    
    @Override
    public boolean supportsPartialMessages() {
        return true;
    }
}
