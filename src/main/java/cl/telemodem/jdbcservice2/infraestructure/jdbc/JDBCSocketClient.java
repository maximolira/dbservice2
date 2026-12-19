package cl.telemodem.jdbcservice2.infraestructure.jdbc;

import jakarta.websocket.*;
import lombok.extern.log4j.Log4j2;

import java.net.URI;
import java.sql.SQLException;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.json.JSONArray;
import org.json.JSONObject;

@Log4j2
@ClientEndpoint
public class JDBCSocketClient {

    private Session session;
    private final BlockingQueue<String> responses = new LinkedBlockingQueue<>();
    private final CompletableFuture<Void> connectionFuture = new CompletableFuture<>();
    private final String url; // URL completa con ?token=XXX

    public JDBCSocketClient(String url) {
        this.url = url;
    }

    /** Conecta al WebSocket */
    public void connect() throws Exception {
        WebSocketContainer container = ContainerProvider.getWebSocketContainer();
        container.connectToServer(this, new URI(url));
    }

    /** Esperar handshake (lanzará LeaderRedirectException si servidor indica otro entrypoint). */
    public void awaitConnection(long timeout, TimeUnit unit) throws Exception {
        try {
            connectionFuture.get(timeout, unit);
        } catch (java.util.concurrent.TimeoutException te) {
            // No hubo mensaje de handshake en el tiempo dado
            throw te;
        } catch (java.util.concurrent.ExecutionException ee) {
            Throwable cause = ee.getCause();
            if (cause instanceof JDBCRedirectException) {
                throw (JDBCRedirectException) cause;
            } else if (cause instanceof java.util.concurrent.TimeoutException) {
                throw (java.util.concurrent.TimeoutException) cause;
            } else if (cause instanceof Exception) {
                throw (Exception) cause;
            } else {
                throw new Exception(cause);
            }
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw ie;
        }
    }

    public String sendQuery(String sql) throws SQLException {
        try {
            if (session == null || !session.isOpen()) {
                throw new SQLException("WebSocket no está conectado", "08003");
            }

            // Limpiar respuestas anteriores
            responses.clear();

            
            session.getAsyncRemote().sendText(sql);

            // Builder para acumular los chunks
            StringBuilder fullResponse = new StringBuilder();

            while (true) {
                String chunk = responses.poll(50, TimeUnit.MILLISECONDS);
                if (chunk != null && !chunk.equals("END_OF_RESPONSE")) {
                    fullResponse.append(chunk);
                    continue;
                }
                if (chunk != null && chunk.equals("END_OF_RESPONSE")) {
                    break;
                }
            }

            String responseStr = fullResponse.toString();

            if (responseStr == null || responseStr.isEmpty()) {
                throw new SQLException("No response from server");
            }

            // Parsear respuesta
            JSONArray arr = new JSONArray(responseStr);
            if (arr.length() == 0) {
                throw new SQLException("No response from server");
            }

            JSONObject json = arr.getJSONObject(0);
            if (json.has("error")) {
                String serverErr = json.getString("error");
                throw new SQLException("Error del servidor: " + serverErr, classifySqlState(serverErr));
            }

            return responseStr;

        } catch (SQLException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SQLException("La espera de la respuesta fue interrumpida", "HY000", e);
        } catch (Exception e) {
            throw new SQLException("Failed to execute query via WebSocket: " + e.getMessage(), "08000", e);
        }
    }

    private static String classifySqlState(String msg) {
        if (msg == null) return "HY000";
        String lower = msg.toLowerCase();
        if (lower.contains("duplicate value") || lower.contains("unique primary index") || lower.contains("already exists")) {
            return "23505";
        }
        if (lower.contains("cannot be null")) {
            return "23502";
        }
        if (lower.contains("syntax") || lower.contains("parse") || lower.contains("permission")
                || lower.contains("privileg") || lower.contains("not found") || lower.contains("no existe")
                || lower.contains("does not exist")) {
            return "42000";
        }
        return "HY000";
    }


    /** Cierra la conexión */
    public void close() throws Exception {
        if (session != null && session.isOpen()) {
            session.close();
        }
    }

    public boolean isOpen() {
        return session != null && session.isOpen();
    }

    /** Callbacks WebSocket */
    @OnOpen
    public void onOpen(Session session) {
        this.session = session;
        if (url.contains("direct=true")) { // detectamos conexión directa
            connectionFuture.complete(null); // handshake exitoso
        }
    }

    @OnMessage
    public void onMessage(String message) {
        // Primer mensaje del servidor = handshake (según tu contrato siempre será una URL)
        if (!connectionFuture.isDone()) {
            if (message != null && (message.startsWith("ws://") || message.startsWith("wss://"))) {
                // si es exactamente la misma URL -> OK
                String serverurl = this.url.substring(0,this.url.indexOf("?"));
            	if (message.equals(serverurl) || this.url.isBlank()) {
                    connectionFuture.complete(null);
                } else {
                    connectionFuture.completeExceptionally(new JDBCRedirectException(message));
                }
            } else {
                // Mensaje inesperado en handshake
                connectionFuture.completeExceptionally(new Exception("Unexpected handshake payload: " + message));
            }
            return; // NO encolar el handshake en responses
        }
        if (message != null && (message.startsWith("ws://") || message.startsWith("wss://"))) {
        	 connectionFuture.completeExceptionally(new JDBCRedirectException(message));
        	 return;
        }
        responses.offer(message);
    }

    @OnClose
    public void onClose(Session session, CloseReason reason) {
        if (!connectionFuture.isDone()) {
            connectionFuture.completeExceptionally(new Exception("Connection closed before handshake: " + reason));
        }
    }

    @OnError
    public void onError(Session session, Throwable throwable) {
        log.error("WebSocket error", throwable);
        if (!connectionFuture.isDone()) {
            connectionFuture.completeExceptionally(new Exception(throwable));
        }
    }
}
