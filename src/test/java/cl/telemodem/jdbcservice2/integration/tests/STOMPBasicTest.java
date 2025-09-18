package cl.telemodem.jdbcservice2.integration.tests;

import java.lang.reflect.Type;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.messaging.converter.ByteArrayMessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.annotation.DirtiesContext.ClassMode;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;
import org.springframework.http.HttpHeaders;
import org.springframework.web.socket.WebSocketHttpHeaders;

import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.infraestructure.serializers.KryoSerializer;
import cl.telemodem.jdbcservice2.integration.BaseWALTest;
import lombok.extern.log4j.Log4j2;

@Log4j2
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT)
@DirtiesContext(classMode = ClassMode.AFTER_CLASS)
@TestPropertySource(properties = "spring.profiles.active=test")
public class STOMPBasicTest extends BaseWALTest {

    @Test
    @Tag("stomp-tests")
    @DisplayName("Validación de propagación de registros del WAL al endpoint STOMP")
    void validateSQL001() throws Exception {
        // 1️⃣ Crear tabla
        String sql1 = "CREATE TABLE ADMIN.TESTTABLE(ID INTEGER,NAME VARCHAR(255),AGE INTEGER) type='HASHMAP'";
        this.executeStatement(new String[]{sql1}, "admin", "admin");

        // 2️⃣ Preparar cola para mensajes recibidos
        BlockingQueue<byte[]> messages = new LinkedBlockingQueue<>();

        // 3️⃣ Configurar cliente STOMP con WebSocket nativo
        WebSocketStompClient stompClient = new WebSocketStompClient(new StandardWebSocketClient());
        stompClient.setMessageConverter(new ByteArrayMessageConverter());

        // 4️⃣ Conectarse al endpoint STOMP (versión sin deprecated)
        WebSocketHttpHeaders handshakeHeaders = new WebSocketHttpHeaders(new HttpHeaders());
        StompHeaders connectHeaders = new StompHeaders();
        // aquí podrías agregar headers custom si lo necesitas, ej:
        // connectHeaders.add("clusterID", "testCluster");

        StompSession session = stompClient.connectAsync(
                "ws://localhost:8080/ws/wal",
                handshakeHeaders,
                connectHeaders,
                new StompSessionHandlerAdapter() {}
        ).get(60, TimeUnit.SECONDS);

        // 5️⃣ Suscribirse al topic
        session.subscribe("/topic/wal", new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return byte[].class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                log.info(payload.toString());
            	messages.add((byte[]) payload);
            }
        });

        // 6️⃣ Insertar datos que disparen el commit del WAL
        String insert = "INSERT INTO admin.testtable(ID,NAME,AGE) VALUES (1,'names',30)";
        this.executeStatement(new String[]{insert}, "admin", "admin");

        // 7️⃣ Esperar mensaje STOMP
        byte[] walMessage = messages.poll(5, TimeUnit.SECONDS);
        Assertions.assertNotNull(walMessage, "No se recibió mensaje del WAL por STOMP");

        // 8️⃣ Deserializar y validar contenido
        QueryContextDTO dto = new KryoSerializer().deserialize(walMessage, QueryContextDTO.class);
        Assertions.assertEquals("admin", dto.getOwner().toLowerCase());
        Assertions.assertTrue(dto.getQuery().contains("INSERT"));
    }
}
