package cl.telemodem.jdbcservice2.infraestructure.input.websocket;

import java.io.IOException;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import cl.telemodem.jdbcservice2.application.input.ClusterPort;
import cl.telemodem.jdbcservice2.application.input.EnginePort;
import cl.telemodem.jdbcservice2.application.input.SessionPort;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.infraestructure.serializers.ResponseSerializer;
import lombok.extern.log4j.Log4j2;

@Log4j2
@Component
public class JdbcWebSocketHandler extends TextWebSocketHandler {

    private final SessionPort session;
    private final EnginePort engine;
    private final ResponseSerializer serializer;
    private final ClusterPort cluster;
    private final ConcurrentHashMap<String, WebSocketSession> sessions = new ConcurrentHashMap<>();

    public JdbcWebSocketHandler(SessionPort session, EnginePort engine, ResponseSerializer serializer, ClusterPort cluster) {
        this.session = session;
        this.engine = engine;
        this.serializer = serializer;
        this.cluster = cluster;
        
    }
    public void afterConnectionEstablished(WebSocketSession webSocketSession) {
        log.info("Nueva conexión establecida: {}", webSocketSession.getId());

        String query = webSocketSession.getUri().getQuery();
        if (query == null) {
            log.info("Conexión sin parámetros, cerrando...");
            closeConnectionError(webSocketSession);
            return;
        }

        // Parsear parámetros
        Map<String, String> params = Arrays.stream(query.split("&"))
            .map(s -> s.split("=", 2))
            .filter(arr -> arr.length == 2)
            .collect(Collectors.toMap(arr -> arr[0], arr -> arr[1]));

        String authCode = params.get("token");
        if (authCode == null) {
            log.info("Token no presente, cerrando...");
            closeConnectionError(webSocketSession);
            return;
        }

        Boolean direct = Boolean.parseBoolean(params.getOrDefault("direct", "false"));
        log.info("coneccion de tipo: {}",direct);
        JSONObject userSession = this.session.getSession(authCode);
        if (!this.session.validate(authCode, engine.getAllSchemas())) {
            log.info("Token no autorizado, cerrando...");
            closeConnectionError(webSocketSession);
            return;
        }

        webSocketSession.getAttributes().put("username", userSession.getString("username"));
        webSocketSession.getAttributes().put("direct", direct);
        
        
        sessions.put(userSession.getString("username"), webSocketSession);
        if (!direct) {
            sendInitialMessageWithRetry(webSocketSession, userSession.getString("username"), 0);
        }
    }
    /** Método helper para reintentar envío */
    private void sendInitialMessageWithRetry(WebSocketSession session, String username, int attempt) {
        try {
        	if(cluster.getEntryEndpointUrl()!=null) {
        		log.info("cluster initial entry::{}",cluster.getEntryEndpointUrl());
            	session.sendMessage(new TextMessage(cluster.getEntryEndpointUrl()));
                log.info("entrypoint inicial enviado a {}", username);	
        	} else {
        		log.info("cluster initial entry not found");
        		throw new SQLException("entry point not found yet");
        	}
        } catch (Exception e) {
            if (attempt < 3) { // máximo 3 intentos
                int nextAttempt = attempt + 1;
                int delaySeconds = 2; // espera 2 segundos
                log.warn("Error enviando mensaje inicial a {}, reintentando en {}s (intento {}/{})", username, delaySeconds, nextAttempt, 3);
                ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
                scheduler.schedule(() -> {
                    sendInitialMessageWithRetry(session, username, nextAttempt);
                    scheduler.shutdown();
                }, delaySeconds, TimeUnit.SECONDS);
            } else {
                log.error("Error enviando mensaje inicial a {} después de 3 intentos", username, e);
                closeConnectionError(session);
            }
        }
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
        sessions.values().remove(webSocketSession);
    }

    public void sendMessageToUser(String username, String message) {
        WebSocketSession session = sessions.get(username);
        if (session != null && session.isOpen()) {
            try {
                session.sendMessage(new TextMessage(message));
            } catch (Exception e) {
                log.error("Error sending message to {}: {}", username, e.getMessage(), e);
            }
        }
    }
    
    private String removeQuotes(String sql) {
        StringBuilder result = new StringBuilder();
        boolean inSingleQuote = false;

        for (int i = 0; i < sql.length(); i++) {
            char c = sql.charAt(i);

            if (c == '\'') {
                inSingleQuote = !inSingleQuote; // invertimos flag cuando encontramos comilla simple
                result.append(c);
            } else if (c == '"' && !inSingleQuote) {
                // ignoramos la comilla doble solo si NO estamos dentro de un literal
                continue;
            } else {
                result.append(c);
            }
        }

        return result.toString();
    }
    
    @Override
    public void handleTextMessage(WebSocketSession webSocketSession, TextMessage message) {
    	log.info("handler::"+message);
        String username = (String) webSocketSession.getAttributes().get("username");
        Boolean direct = (Boolean) webSocketSession.getAttributes().get("direct");
        try {
            // ⚡ 1. Verificar si este nodo es líder
        	if (!cluster.isLeader() && !direct) {
                String leaderUrl = cluster.getEntryEndpointUrl();
                log.warn("Nodo no es líder. Redirigiendo a {}", leaderUrl);
                
                // Enviar directamente la URL del líder como mensaje de texto plano
                webSocketSession.sendMessage(new TextMessage(leaderUrl));
                webSocketSession.sendMessage(new TextMessage("END_OF_RESPONSE"));
                return; // no seguimos con la ejecución
            }

            // ⚡ 2. Si somos líder, procesamos normalmente
            String payload = sanitizeBody(message.getPayload());
            JSONArray result = new JSONArray();
            String queryStatement = removeQuotes(payload);
            log.info("WebSocket consulta recibida. sql={}", queryStatement);

            var list = this.engine.executeStatements(queryStatement, username,direct);
            for (Iterator<QueryContextDTO> iterator = list.iterator(); iterator.hasNext();) {
                QueryContextDTO queryContextDTO = iterator.next();
                if (queryContextDTO.getHasError()) {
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
