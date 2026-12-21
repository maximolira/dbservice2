package cl.telemodem.jdbcservice2.infraestructure.confs;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityScheme;

@Configuration
public class OpenApiConfig {

	@Bean
	public OpenAPI jdbcService2OpenAPI() {
		return new OpenAPI()
				.info(new Info()
						.title("jdbcservice2 SQL Engine API")
						.version("0.0.1")
						.description("API REST para ejecución de consultas SQL y administración del motor jdbcservice2.")
						.license(new License().name("Elastic License 2.0").url("https://www.elastic.co/licensing/elastic-license")))
				.components(new Components()
						.addSecuritySchemes("bearerAuth", new SecurityScheme()
								.type(SecurityScheme.Type.HTTP)
								.scheme("bearer")
								.bearerFormat("API Key")));
	}
}
