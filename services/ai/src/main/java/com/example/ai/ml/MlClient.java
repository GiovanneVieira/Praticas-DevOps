package com.example.ai.ml;

import java.util.List;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;

import com.example.ai.core.HttpClientConfig;
import org.springframework.web.client.RestClient;

/**
 * Acesso ao servico de ML (FastAPI) pela rede interna ({@code lb://course-ml}).
 * Usado so para a RECUPERACAO do RAG (trechos dos documentos institucionais);
 * as recomendacoes em si vem do core, que ja as combina com o ML.
 */
@Component
public class MlClient {

	/** Trecho de um documento institucional, com os cursos do catalogo que ele cita. */
	public record CursoCitado(Long cursoId, String titulo) {}

	public record Passagem(String documento, String secao, String texto, Double score, List<CursoCitado> cursos) {}

	private final RestClient client;

	public MlClient(RestClient.Builder builder, HttpClientConfig.DescobertaInterceptor descoberta) {
		// lb://course-ml: instancia sadia resolvida no Consul pelo interceptador
		this.client = builder.clone().baseUrl("lb://course-ml").requestInterceptor(descoberta).build();
	}

	public List<Passagem> buscarDocumentos(String consulta, int k) {
		return this.client.get()
				.uri(uri -> uri.path("/rag/busca").queryParam("q", consulta).queryParam("k", k).build())
				.retrieve().body(new ParameterizedTypeReference<List<Passagem>>() {});
	}

	/** A consulta fica vazia quando nao ha o que buscar: devolve lista vazia em vez de chamar. */
	public static boolean consultaValida(String consulta) {
		return consulta != null && consulta.trim().length() >= 3;
	}
}
