package com.example.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Testa o gateway de ponta a ponta com um stub do core (HttpServer) no lugar do
 * Consul + "gamificacao". Consul fica desabilitado e a rota "core" aponta para o
 * stub via @DynamicPropertySource.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayRoutingIntegrationTest {

	/** Mesma regra de producao: segredo HS256 com pelo menos 32 bytes. */
	static final String TEST_SECRET = "segredo-de-teste-do-gateway-com-mais-de-32-bytes";

	static final HttpServer CORE_STUB = startStub();

	/** Requisicoes recebidas pelo core simulado. */
	static final List<RecordedRequest> RECORDED = new CopyOnWriteArrayList<>();

	@LocalServerPort
	int gatewayPort;

	@Autowired
	ObjectMapper objectMapper;

	RestClient client;

	@BeforeAll
	static void stubBehavesLikeCore() {
		CORE_STUB.createContext("/", exchange -> {
			RECORDED.add(new RecordedRequest(exchange.getRequestMethod(), exchange.getRequestURI().getPath(),
					exchange.getRequestURI().getQuery(), exchange.getRequestHeaders().getFirst("Authorization"),
					exchange.getRequestHeaders().getFirst("X-Request-Id")));
			// o core devolve o mesmo X-Request-Id que recebeu
			exchange.getResponseHeaders().set("X-Request-Id", exchange.getRequestHeaders().getFirst("X-Request-Id"));
			respond(exchange, 200, "{\"origem\":\"core\"}");
		});
	}

	@DynamicPropertySource
	static void gatewayProperties(DynamicPropertyRegistry registry) {
		// Consul fora dos testes: as rotas apontam direto para o stub (mesmas rotas
		// e ordem de producao: ml, ai, core, docs)
		registry.add("spring.cloud.consul.enabled", () -> "false");
		registry.add("spring.cloud.consul.discovery.enabled", () -> "false");
		registry.add("spring.cloud.discovery.enabled", () -> "false");
		registry.add("gateway.security.jwt-secret", () -> TEST_SECRET);
		String stub = "http://localhost:" + CORE_STUB.getAddress().getPort();
		registry.add("spring.cloud.gateway.server.webmvc.routes[0].id", () -> "ml");
		registry.add("spring.cloud.gateway.server.webmvc.routes[0].uri", () -> stub);
		registry.add("spring.cloud.gateway.server.webmvc.routes[0].predicates[0]", () -> "Path=/api/ml/**");
		registry.add("spring.cloud.gateway.server.webmvc.routes[0].filters[0]", () -> "StripPrefix=2");
		registry.add("spring.cloud.gateway.server.webmvc.routes[1].id", () -> "ai");
		registry.add("spring.cloud.gateway.server.webmvc.routes[1].uri", () -> stub);
		registry.add("spring.cloud.gateway.server.webmvc.routes[1].predicates[0]", () -> "Path=/api/ai/**");
		registry.add("spring.cloud.gateway.server.webmvc.routes[1].filters[0]", () -> "StripPrefix=2");
		registry.add("spring.cloud.gateway.server.webmvc.routes[2].id", () -> "core");
		registry.add("spring.cloud.gateway.server.webmvc.routes[2].uri", () -> stub);
		registry.add("spring.cloud.gateway.server.webmvc.routes[2].predicates[0]", () -> "Path=/api/**");
		registry.add("spring.cloud.gateway.server.webmvc.routes[2].filters[0]", () -> "StripPrefix=1");
		registry.add("spring.cloud.gateway.server.webmvc.routes[3].id", () -> "docs");
		registry.add("spring.cloud.gateway.server.webmvc.routes[3].uri", () -> stub);
		registry.add("spring.cloud.gateway.server.webmvc.routes[3].predicates[0]", () -> "Path=/docs/**");
	}

	@BeforeEach
	void setUp() {
		RECORDED.clear();
		client = RestClient.create("http://localhost:" + gatewayPort);
	}

	// ---------------------------------------------------------------- (a) (b)

	@Test
	@DisplayName("(a) requisicao sem token -> 401 JSON e nada chega ao core")
	void withoutTokenReturns401() {
		ResponseEntity<String> response = get("/api/alunos", null);

		assertJsonError(response, HttpStatus.UNAUTHORIZED, "Nao autenticado");
		assertThat(RECORDED).isEmpty();
	}

	@Test
	@DisplayName("(b) token com assinatura invalida -> 401 JSON")
	void invalidSignatureReturns401() throws Exception {
		String forged = signJwt("outro-segredo-com-mais-de-32-bytes-qualquer!!");

		assertJsonError(get("/api/alunos", "Bearer " + forged), HttpStatus.UNAUTHORIZED, "Nao autenticado");
		assertThat(RECORDED).isEmpty();
	}

	@Test
	@DisplayName("(b) token malformado -> 401 JSON")
	void malformedTokenReturns401() {
		assertJsonError(get("/api/alunos", "Bearer nao-e-um-jwt"), HttpStatus.UNAUTHORIZED, "Nao autenticado");
		assertThat(RECORDED).isEmpty();
	}

	@Test
	@DisplayName("(b) token expirado -> 401 JSON")
	void expiredTokenReturns401() throws Exception {
		String expired = signJwt(TEST_SECRET, Instant.now().minus(7200, java.time.temporal.ChronoUnit.SECONDS),
				Instant.now().minus(3600, java.time.temporal.ChronoUnit.SECONDS));

		assertJsonError(get("/api/alunos", "Bearer " + expired), HttpStatus.UNAUTHORIZED, "Nao autenticado");
		assertThat(RECORDED).isEmpty();
	}

	// ---------------------------------------------------------------- (c)

	@Test
	@DisplayName("(c) POST /api/login sem token -> chega ao core como /login")
	void loginIsPublic() {
		ResponseEntity<String> response = post("/api/login", null, "{\"email\":\"a\",\"senha\":\"b\"}");

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody()).contains("\"origem\":\"core\"");
		assertThat(RECORDED).hasSize(1);
		assertThat(RECORDED.get(0).method()).isEqualTo("POST");
		assertThat(RECORDED.get(0).path()).isEqualTo("/login");
	}

	@Test
	@DisplayName("(c) POST /api/alunos (cadastro) sem token -> chega ao core como /alunos")
	void studentRegistrationIsPublic() {
		ResponseEntity<String> response = post("/api/alunos", null, "{\"nome\":\"Aluno\"}");

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(RECORDED).hasSize(1);
		assertThat(RECORDED.get(0).method()).isEqualTo("POST");
		assertThat(RECORDED.get(0).path()).isEqualTo("/alunos");
	}

	@Test
	@DisplayName("(c) GET /api/alunos segue protegido (apenas o POST e publico)")
	void getStudentsStillRequiresToken() {
		assertThat(get("/api/alunos", null).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
	}

	@Test
	@DisplayName("(c) GET /actuator/health e variantes sem token")
	void healthIsPublic() {
		assertThat(get("/actuator/health", null).getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(get("/actuator/health/liveness", null).getStatusCode()).isEqualTo(HttpStatus.OK);
	}

	@Test
	@DisplayName("(c) demais endpoints do actuator nao sao expostos")
	void otherActuatorEndpointsAreNotExposed() throws Exception {
		ResponseEntity<String> response = get("/actuator/env", "Bearer " + signJwt(TEST_SECRET));

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
	}

	// ---------------------------------------------------------------- (d)

	@Test
	@DisplayName("(d) token valido -> roteado ao core com /api removido e Authorization intacto")
	void validTokenIsRoutedWithStrippedPrefixAndSameAuthorizationHeader() throws Exception {
		String token = signJwt(TEST_SECRET);

		ResponseEntity<String> response = get("/api/alunos/42?pagina=1", "Bearer " + token);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody()).contains("\"origem\":\"core\"");
		assertThat(RECORDED).hasSize(1);
		RecordedRequest downstream = RECORDED.get(0);
		assertThat(downstream.method()).isEqualTo("GET");
		assertThat(downstream.path()).isEqualTo("/alunos/42");
		assertThat(downstream.query()).isEqualTo("pagina=1");
		assertThat(downstream.authorization()).isEqualTo("Bearer " + token);
	}

	@Test
	@DisplayName("(d) X-Request-Id: gerado quando ausente, preservado quando presente")
	void requestIdIsGeneratedOrPreserved() throws Exception {
		get("/api/alunos", "Bearer " + signJwt(TEST_SECRET));
		String provided = UUID.randomUUID().toString();
		ResponseEntity<String> second = getWithRequestId("/api/alunos", "Bearer " + signJwt(TEST_SECRET), provided);

		assertThat(RECORDED).hasSize(2);
		String generated = RECORDED.get(0).requestId();
		assertThat(generated).isNotBlank();
		assertThat(UUID.fromString(generated)).isNotNull();
		assertThat(RECORDED.get(1).requestId()).isEqualTo(provided);
		assertThat(second.getHeaders().getFirst("X-Request-Id")).isEqualTo(provided);
	}

	@Test
	@DisplayName("status e corpo de erro do core sao repassados ao cliente")
	void downstreamErrorStatusIsPassedThrough() throws Exception {
		CORE_STUB.createContext("/alunos/conflict", exchange -> respond(exchange, 409, "{\"erro\":\"conflito\"}"));
		try {
			ResponseEntity<String> response = get("/api/alunos/conflict", "Bearer " + signJwt(TEST_SECRET));

			assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
			assertThat(response.getBody()).isEqualTo("{\"erro\":\"conflito\"}");
		}
		finally {
			CORE_STUB.removeContext("/alunos/conflict");
		}
	}

	@Test
	@DisplayName("fora de /api, com token valido -> 404 sem stack trace")
	void unknownPathIsNotFound() throws Exception {
		ResponseEntity<String> response = get("/nao-existe", "Bearer " + signJwt(TEST_SECRET));

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(response.getBody()).doesNotContain("at org.springframework");
	}

	// ---------------------------------------------------------------- helpers

	ResponseEntity<String> get(String path, String authorization) {
		return getWithRequestId(path, authorization, null);
	}

	ResponseEntity<String> getWithRequestId(String path, String authorization, String requestId) {
		HttpHeaders headers = new HttpHeaders();
		if (authorization != null) {
			headers.set(HttpHeaders.AUTHORIZATION, authorization);
		}
		if (requestId != null) {
			headers.set("X-Request-Id", requestId);
		}
		return send(HttpMethod.GET, path, headers, null);
	}

	ResponseEntity<String> post(String path, String authorization, String body) {
		HttpHeaders headers = new HttpHeaders();
		if (authorization != null) {
			headers.set(HttpHeaders.AUTHORIZATION, authorization);
		}
		headers.setContentType(MediaType.APPLICATION_JSON);
		return send(HttpMethod.POST, path, headers, body);
	}

	ResponseEntity<String> send(HttpMethod method, String path, HttpHeaders headers, String body) {
		var request = client.method(method).uri(path).headers(h -> h.addAll(headers));
		if (body != null) {
			request = request.body(body);
		}
		return request.retrieve().onStatus(status -> true, (req, res) -> { }).toEntity(String.class);
	}

	void assertJsonError(ResponseEntity<String> response, HttpStatus status, String erro) {
		assertThat(response.getStatusCode()).isEqualTo(status);
		assertThat(response.getHeaders().getContentType()).isNotNull().matches(ct -> ct.isCompatibleWith(MediaType.APPLICATION_JSON), "is JSON");
		JsonNode json = objectMapper.readTree(response.getBody());
		assertThat(json.get("status").asInt()).isEqualTo(status.value());
		assertThat(json.get("erro").asText()).isEqualTo(erro);
		assertThat(json.get("mensagem").asText()).isNotBlank();
		assertThat(response.getBody()).doesNotContain("Exception", "at org.springframework");
	}

	String signJwt(String secret) throws Exception {
		return signJwt(secret, Instant.now(), Instant.now().plusSeconds(300));
	}

	/** Token com o claim "roles" (RBAC): e dele que o gateway tira ROLE_ALUNO / ROLE_ADMIN. */
	String signJwtWithRole(String role) throws Exception {
		SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.HS256).type(JOSEObjectType.JWT).build(),
				new com.nimbusds.jwt.JWTClaimsSet.Builder().subject("aluno-1").issuer("gamificacao")
					.issueTime(Date.from(Instant.now())).expirationTime(Date.from(Instant.now().plusSeconds(300)))
					.claim("roles", List.of(role)).build());
		jwt.sign(new MACSigner(TEST_SECRET.getBytes(StandardCharsets.UTF_8)));
		return jwt.serialize();
	}

	@Test
	@DisplayName("rota do servico de IA: /api/ai/** exige sessao e repassa a credencial ao servico")
	void aiRouteRelaysCredential() throws Exception {
		assertJsonError(get("/api/ai/orientacao", null), HttpStatus.UNAUTHORIZED, "Nao autenticado");

		ResponseEntity<String> resposta = get("/api/ai/orientacao", "Bearer " + signJwt(TEST_SECRET));

		assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(RECORDED.getLast().path()).isEqualTo("/orientacao");
		assertThat(RECORDED.getLast().authorization()).startsWith("Bearer ");
	}

	@Test
	@DisplayName("Swagger UI pela borda: /api/swagger redireciona e /docs/** segue ao core sem prefixo")
	void swaggerUiPelaBorda() throws Exception {
		// sem sessao: 401 antes de qualquer redirecionamento
		assertJsonError(get("/api/swagger", null), HttpStatus.UNAUTHORIZED, "Nao autenticado");

		// com sessao: 302 para a pagina sob /api
		ResponseEntity<Void> redirecionamento = RestClient.create("http://localhost:" + gatewayPort).get()
				.uri("/api/swagger").header(HttpHeaders.AUTHORIZATION, "Bearer " + signJwt(TEST_SECRET))
				.exchange((request, response) -> new ResponseEntity<Void>(response.getHeaders(), response.getStatusCode()));
		assertThat(redirecionamento.getStatusCode()).isEqualTo(HttpStatus.FOUND);
		assertThat(redirecionamento.getHeaders().getFirst(HttpHeaders.LOCATION)).isEqualTo("/api/swagger-ui/index.html");

		// a referencia absoluta do Swagger UI chega ao core com o caminho intacto
		ResponseEntity<String> config = get("/docs/swagger-config", "Bearer " + signJwt(TEST_SECRET));
		assertThat(config.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(RECORDED.getLast().path()).isEqualTo("/docs/swagger-config");
	}

	@Test
	@DisplayName("(RBAC) a rota do ML (/api/ml/**) e so para ADMIN")
	void mlRouteIsAdminOnly() throws Exception {
		// ALUNO: 403 e nada chega ao ML
		assertJsonError(get("/api/ml/health", "Bearer " + signJwtWithRole("ROLE_ALUNO")), HttpStatus.FORBIDDEN,
				"Acesso negado");
		assertThat(RECORDED).isEmpty();

		// ADMIN: roteado para o servico com o prefixo /api/ml removido
		ResponseEntity<String> admin = get("/api/ml/health", "Bearer " + signJwtWithRole("ROLE_ADMIN"));

		assertThat(admin.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(RECORDED).hasSize(1);
		assertThat(RECORDED.getFirst().path()).isEqualTo("/health");
	}

	String signJwt(String secret, Instant issuedAt, Instant expiresAt) throws Exception {
		SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.HS256).type(JOSEObjectType.JWT).build(),
				new com.nimbusds.jwt.JWTClaimsSet.Builder().subject("aluno-1").issuer("gamificacao")
					.issueTime(Date.from(issuedAt)).expirationTime(Date.from(expiresAt)).claim("scope", "aluno")
					.build());
		jwt.sign(new MACSigner(secret.getBytes(StandardCharsets.UTF_8)));
		return jwt.serialize();
	}

	static HttpServer startStub() {
		try {
			HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
			server.start();
			return server;
		}
		catch (IOException ex) {
			throw new IllegalStateException("Nao foi possivel iniciar o stub do core", ex);
		}
	}

	static void respond(HttpExchange exchange, int status, String body) {
		try {
			byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().set("Content-Type", "application/json");
			exchange.sendResponseHeaders(status, bytes.length);
			exchange.getResponseBody().write(bytes);
			exchange.close();
		}
		catch (IOException ex) {
			throw new IllegalStateException(ex);
		}
	}

	record RecordedRequest(String method, String path, String query, String authorization, String requestId) {
	}

}
