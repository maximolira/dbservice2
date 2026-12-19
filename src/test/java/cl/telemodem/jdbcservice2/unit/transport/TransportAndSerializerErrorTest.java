package cl.telemodem.jdbcservice2.unit.transport;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import cl.telemodem.jdbcservice2.application.input.ClusterPort;
import cl.telemodem.jdbcservice2.application.input.EnginePort;
import cl.telemodem.jdbcservice2.application.input.SessionPort;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.infraestructure.input.controllers.JdbcEndpointController;
import cl.telemodem.jdbcservice2.infraestructure.input.websocket.JdbcWebSocketHandler;
import cl.telemodem.jdbcservice2.infraestructure.serializers.KryoSerializer;
import cl.telemodem.jdbcservice2.infraestructure.serializers.ResponseSerializer;

class TransportAndSerializerErrorTest {

    @Test
    void responseSerializerHandlesNullFieldsGracefully() throws Exception {
        ResponseSerializer serializer = new ResponseSerializer();

        QueryContextDTO dto = new QueryContextDTO();
        dto.setQueryId("q1");
        dto.setQuery(null);
        dto.setOwner("ADMIN");
        dto.setHasResultSet(null);

        JSONObject json = serializer.build(dto);
        assertEquals("q1", json.getString("queryId"));
        assertEquals(0, json.getJSONArray("resultArray").length());
        assertEquals(0, json.getJSONArray("metadataArray").length());

        // INSERT without autonumbers should not throw NPE
        dto.setQuery("INSERT INTO t VALUES (1)");
        dto.setAutonumbers(null);
        JSONObject insertJson = serializer.build(dto);
        assertEquals(0, insertJson.getJSONArray("resultArray").length());

        // INSERT with autonumbers
        dto.setAutonumbers(Map.of("ID", 42));
        JSONObject autoJson = serializer.build(dto);
        assertEquals(42, autoJson.getJSONArray("resultArray").getJSONObject(0).getInt("ID"));

        assertTrue(serializer.getResultArray(null, true).isEmpty());
    }

    @Test
    void endpointControllerValidatesAuthAndReturnsJsonOnError() throws Exception {
        SessionPort session = mock(SessionPort.class);
        EnginePort engine = mock(EnginePort.class);
        JdbcEndpointController controller = new JdbcEndpointController();
        ReflectionTestUtils.setField(controller, "session", session);
        ReflectionTestUtils.setField(controller, "engine", engine);

        // Missing Authorization
        ResponseEntity<String> missingAuth = controller.execute(null, "{\"sql\":\"SELECT 1\"}");
        assertEquals(401, missingAuth.getStatusCode().value());
        assertTrue(new JSONObject(missingAuth.getBody()).has("error"));

        // Short / non-Bearer Authorization
        ResponseEntity<String> shortAuth = controller.execute("Bearer ", "{\"sql\":\"SELECT 1\"}");
        assertEquals(401, shortAuth.getStatusCode().value());

        // Malformed JSON body
        ResponseEntity<String> badJson = controller.execute("Bearer valid-key", "not-json");
        assertEquals(500, badJson.getStatusCode().value());
        assertTrue(new JSONObject(badJson.getBody()).has("error"));

        // Exception with null message still returns valid JSON with error key
        when(session.getValidatedUsername("valid-key")).thenThrow(new NullPointerException());
        ResponseEntity<String> npeResp = controller.execute("Bearer valid-key", "{\"sql\":\"SELECT 1\"}");
        assertEquals(500, npeResp.getStatusCode().value());
        assertEquals("NullPointerException", new JSONObject(npeResp.getBody()).getString("error"));
    }

    @Test
    void webSocketHandlerHandlesNullUriDuplicateParamsPartialMessagesAndNullErrors() throws Exception {
        SessionPort session = mock(SessionPort.class);
        EnginePort engine = mock(EnginePort.class);
        ClusterPort cluster = mock(ClusterPort.class);
        ResponseSerializer serializer = new ResponseSerializer();
        JdbcWebSocketHandler handler = new JdbcWebSocketHandler(session, engine, serializer, cluster);

        // Null URI closes connection
        WebSocketSession wsNullUri = mock(WebSocketSession.class);
        when(wsNullUri.getUri()).thenReturn(null);
        handler.afterConnectionEstablished(wsNullUri);
        verify(wsNullUri).close(any(CloseStatus.class));

        // Duplicate query params should not throw IllegalStateException
        WebSocketSession wsDup = mock(WebSocketSession.class);
        when(wsDup.getUri()).thenReturn(new URI("ws://localhost:8080/ws/jdbc?token=t1&token=t2"));
        when(session.validate(eq("t2"), any())).thenReturn(false);
        handler.afterConnectionEstablished(wsDup);
        verify(wsDup).close(any(CloseStatus.class));

        // Partial messages are buffered until isLast() == true
        WebSocketSession wsExec = mock(WebSocketSession.class);
        Map<String, Object> attrs = new HashMap<>();
        attrs.put("username", "ADMIN");
        attrs.put("direct", true);
        when(wsExec.getAttributes()).thenReturn(attrs);
        when(cluster.isLeader()).thenReturn(true);
        when(engine.executeStatements("SELECT 1", "ADMIN", true)).thenThrow(new NullPointerException());

        handler.handleTextMessage(wsExec, new TextMessage("SEL", false));
        verify(engine, never()).executeStatements(anyString(), anyString(), anyBoolean());

        handler.handleTextMessage(wsExec, new TextMessage("ECT 1", true));
        verify(engine, times(1)).executeStatements("SELECT 1", "ADMIN", true);
        verify(wsExec, atLeastOnce()).sendMessage(argThat(msg -> {
            String payload = ((TextMessage) msg).getPayload();
            if ("END_OF_RESPONSE".equals(payload)) return false;
            try {
                JSONArray arr = new JSONArray(payload);
                return "NullPointerException".equals(arr.getJSONObject(0).getString("error"));
            } catch (Exception e) {
                return false;
            }
        }));
    }

    @Test
    void kryoSerializerIsThreadSafeAcrossConcurrentExecutorThreads() throws Exception {
        KryoSerializer serializer = new KryoSerializer();
        int threads = 16;
        int iterationsPerThread = 50;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Callable<Void>> tasks = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                final int tid = t;
                tasks.add(() -> {
                    for (int i = 0; i < iterationsPerThread; i++) {
                        QueryContextDTO dto = new QueryContextDTO();
                        dto.setQueryId("q-" + tid + "-" + i);
                        dto.setQuery("SELECT " + i);
                        dto.setOwner("ADMIN");
                        byte[] bytes = serializer.serialize(dto);
                        QueryContextDTO restored = serializer.deserialize(bytes, QueryContextDTO.class);
                        assertEquals(dto.getQueryId(), restored.getQueryId());
                        assertEquals(dto.getQuery(), restored.getQuery());
                    }
                    return null;
                });
            }
            for (Future<Void> f : pool.invokeAll(tasks)) {
                f.get();
            }
        } finally {
            pool.shutdown();
        }
    }
}
