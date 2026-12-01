package com.example.ai.agente;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.example.ai.core.CoreClient;
import com.example.ai.llm.Llm;
import com.example.ai.llm.LlmFixo;

class AgenteServiceTest {

	private static final UUID ALUNO = UUID.randomUUID();
	private final CoreClient core = mock(CoreClient.class);
	private final CoreClient.Credencial credencial = new CoreClient.Credencial(Map.of("Cookie", "gamificacao_token=x"));

	private CoreClient.Aluno aluno() {
		return new CoreClient.Aluno(ALUNO, "Ana", "BASICO", 0, 0);
	}

	@Test
	void semAutorizacaoNaoLeDadosNemChamaALlm() {
		when(this.core.aluno(ALUNO, this.credencial)).thenReturn(aluno());
		Llm llm = mock(Llm.class);

		var r = new AgenteService(this.core, llm).conversar(ALUNO, this.credencial, "quais são meus cursos?", false);

		assertThat(r.autorizado()).isFalse();
		assertThat(r.resposta()).isEqualTo(AgenteService.MENSAGEM_SEM_AUTORIZACAO);
		assertThat(r.ferramentasUsadas()).isEmpty();
		verify(llm, never()).gerar(any(), any());
		verify(this.core, never()).recomendacoes(any(), any(), any());
		verify(this.core, never()).solicitarTreinamento(any(), any());
	}

	@Test
	void ferramentaQueMudaEstadoExigeAutorizacao() {
		var servico = new AgenteService(this.core, new LlmFixo(null));
		var semAutorizacao = servico.new FerramentasDoAluno(ALUNO, this.credencial, false);

		assertThat(semAutorizacao.solicitar_treinamento()).contains("sem autorização");
		assertThat(semAutorizacao.usadas()).isEmpty();
		verify(this.core, never()).solicitarTreinamento(any(), any());

		var comAutorizacao = servico.new FerramentasDoAluno(ALUNO, this.credencial, true);
		when(this.core.solicitarTreinamento(ALUNO, this.credencial)).thenReturn(new CoreClient.Treinamento("job-1", "QUEUED"));

		assertThat(comAutorizacao.solicitar_treinamento()).contains("job-1").contains("QUEUED");
		assertThat(comAutorizacao.usadas()).containsExactly("solicitar_treinamento");
	}

	@Test
	void pedidoSobreCursosConsultaRecomendacoesEMatriculasComACredencialDoUsuario() {
		when(this.core.aluno(ALUNO, this.credencial)).thenReturn(aluno());
		when(this.core.recomendacoes(ALUNO, this.credencial, null)).thenReturn(List.of(
				new CoreClient.Recomendacao(1L, "Leadership Skills", "Business", 5.0, "Bem avaliado", "rating")));
		when(this.core.matriculas(ALUNO, this.credencial)).thenReturn(List.of(
				new CoreClient.Matricula(UUID.randomUUID(), 1L, "Leadership Skills", "INICIADO", null, null)));
		var prompts = new java.util.ArrayList<String>();
		Llm llm = new LlmFixo("Voce tem 1 curso em andamento.") {
			@Override
			public Optional<String> gerar(String sistema, String usuario) {
				prompts.add(usuario);
				return super.gerar(sistema, usuario);
			}
		};

		var r = new AgenteService(this.core, llm).conversar(ALUNO, this.credencial, "quais cursos voce recomenda?", true);

		assertThat(r.geradoPorLlm()).isTrue();
		assertThat(r.ferramentasUsadas()).containsExactly("listar_recomendacoes", "listar_matriculas");
		assertThat(prompts.getFirst()).contains("Leadership Skills").contains("[INICIADO]").doesNotContain("Ana");
		verify(this.core, never()).solicitarTreinamento(any(), any());
	}

	@Test
	void pedidoDeTreinamentoDisparaAFerramentaAutorizada() {
		when(this.core.aluno(ALUNO, this.credencial)).thenReturn(aluno());
		when(this.core.solicitarTreinamento(ALUNO, this.credencial)).thenReturn(new CoreClient.Treinamento("job-2", "QUEUED"));

		var r = new AgenteService(this.core, new LlmFixo("Treinamento solicitado."))
				.conversar(ALUNO, this.credencial, "solicite um treinamento do modelo", true);

		assertThat(r.ferramentasUsadas()).containsExactly("solicitar_treinamento");
		assertThat(r.resposta()).isEqualTo("Treinamento solicitado.");
	}

	@Test
	void semLlmRespondeComOsDadosDasFerramentasDeLeitura() {
		when(this.core.aluno(ALUNO, this.credencial)).thenReturn(aluno());
		when(this.core.recomendacoes(ALUNO, this.credencial, null)).thenReturn(List.of());
		when(this.core.matriculas(ALUNO, this.credencial)).thenReturn(List.of());

		var r = new AgenteService(this.core, new com.example.ai.llm.LlmIndisponivel("m"))
				.conversar(ALUNO, this.credencial, "meu progresso", true);

		assertThat(r.geradoPorLlm()).isFalse();
		assertThat(r.resposta()).startsWith(AgenteService.OrientacaoSemLlm.PREFIXO).contains("nenhuma recomendação");
	}
}
