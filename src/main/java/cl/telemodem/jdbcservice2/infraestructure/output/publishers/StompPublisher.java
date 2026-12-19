package cl.telemodem.jdbcservice2.infraestructure.output.publishers;

import lombok.extern.log4j.Log4j2;
import org.springframework.messaging.simp.stomp.*;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import cl.telemodem.jdbcservice2.application.input.EnginePort;
import cl.telemodem.jdbcservice2.application.output.BackgroundOutputPort;
import cl.telemodem.jdbcservice2.application.output.PublisherOutputPort;
import java.lang.reflect.Type;
import java.util.concurrent.TimeUnit;
import org.springframework.http.HttpHeaders;
import org.springframework.web.socket.WebSocketHttpHeaders;

@Log4j2
@Service
public class StompPublisher implements BackgroundOutputPort, PublisherOutputPort {

	@Value("${cluster.stomp.endpoint}")
	private String stompEndpoint;
	
    @Autowired
    private EnginePort engine;

    private StompSession stompSession;
    private WebSocketStompClient stompClient;

    @Override
    public void start() {
        try {
        	if (stompSession != null && stompSession.isConnected()) return;
            stompClient = new WebSocketStompClient(new StandardWebSocketClient());
            stompClient.setMessageConverter(new org.springframework.messaging.converter.ByteArrayMessageConverter());

            // 🔹 Headers de handshake
            WebSocketHttpHeaders handshakeHeaders = new WebSocketHttpHeaders(new HttpHeaders());

            // 🔹 Headers de STOMP (puedes meter clusterID también acá si quieres en el CONNECT frame)
            StompHeaders connectHeaders = new StompHeaders();
            connectHeaders.add("clusterID", engine.getClusterID());

            this.stompSession = stompClient.connectAsync(
            		stompEndpoint,
                    handshakeHeaders,
                    connectHeaders,
                    new StompSessionHandlerAdapter() {
                        @Override
                        public void afterConnected(StompSession session, StompHeaders connectedHeaders) {
                            log.info("✅ Conectado al WebSocket STOMP en /ws/wal");
                        }

                        @Override
                        public void handleTransportError(StompSession session, Throwable exception) {
                            log.error("❌ Error en transporte STOMP", exception);
                        }

                        @Override
                        public Type getPayloadType(StompHeaders headers) {
                            return byte[].class;
                        }
                    }
            ).get(30, TimeUnit.SECONDS);

        } catch (Exception e) {
            log.error("❌ No se pudo conectar al WebSocket STOMP", e);
        }
    }

    @Override
    public void sendMessage(String destination, byte[] msg) {
        if (destination == null || msg == null) {
            return;
        }
        if (stompSession == null || !stompSession.isConnected()) {
            log.info("STOMP session disconnected, attempting reconnect before sending to {}", destination);
            start();
        }
        if (stompSession != null && stompSession.isConnected()) {
            StompHeaders headers = new StompHeaders();
            headers.setDestination(destination);
            headers.add("clusterID", engine.getClusterID()); // 👈 Header custom

            stompSession.send(headers, msg);
        } else {
            log.warn("⚠️ No hay sesión STOMP activa, mensaje no enviado");
        }
    }

    @Override
    public void stop() {
        try {
            if (stompSession != null && stompSession.isConnected()) {
                stompSession.disconnect();
            }
        } catch (Exception e) {
            log.debug("Error disconnecting STOMP session", e);
        }
        if (stompClient != null) {
            stompClient.stop();
        }
    }
}
