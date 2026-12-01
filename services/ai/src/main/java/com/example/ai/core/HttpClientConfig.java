package com.example.ai.core;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import lombok.extern.slf4j.Slf4j;

/**
 * Cliente HTTP do servico, com descoberta de servico pelo Consul. Um pedido a
 * {@code lb://<nome>/...} e reescrito para {@code http://<instancia sadia>/...}
 * antes de sair: o servico de IA nao guarda endereco de servico.
 *
 * <p>A consulta vai a HTTP API do Consul ({@code /v1/health/service/<nome>?passing=true})
 * com cache curto — o mesmo mecanismo do core (ConsulCatalog). O LoadBalancer
 * padrao do Spring Cloud nao localizava as instancias neste servico, por isso a
 * resolucao e explicita.
 */
@Configuration
public class HttpClientConfig {

	/** Resolve instancias saudaveis no Consul, com cache de 10 s. */
	@Slf4j
	public static class ConsulCatalog {

		private static final Duration VALIDADE = Duration.ofSeconds(10);
		private final RestClient client;
		private final Map<String, Cache> cache = new ConcurrentHashMap<>();

		public ConsulCatalog(@Value("${spring.cloud.consul.host}") String host,
				@Value("${spring.cloud.consul.port:8500}") int porta) {
			var factory = new JdkClientHttpRequestFactory();
			factory.setReadTimeout(Duration.ofSeconds(2));
			this.client = RestClient.builder().baseUrl("http://" + host + ":" + porta).requestFactory(factory).build();
		}

		ConsulCatalog(RestClient client) {
			this.client = client;
		}

		public Optional<String> endereco(String servico) {
			Cache emCache = this.cache.get(servico);
			if (emCache != null && !emCache.expirou()) {
				return emCache.endereco();
			}
			Optional<String> achado = this.consultar(servico);
			this.cache.put(servico, new Cache(achado, System.nanoTime() + VALIDADE.toNanos()));
			return achado;
		}

		Optional<String> consultar(String servico) {
			try{
				@SuppressWarnings("unchecked")
				List<Map<String, Object>> instancias = this.client.get()
						.uri(uri -> uri.path("/v1/health/service/{servico}").queryParam("passing", "true").build(servico))
						.retrieve().body(List.class);
				if (instancias == null || instancias.isEmpty()) {
					return Optional.empty();
				}
				@SuppressWarnings("unchecked")
				Map<String, Object> service = (Map<String, Object>) instancias.getFirst().get("Service");
				return Optional.of("http://" + service.get("Address") + ":" + service.get("Port"));
			} catch (Exception ex) {
				log.warn("Consul indisponivel para resolver {}: {}", servico, ex.getMessage());
				return Optional.empty();
			}
		}

		private record Cache(Optional<String> endereco, long expiraEm) {
			boolean expirou() {
				return System.nanoTime() > this.expiraEm;
			}
		}
	}

	/** Reescreve {@code lb://nome/caminho} no endereco da instancia sadia. */
	public static class DescobertaInterceptor implements ClientHttpRequestInterceptor {

		static final String ESQUEMA = "lb";
		private final ConsulCatalog catalogo;
		private final String reserva;

		public DescobertaInterceptor(ConsulCatalog catalogo, String reserva) {
			this.catalogo = catalogo;
			this.reserva = reserva;
		}

		@Override
		public org.springframework.http.client.ClientHttpResponse intercept(HttpRequest request, byte[] body,
				ClientHttpRequestExecution execucao) throws java.io.IOException {
			URI uri = request.getURI();
			if (!ESQUEMA.equals(uri.getScheme())) {
				return execucao.execute(request, body);
			}
			String base = this.catalogo.endereco(uri.getHost()).orElse(this.reserva);
			URI alvo = URI.create(base + uri.getRawPath() + (uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery()));
			return execucao.execute(new org.springframework.http.client.support.HttpRequestWrapper(request) {
				@Override
				public URI getURI() {
					return alvo;
				}
			}, body);
		}
	}

	/** Endereco de reserva quando o Consul nao responde (rede interna do Compose). */
	public record Servicos(String core, String ml) {}

	@Bean
	public Servicos servicos(@Value("${app.servicos.core-reserva:http://api:8080}") String core,
			@Value("${app.servicos.ml-reserva:http://course-ml:8000}") String ml) {
		return new Servicos(core, ml);
	}

	@Bean
	public ConsulCatalog consulCatalog(@Value("${spring.cloud.consul.host}") String host,
			@Value("${spring.cloud.consul.port:8500}") int porta) {
		return new ConsulCatalog(host, porta);
	}

	/** Um builder compartilhado: cada cliente so define o seu {@code lb://<nome>}. */
	@Bean
	public RestClient.Builder restClientBuilder(ConsulCatalog catalogo, Servicos servicos) {
		var factory = new JdkClientHttpRequestFactory();
		factory.setReadTimeout(Duration.ofSeconds(20));
		return RestClient.builder().requestFactory(factory);
	}

	/** Interceptador de descoberta: entra em cada cliente (ver CoreClient). */
	@Bean
	public DescobertaInterceptor descobertaInterceptor(ConsulCatalog catalogo, Servicos servicos) {
		return new DescobertaInterceptor(catalogo, servicos.core());
	}
}
