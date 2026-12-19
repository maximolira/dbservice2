package cl.telemodem.jdbcservice2.unit.transport;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.kie.api.runtime.KieContainer;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import cl.telemodem.jdbcservice2.application.input.ClusterPort;
import cl.telemodem.jdbcservice2.application.input.EnginePort;
import cl.telemodem.jdbcservice2.application.input.SessionPort;
import cl.telemodem.jdbcservice2.domain.core.WALQueryHandler;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.infraestructure.input.websocket.JdbcWebSocketHandler;
import cl.telemodem.jdbcservice2.infraestructure.serializers.ResponseSerializer;

class EngineAndWebSocketEdgeTest {

    @Test
    void webSocketHandlerHandlesHandshakeRetriesFollowerRedirectAndPartialErrors() throws Exception {
        SessionPort sessionPort = mock(SessionPort.class);
        EnginePort enginePort = mock(EnginePort.class);
        ResponseSerializer serializer = mock(ResponseSerializer.class);
        ClusterPort cluster = mock(ClusterPort.class);

        when(enginePort.getAllSchemas()).thenReturn(new ConcurrentHashMap<>());
        JdbcWebSocketHandler handler = new JdbcWebSocketHandler(sessionPort, enginePort, serializer, cluster);
        assertTrue(handler.supportsPartialMessages());

        // 1. Missing query / missing token / invalid token closes session
        WebSocketSession noQuery = mock(WebSocketSession.class);
        when(noQuery.getUri()).thenReturn(new URI("ws://localhost:8081/ws/jdbc"));
        handler.afterConnectionEstablished(noQuery);
        verify(noQuery).close(any(CloseStatus.class));

        WebSocketSession noToken = mock(WebSocketSession.class);
        when(noToken.getUri()).thenReturn(new URI("ws://localhost:8081/ws/jdbc?direct=true"));
        handler.afterConnectionEstablished(noToken);
        verify(noToken).close(any(CloseStatus.class));

        // 2. Valid session on follower with direct=false sends entry URL and redirects queries
        WebSocketSession followerSession = mock(WebSocketSession.class);
        Map<String, Object> attrs = new HashMap<>();
        when(followerSession.getAttributes()).thenReturn(attrs);
        when(followerSession.getUri()).thenReturn(new URI("ws://localhost:8082/ws/jdbc?token=tok1&direct=false"));
        when(sessionPort.getSession("tok1")).thenReturn(new JSONObject().put("username", "admin"));
        when(sessionPort.validate(eq("tok1"), any())).thenReturn(true);
        when(cluster.getEntryEndpointUrl()).thenReturn("ws://localhost:8081/ws/jdbc");
        when(cluster.isLeader()).thenReturn(false);

        handler.afterConnectionEstablished(followerSession);
        verify(followerSession).sendMessage(new TextMessage("ws://localhost:8081/ws/jdbc"));

        // Partial message buffering before follower redirect
        handler.handleTextMessage(followerSession, new TextMessage("SELECT ", false));
        handler.handleTextMessage(followerSession, new TextMessage("1", true));
        verify(followerSession, times(2)).sendMessage(new TextMessage("ws://localhost:8081/ws/jdbc"));
        verify(followerSession).sendMessage(new TextMessage("END_OF_RESPONSE"));

        // 3. Leader handles error from EnginePort and strips unquoted double quotes
        when(cluster.isLeader()).thenReturn(true);
        QueryContextDTO errDto = new QueryContextDTO();
        errDto.setHasError(true);
        errDto.setException(new RuntimeException("syntax boom"));
        when(enginePort.executeStatements(anyString(), eq("admin"), eq(false))).thenReturn(List.of(errDto));

        handler.handleTextMessage(followerSession, new TextMessage("SELECT \"ID\", 'a\"b' FROM T"));
        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(enginePort).executeStatements(sqlCaptor.capture(), eq("admin"), eq(false));
        assertEquals("SELECT ID, 'a\"b' FROM T", sqlCaptor.getValue());

        ArgumentCaptor<TextMessage> sentMsgs = ArgumentCaptor.forClass(TextMessage.class);
        verify(followerSession, atLeast(4)).sendMessage(sentMsgs.capture());
        List<String> payloads = sentMsgs.getAllValues().stream().map(TextMessage::getPayload).toList();
        assertTrue(payloads.stream().anyMatch(p -> p.contains("syntax boom")));

        // 4. Retry exhaustion when entryEndpointUrl == null closes session
        WebSocketSession failSession = mock(WebSocketSession.class);
        when(cluster.getEntryEndpointUrl()).thenReturn(null);
        ReflectionTestUtils.invokeMethod(handler, "sendInitialMessageWithRetry", failSession, "admin", 3);
        verify(failSession).close(any(CloseStatus.class));

        handler.afterConnectionClosed(followerSession, CloseStatus.NORMAL);
    }

    @Test
    void engineServiceSplitsSqlRespectingQuotesHandlesProceduresAndCleansPendingOnError() {
        EngineService engine = new EngineService();
        ReflectionTestUtils.setField(engine, "walHandler", new WALQueryHandler());
        KieContainer kieContainer = mock(KieContainer.class);
        ApplicationContext ctx = mock(ApplicationContext.class);
        when(kieContainer.newKieSession()).thenThrow(new RuntimeException("kie boom"));
        ReflectionTestUtils.setField(engine, "kieContainer", kieContainer);
        ReflectionTestUtils.setField(engine, "context", ctx);

        @SuppressWarnings("unchecked")
        List<String> parts = ReflectionTestUtils.invokeMethod(
                engine, "splitSqlRespectingQuotes", "INSERT INTO T VALUES ('a;b', 'it''s'); SELECT 1;");
        assertEquals(2, parts.size());
        assertEquals("INSERT INTO T VALUES ('a;b', 'it''s')", parts.get(0));
        assertEquals(" SELECT 1", parts.get(1));

        // CREATE PROCEDURE with semicolons is NOT split
        List<QueryContextDTO> procRes = engine.executeStatements(
                "CREATE PROCEDURE P() BEGIN SELECT 1; SELECT 2; END", "admin", false);
        assertEquals(1, procRes.size());
        assertTrue(procRes.get(0).getHasError());
        assertTrue(engine.getPending().isEmpty());

        // Blank statements are skipped
        List<QueryContextDTO> emptyRes = engine.executeStatements("  ; ; ", "admin", false);
        assertTrue(emptyRes.isEmpty());

        // connect with empty schemas succeeds cleanly
        ReflectionTestUtils.setField(engine, "modelFile", "src/main/resources/model.json");
        engine.connect(new HashMap<>());
        assertNotNull(engine.getCalciteConnection());
    }
}
