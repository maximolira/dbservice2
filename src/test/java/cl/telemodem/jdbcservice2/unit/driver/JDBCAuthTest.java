package cl.telemodem.jdbcservice2.unit.driver;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import org.json.JSONException;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCAuth;

public class JDBCAuthTest {

    private JDBCAuth jdbcAuth;
    private HttpURLConnection connection;

    @BeforeEach
    void setUp() {
        jdbcAuth = new JDBCAuth("jdbc:service://localhost:8080", "user", "pass");
        connection = mock(HttpURLConnection.class);
    }

    @Test
    void testSecure_setsAuthorizationHeader() throws Exception {
        jdbcAuth.secure(connection);
        verify(connection).setRequestProperty(eq("Authorization"), argThat(auth -> {
            assertTrue(auth.startsWith("Bearer "));
            String base64 = auth.substring("Bearer ".length());
            String jsonStr = new String(Base64.getDecoder().decode(base64), StandardCharsets.UTF_8);
            
            try {
            	JSONObject json = new JSONObject(jsonStr);
				assertEquals("user", json.getString("username"));
				assertEquals("included", json.getString("mode"));
				assertTrue(json.has("challenge"));
	            assertTrue(json.has("private_key"));
	            assertTrue(json.has("blind_signature"));

	            return true;

            } catch (JSONException e) {
				// TODO Auto-generated catch block
				return false;
			}
            
        }));
    }

    @Test
    void testUrlConversion() {
        String expectedUrl = "http:////localhost:8080/jdbc/execute";
        assertEquals(expectedUrl, jdbcAuth.getNurl());
    }

    @Test
    void testGettersAndSetters() {
        jdbcAuth.setUsername("newUser");
        jdbcAuth.setPassword("newPass");
        jdbcAuth.setNurl("http://newurl");

        assertEquals("newUser", jdbcAuth.getUsername());
        assertEquals("newPass", jdbcAuth.getPassword());
        assertEquals("http://newurl", jdbcAuth.getNurl());
    }
}
