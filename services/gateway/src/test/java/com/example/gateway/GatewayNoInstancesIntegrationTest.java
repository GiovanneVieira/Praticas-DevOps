package com.example.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;
import org.springframework.http.MediaType;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Consul sem nenhuma instancia do core (lb://gamificacao sem destinos) deve
 * resultar em 503 JSON, nao em 500 com stack trace.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayNoInstancesIntegrationTest {

	@LocalServerPort
	int gatewayPort;

	@Autowired
	ObjectMapper objectMapper;

	@DynamicPropertySource
	static void gatewayProperties(DynamicPropertyRegistry registry) {
		registry.add("spring.cloud.consul.enabled", () -> "false");
		registry.add("spring.cloud.consul.discovery.enabled", () -> "false");
		registry.add("spring.cloud.discovery.enabled", () -> "false");
		registry.add("gateway.security.jwt-secret", () -> "segredo-de-teste-do-gateway-com-mais-de-32-bytes");
		registry.add("spring.cloud.gateway.server.webmvc.routes[0].id", () -> "core");
		registry.add("spring.cloud.gateway.server.webmvc.routes[0].uri", () -> "lb://gamificacao");
		registry.add("spring.cloud.gateway.server.webmvc.routes[0].predicates[0]", () -> "Path=/api/**");
		registry.add("spring.cloud.gateway.server.webmvc.routes[0].filters[0]", () -> "StripPrefix=1");
	}

	@Test
	@DisplayName("core sem instancias no Consul -> 503 JSON")
	void noInstancesReturns503Json() {
		ResponseEntity<String> response = RestClient.create("http://localhost:" + gatewayPort).post().uri("/api/login")
			.contentType(MediaType.APPLICATION_JSON)
			.body("{}")
			.retrieve()
			.onStatus(status -> true, (req, res) -> { })
			.toEntity(String.class);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
		JsonNode json = objectMapper.readTree(response.getBody());
		assertThat(json.get("status").asInt()).isEqualTo(503);
		assertThat(response.getBody()).doesNotContain("Exception", "at org.springframework");
	}

}
