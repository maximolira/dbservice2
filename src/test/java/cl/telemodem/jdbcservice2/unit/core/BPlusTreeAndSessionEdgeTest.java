package cl.telemodem.jdbcservice2.unit.core;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.apache.calcite.jdbc.CalciteConnection;
import org.apache.calcite.schema.SchemaPlus;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;

import cl.telemodem.jdbcservice2.domain.index.bplustree.BPlusTree;
import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.services.ExternalService;
import cl.telemodem.jdbcservice2.domain.services.ProfileService;
import cl.telemodem.jdbcservice2.domain.services.SessionService;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCAuth;

class BPlusTreeAndSessionEdgeTest {

    @Test
    void bPlusTreeHandlesEmptySplitsDuplicatesAndRanges() {
        ApplicationContext ctx = mock(ApplicationContext.class);
        EngineService engine = mock(EngineService.class);
        when(ctx.getBean("engineService", EngineService.class)).thenReturn(engine);
        when(engine.getBtreeDefaultOrder()).thenReturn(4);
        new ApplicationContextUtils().setApplicationContext(ctx);

        BPlusTree<Integer, String> tree = new BPlusTree<>();
        assertNull(tree.getMinKey());
        assertNull(tree.getMaxKey());
        assertNull(tree.search(10));
        assertTrue(tree.searchRange(1, 10).isEmpty());

        // Insert enough keys to force multiple leaf & internal splits
        for (int i = 1; i <= 20; i++) {
            tree.insert(i, "v" + i);
        }
        // Update duplicate key
        tree.insert(10, "v10-updated");

        assertEquals(1, tree.getMinKey());
        assertEquals(20, tree.getMaxKey());
        assertEquals("v10-updated", tree.search(10));
        assertEquals("v1", tree.search(1));
        assertEquals("v20", tree.search(20));
        assertNull(tree.search(99));

        List<String> range = tree.searchRange(5, 8);
        assertEquals(List.of("v5", "v6", "v7", "v8"), range);
        assertNull(tree.search(null));
        tree.insert(null, "ignored");
        assertTrue(tree.searchRange(null, 5).isEmpty());
        assertTrue(tree.searchRange(10, 5).isEmpty());
        assertTrue(tree.searchRange(100, 200).isEmpty());

        // Descending & mixed insertions to exercise promoted-key equality on splits
        BPlusTree<Integer, String> mixedTree = new BPlusTree<>();
        int[] mixedKeys = {30, 10, 20, 25, 15, 5, 35, 12, 18, 22, 28, 1};
        for (int k : mixedKeys) {
            mixedTree.insert(k, "m" + k);
        }
        for (int k : mixedKeys) {
            assertEquals("m" + k, mixedTree.search(k), "Missing key after split: " + k);
        }
    }

    @Test
    void sessionServiceValidatesTokensHandlesErrorsAndManagesUsers() {
        EngineService engine = mock(EngineService.class);
        ProfileService pservice = mock(ProfileService.class);
        ExternalService external = mock(ExternalService.class);

        SessionService sessionService = new SessionService();
        ReflectionTestUtils.setField(sessionService, "engine", engine);
        ReflectionTestUtils.setField(sessionService, "pservice", pservice);
        ReflectionTestUtils.setField(sessionService, "external", external);

        Map<String, JdbcSchema> schemas = new ConcurrentHashMap<>();
        JdbcSchema adminSchema = new JdbcSchema();
        adminSchema.setName("ADMIN");
        adminSchema.setPwd("secret");
        schemas.put("ADMIN", adminSchema);

        JDBCAuth auth = new JDBCAuth("jdbc:service:localhost:8080", "admin", "secret", false);
        String validToken = auth.createToken();
        String validToken2 = auth.createToken();
        assertNotEquals(validToken, validToken2);
        String wrongPwdToken = new JDBCAuth("jdbc:service:localhost:8080", "admin", "wrong", false).createToken();
        String unknownUserToken = new JDBCAuth("jdbc:service:localhost:8080", "ghost", "secret", false).createToken();

        assertTrue(sessionService.validate(validToken, schemas));
        assertTrue(sessionService.validate(validToken2, schemas));
        assertFalse(sessionService.validate(wrongPwdToken, schemas));
        assertFalse(sessionService.validate(unknownUserToken, schemas));
        assertFalse(sessionService.validate("not-valid-base64!!!", schemas));

        // API key lookup
        when(external.getApikeys()).thenReturn(List.of(Map.of("API_KEY", "k123", "SCHEMA", "ADMIN")));
        assertEquals("ADMIN", sessionService.getValidatedUsername("k123"));
        assertThrows(IllegalArgumentException.class, () -> sessionService.getValidatedUsername("missing"));

        // createUser & dropUser
        when(engine.getAllSchemas()).thenReturn(schemas);
        CalciteConnection calciteConn = mock(CalciteConnection.class);
        SchemaPlus rootSchema = mock(SchemaPlus.class);
        when(engine.getCalciteConnection()).thenReturn(calciteConn);
        when(calciteConn.getRootSchema()).thenReturn(rootSchema);

        sessionService.createUser("newuser", "pwd1", "ADMIN", 5L);
        assertTrue(schemas.containsKey("NEWUSER"));

        sessionService.dropUser("NEWUSER", 6L);
        assertFalse(schemas.containsKey("NEWUSER"));
        assertThrows(IllegalArgumentException.class, () -> sessionService.dropUser("NEWUSER", 7L));
    }
}
