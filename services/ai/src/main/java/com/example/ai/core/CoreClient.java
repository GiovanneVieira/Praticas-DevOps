package com.example.ai.core;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import lombok.extern.slf4j.Slf4j;

/**
 * Acesso ao core (Spring Boot) pela rede interna, descoberto no Consul
 * ({@code lb://gamificacao}). Toda chamada leva a CREDENCIAL DO PROPRIO
 * USUARIO (header Authorization ou cookie recebidos na requisicao ao servico de
 * IA): o core aplica as mesmas regras de dono do recurso e de papel. O servico de
 * IA nao tem credencial propria e nao acessa o banco do core.
 */
@Slf4j
@Component
public class CoreClient {

	/** Credencial do usuario, repassada sem alteracao (token relay). */
	public record Credencial(Map<String, String> cabecalhos) {
		public static final Credencial ANONIMA = new Credencial(Map.of());

		public boolean presente() {
			return !this.cabecalhos.isEmpty();
		}
	}

	public record Aluno(UUID id, String name, String plano, Integer moedas, Integer cursosConcluidos) {}

	public record Recomendacao(
			Long cursoId, String titulo, String categoria, Double rating, String motivo, String origem) {}

	public record Matricula(UUID id, Long cursoId, String titulo, String status, Double notaFinal, Integer avaliacao) {}

	public record Treinamento(String jobId, String status) {}

	private final RestClient client;

	public CoreClient(RestClient.Builder builder, HttpClientConfig.DescobertaInterceptor descoberta) {
		// lb://gamificacao: a instancia sadia e resolvida no Consul pelo interceptador.
		// O interceptador entra aqui (e nao no builder compartilhado) porque clone()
		// nao carrega os interceptadores do builder original.
		this.client = builder.clone().baseUrl("lb://gamificacao").requestInterceptor(descoberta).build();
	}

	public Aluno aluno(UUID alunoId, Credencial credencial) {
		return this.client.get().uri("/alunos/{id}", alunoId).headers(h -> credencial.cabecalhos().forEach(h::set))
				.retrieve().body(Aluno.class);
	}

	public List<Recomendacao> recomendacoes(UUID alunoId, Credencial credencial, String interesse) {
		return this.client.get()
				.uri(uri -> {
					var q = uri.path("/alunos/{id}/recomendacoes").queryParam("limit", 6);
					if (interesse != null && !interesse.isBlank()) {
						q = q.queryParam("interesse", interesse);
					}
					return q.build(alunoId);
				})
				.headers(h -> credencial.cabecalhos().forEach(h::set))
				.retrieve().body(new ParameterizedTypeReference<List<Recomendacao>>() {});
	}

	public List<Matricula> matriculas(UUID alunoId, Credencial credencial) {
		return this.client.get().uri("/alunos/{id}/matriculas", alunoId)
				.headers(h -> credencial.cabecalhos().forEach(h::set))
				.retrieve().body(new ParameterizedTypeReference<List<Matricula>>() {});
	}

	/** Acao que muda estado: so e chamada com autorizacao explicita do usuario. */
	public Treinamento solicitarTreinamento(UUID alunoId, Credencial credencial) {
		return this.client.post().uri("/alunos/{id}/treinamentos", alunoId)
				.headers(h -> credencial.cabecalhos().forEach(h::set))
				.retrieve().body(Treinamento.class);
	}
}
