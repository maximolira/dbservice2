package cl.telemodem.jdbcservice2.integration.tests;

import java.sql.ResultSet;

import org.json.JSONObject;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.annotation.DirtiesContext.ClassMode;
import org.springframework.test.context.TestPropertySource;

import cl.telemodem.jdbcservice2.integration.BaseSQLTest;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT)
@DirtiesContext(classMode = ClassMode.AFTER_CLASS)
@TestPropertySource(properties = "spring.profiles.active=test")
public class SQLApiKeysTest extends BaseSQLTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Test
    @Tag("api-key-tests")
    @DisplayName("creacion de usuario, creacion de APIKEY, se comprueba acceso a endpoint ")
    void validateSQL001() throws Exception {
        // Crear usuario
        String sql0 = "CREATE USER testuser IDENTIFIED BY 'testing'";
        this.executeStatement(new String[] { sql0 }, "admin", "admin");

        // Crear API key
        String sql1 = "CALL BASE.CREATE_API_KEY('test','testuser')";
        this.executeStatement(new String[] { sql1 }, "admin", "admin");

        // Obtener API key desde la tabla
        String sql = "SELECT * FROM BASE.API_KEYS WHERE NAME = 'test'";
        ResultSet result = this.executeStatement(new String[] { sql }, "admin", "admin");
        Assertions.assertTrue(result.next(), "El ResultSet está vacío.");
        String apikeyreal = result.getString("API_KEY");

        // Construir request al endpoint
        JSONObject body = new JSONObject();
        body.put("sql", "SELECT 1"); // query de prueba

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("Authorization", "Bearer " + apikeyreal);

        HttpEntity<String> request = new HttpEntity<>(body.toString(), headers);

        // Llamada REAL al endpoint
        ResponseEntity<String> response = restTemplate.postForEntity(
            "http://localhost:8080/jdbc/execute", // ojo: usar el puerto real de tu app
            request,
            String.class
        );

        // Validaciones
        Assertions.assertEquals(HttpStatus.OK, response.getStatusCode());
        Assertions.assertNotNull(response.getBody());
        Assertions.assertTrue(response.getBody().contains("1"), "El body no contiene el resultado esperado: " + response.getBody());
        
        
        String sqlf = "DROP USER testuser";
    	this.executeStatement(new String[] {sqlf},"admin","admin");
    }
    
    @Test
    @Tag("api-key-tests")
    @DisplayName("creacion de usuario, creacion de APIKEY, se comprueba acceso a endpoint, Luego se elimina la api key y se comprueba que no se pueda acceder ")
    void validateSQL002() throws Exception {
        // Crear usuario
        String sql0 = "CREATE USER testuser IDENTIFIED BY 'testing'";
        this.executeStatement(new String[] { sql0 }, "admin", "admin");

        // Crear API key
        String sql1 = "CALL BASE.CREATE_API_KEY('test','testuser')";
        this.executeStatement(new String[] { sql1 }, "admin", "admin");

        // Obtener API key desde la tabla
        String sql = "SELECT * FROM BASE.API_KEYS WHERE NAME = 'test'";
        ResultSet result = this.executeStatement(new String[] { sql }, "admin", "admin");
        Assertions.assertTrue(result.next(), "El ResultSet está vacío.");
        String apikeyreal = result.getString("API_KEY");

        // Construir request al endpoint
        JSONObject body = new JSONObject();
        body.put("sql", "SELECT 1"); // query de prueba

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("Authorization", "Bearer " + apikeyreal);

        HttpEntity<String> request = new HttpEntity<>(body.toString(), headers);

        // Llamada REAL al endpoint
        ResponseEntity<String> response = restTemplate.postForEntity(
            "http://localhost:8080/jdbc/execute", // ojo: usar el puerto real de tu app
            request,
            String.class
        );

        // Validaciones
        Assertions.assertEquals(HttpStatus.OK, response.getStatusCode());
        Assertions.assertNotNull(response.getBody());
        Assertions.assertTrue(response.getBody().contains("1"), "El body no contiene el resultado esperado: " + response.getBody());
        
        String sqlr = "CALL BASE.DELETE_API_KEY('test')";
        this.executeStatement(new String[] { sqlr }, "admin", "admin");
        
        
        // Segunda llamada con misma API key: debe fallar
        ResponseEntity<String> responseFail = restTemplate.postForEntity(
            "http://localhost:8080/jdbc/execute",
            request,
            String.class
        );

        Assertions.assertTrue(
            responseFail.getStatusCode() == HttpStatus.UNAUTHORIZED 
            || responseFail.getStatusCode() == HttpStatus.INTERNAL_SERVER_ERROR,
            "La respuesta debería ser 500, pero fue: " + responseFail.getStatusCode()
        );
        
        
        String sqlf = "DROP USER testuser";
    	this.executeStatement(new String[] {sqlf},"admin","admin");
    }

}
