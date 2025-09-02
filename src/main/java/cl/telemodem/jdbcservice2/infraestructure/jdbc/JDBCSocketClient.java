package cl.telemodem.jdbcservice2.infraestructure.jdbc;

import jakarta.websocket.*;
import lombok.extern.log4j.Log4j2;

import java.net.URI;
import java.sql.SQLException;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.json.JSONArray;
import org.json.JSONObject;

@Log4j2
@ClientEndpoint
public class JDBCSocketClient {

    private Session session;
    private final BlockingQueue<String> responses = new LinkedBlockingQueue<>();

    private final String url; // URL completa con ?token=XXX

    public JDBCSocketClient(String url) {
        this.url = url;
    }

    /** Conecta al WebSocket */
    public void connect() throws Exception {
        WebSocketContainer container = ContainerProvider.getWebSocketContainer();
        container.connectToServer(this, new URI(url));
    }

    /** Enviar consulta y esperar respuesta con timeout */
    public String sendQuery(String sql) throws SQLException {
        try {
            if (session == null || !session.isOpen()) {
                throw new IllegalStateException("WebSocket no está conectado");
            }

            // Limpiar cualquier respuesta previa
            responses.clear();

            // Enviar la consulta
            session.getAsyncRemote().sendText("{\"sql\":\"" + sql + "\"}");

            // Builder para acumular los chunks
            StringBuilder fullResponse = new StringBuilder();

            while (true) {
                // Esperar siguiente chunk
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
            JSONArray arr = new JSONArray(responseStr);

            if (arr.length() == 0) {
                throw new SQLException("No response from server");
            }

            JSONObject json = arr.getJSONObject(0);
            if (json.has("error")) {
                throw new SQLException("Error del servidor: " + json.getString("error"));
            }

            return responseStr;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SQLException("La espera de la respuesta fue interrumpida", e);
        } catch (Exception e) {
            throw new SQLException("Failed to execute query via WebSocket: " + e.getMessage(), e);
        }
    }



    /** Cierra la conexión */
    public void close() throws Exception {
        if (session != null && session.isOpen()) {
            session.close();
        }
    }

    /** Callbacks WebSocket */
    @OnOpen
    public void onOpen(Session session) {
        this.session = session;
        System.out.println("✅ WebSocket conectado: " + session.getId());
    }

    @OnMessage
    public void onMessage(String message) {
        responses.offer(message); // almacenar respuesta
    }

    @OnClose
    public void onClose(Session session, CloseReason reason) {
        System.out.println("❌ WebSocket cerrado: " + reason);
    }

    @OnError
    public void onError(Session session, Throwable throwable) {
        throwable.printStackTrace();
    }
}
