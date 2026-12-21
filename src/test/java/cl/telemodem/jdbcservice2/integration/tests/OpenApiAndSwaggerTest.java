package cl.telemodem.jdbcservice2.integration.tests;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.annotation.DirtiesContext.ClassMode;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@DirtiesContext(classMode = ClassMode.AFTER_CLASS)
@TestPropertySource(properties = "spring.profiles.active=test")
@Tag("basic-tests")
class OpenApiAndSwaggerTest {

	@Autowired
	private TestRestTemplate restTemplate;

	@Test
	void testOpenApiDocsExposed() {
		ResponseEntity<String> response = restTemplate.getForEntity("/v3/api-docs", String.class);
		assertEquals(HttpStatus.OK, response.getStatusCode());
		String body = response.getBody();
		assertNotNull(body);
		assertTrue(body.contains("jdbcservice2 SQL Engine API"));
		assertTrue(body.contains("/jdbc/execute"));
		assertTrue(body.contains("bearerAuth"));
	}

	@Test
	void testSwaggerUiExposed() {
		ResponseEntity<String> response = restTemplate.getForEntity("/swagger-ui/index.html", String.class);
		assertEquals(HttpStatus.OK, response.getStatusCode());
		assertNotNull(response.getBody());
		assertTrue(response.getBody().contains("Swagger UI"));
	}
}
