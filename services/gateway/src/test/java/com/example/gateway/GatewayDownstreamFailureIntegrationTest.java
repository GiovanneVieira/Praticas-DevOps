package com.example.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.time.Instant;
import java.util.Date;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Cenarios de indisponibilidade do core (requisito e): conexao recusada e
 * timeout devem virar 503 JSON em vez de stack trace.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayDownstreamFailureIntegrationTest {

	static final String TEST_SECRET = "segredo-de-teste-do-gateway-com-mais-de-32-bytes";

	/** Porta reservada e liberada em seguida: nada escuta nela (conexao recusada). */
	static final int CLOSED_PORT = reserveClosedPort();

	/** Core "lento": recebe a requisicao e demora mais do que o timeout do gateway. */
	static final HttpServer SLOW_CORE = startSlowCore();

	@LocalServerPort
	int gatewayPort;

	@Autowired
	ObjectMapper objectMapper;

	@DynamicPropertySource
	static void gatewayProperties(DynamicPropertyRegistry registry) {
		registry.add("spring.cloud.consul.enabled", () -> "false");
		registry.add("spring.cloud.consul.discovery.enabled", () -> "false");
		registry.add("spring.cloud.discovery.enabled", () -> "false");
		registry.add("gateway.security.jwt-secret", () -> TEST_SECRET);
		registry.add("spring.cloud.gateway.server.webmvc.httpclient.response-timeout", () -> "500ms");
		registry.add("spring.cloud.gateway.server.webmvc.httpclient.connect-timeout", () -> "500ms");
		// rota principal: ninguem escutando
		registry.add("spring.cloud.gateway.server.webmvc.routes[0].id", () -> "core");
		registry.add("spring.cloud.gateway.server.webmvc.routes[0].uri", () -> "http://localhost:" + CLOSED_PORT);
		registry.add("spring.cloud.gateway.server.webmvc.routes[0].predicates[0]", () -> "Path=/api/**");
		registry.add("spring.cloud.gateway.server.webmvc.routes[0].filters[0]", () -> "StripPrefix=1");
		// rota auxiliar apenas para o cenario de timeout
		registry.add("spring.cloud.gateway.server.webmvc.routes[1].id", () -> "core-lento");
		registry.add("spring.cloud.gateway.server.webmvc.routes[1].uri",
				() -> "http://localhost:" + SLOW_CORE.getAddress().getPort());
		registry.add("spring.cloud.gateway.server.webmvc.routes[1].predicates[0]", () -> "Path=/api/lento/**");
		registry.add("spring.cloud.gateway.server.webmvc.routes[1].filters[0]", () -> "StripPrefix=1");
	}

	@Test
	@DisplayName("(e) core fora do ar (conexao recusada) -> 503 JSON")
	void connectionRefusedReturns503Json() throws Exception {
		ResponseEntity<String> response = send(HttpMethod.GET, "/api/alunos", validToken());

		assertServiceUnavailable(response);
	}

	@Test
	@DisplayName("(e) core lento (timeout) -> 503 JSON")
	void timeoutReturns503Json() throws Exception {
		ResponseEntity<String> response = send(HttpMethod.GET, "/api/lento/alunos", validToken());

		assertServiceUnavailable(response);
	}

	@Test
	@DisplayName("(e) core fora do ar em endpoint publico (login) -> 503 JSON, nao 401")
	void connectionRefusedOnPublicEndpointReturns503Json() {
		ResponseEntity<String> response = send(HttpMethod.POST, "/api/login", null);

		assertServiceUnavailable(response);
	}

	// ---------------------------------------------------------------- helpers

	ResponseEntity<String> send(HttpMethod method, String path, String authorization) {
		HttpHeaders headers = new HttpHeaders();
		if (authorization != null) {
			headers.set(HttpHeaders.AUTHORIZATION, authorization);
		}
		return RestClient.create("http://localhost:" + gatewayPort).method(method).uri(path)
			.headers(h -> h.addAll(headers))
			.retrieve()
			.onStatus(status -> true, (req, res) -> { })
			.toEntity(String.class);
	}

	void assertServiceUnavailable(ResponseEntity<String> response) {
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
		JsonNode json = objectMapper.readTree(response.getBody());
		assertThat(json.get("status").asInt()).isEqualTo(503);
		assertThat(json.get("erro").asText()).isEqualTo("Servico indisponivel");
		assertThat(json.get("mensagem").asText()).isNotBlank();
		assertThat(response.getBody()).doesNotContain("Exception", "at org.springframework", "trace");
	}

	String validToken() throws Exception {
		Instant now = Instant.now();
		SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.HS256).type(JOSEObjectType.JWT).build(),
				new com.nimbusds.jwt.JWTClaimsSet.Builder().subject("aluno-1").issuer("gamificacao")
					.issueTime(Date.from(now)).expirationTime(Date.from(now.plusSeconds(300)))
					.claim("scope", "aluno").build());
		jwt.sign(new MACSigner(TEST_SECRET.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
		return "Bearer " + jwt.serialize();
	}

	static int reserveClosedPort() {
		try (ServerSocket socket = new ServerSocket(0)) {
			return socket.getLocalPort();
		}
		catch (IOException ex) {
			throw new IllegalStateException("Nao foi possivel reservar porta para o teste", ex);
		}
	}

	static HttpServer startSlowCore() {
		try {
			HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
			server.createContext("/", exchange -> {
				try {
					Thread.sleep(3000);
				}
				catch (InterruptedException interrupted) {
					Thread.currentThread().interrupt();
				}
				exchange.sendResponseHeaders(200, 2);
				exchange.getResponseBody().write("{}".getBytes());
				exchange.close();
			});
			server.start();
			return server;
		}
		catch (IOException ex) {
			throw new IllegalStateException("Nao foi possivel iniciar o core lento", ex);
		}
	}

}
