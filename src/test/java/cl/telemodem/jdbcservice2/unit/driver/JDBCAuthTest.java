package cl.telemodem.jdbcservice2.unit.driver;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import org.json.JSONException;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCAuth;

public class JDBCAuthTest {

    private JDBCAuth jdbcAuth;

    @BeforeEach
    void setUp() {
        jdbcAuth = new JDBCAuth("jdbc:service://localhost:8080", "user", "pass",false,"qwerty");
    }

    @Test
    void testTokenGeneration_containsBlindKeys() throws JSONException {
        String token = jdbcAuth.createToken();
        assertNotNull(token);

        String jsonStr = new String(Base64.getDecoder().decode(token), StandardCharsets.UTF_8);
        JSONObject json = new JSONObject(jsonStr);

        assertTrue(json.has("private_key"));
        assertTrue(json.has("blind_signature"));
    }

    @Test
    void testUrlConversion() {
        String expectedUrl = "ws:////localhost:8080/ws/jdbc";
        assertEquals(expectedUrl, jdbcAuth.getNurl());
    }

    @Test
    void testGetUsername() {
        assertEquals("user", jdbcAuth.getUsername());
    }
}
