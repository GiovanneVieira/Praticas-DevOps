package com.example.ai.orientacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.example.ai.core.CoreClient;
import com.example.ai.llm.Llm;
import com.example.ai.llm.LlmFixo;
import com.example.ai.ml.MlClient;
import com.example.ai.orientacao.OrientacaoService.Resposta;

class OrientacaoServiceTest {

	private static final UUID ALUNO = UUID.randomUUID();
	private final CoreClient core = mock(CoreClient.class);
	private final MlClient ml = mock(MlClient.class);
	private final CoreClient.Credencial credencial = new CoreClient.Credencial(java.util.Map.of("Authorization", "Bearer t"));

	private List<CoreClient.Recomendacao> recomendacoes() {
		return List.of(new CoreClient.Recomendacao(10L, "Leadership Skills", "Business", 5.0, "Citado no documento «x»", "documento"));
	}

	@Test
	void comLlmDevolveOTextoGeradoEODocumentoRecuperado() {
		when(this.core.aluno(ALUNO, this.credencial)).thenReturn(new CoreClient.Aluno(ALUNO, "Ana", "BASICO", 0, 1));
		when(this.core.recomendacoes(eq(ALUNO), eq(this.credencial), eq("liderar equipe"))).thenReturn(this.recomendacoes());
		when(this.ml.buscarDocumentos(eq("liderar equipe"), anyInt())).thenReturn(List.of(
				new MlClient.Passagem("Política de Liderança", "Primeira liderança", "texto", 0.8, List.of())));
		Llm llm = new LlmFixo("Comece por Leadership Skills.");

		Resposta r = new OrientacaoService(this.core, this.ml, llm).orientar(ALUNO, this.credencial, "liderar equipe");

		assertThat(r.orientacao()).isEqualTo("Comece por Leadership Skills.");
		assertThat(r.geradoPorLlm()).isTrue();
		assertThat(r.documentos()).containsExactly(new OrientacaoService.Documento("Política de Liderança", "Primeira liderança"));
		assertThat(r.recomendacoes()).hasSize(1);
	}

	@Test
	void semLlmRespondeOFallbackComAsRecomendacoes() {
		when(this.core.aluno(ALUNO, this.credencial)).thenReturn(new CoreClient.Aluno(ALUNO, "Ana", "BASICO", 0, 0));
		when(this.core.recomendacoes(eq(ALUNO), eq(this.credencial), any())).thenReturn(this.recomendacoes());
		when(this.ml.buscarDocumentos(any(), anyInt())).thenReturn(List.of());

		Resposta r = new OrientacaoService(this.core, this.ml, new com.example.ai.llm.LlmIndisponivel("m"))
				.orientar(ALUNO, this.credencial, null);

		assertThat(r.geradoPorLlm()).isFalse();
		assertThat(r.orientacao()).startsWith(OrientacaoService.FALLBACK_PREFIX).contains("Leadership Skills");
	}

	@Test
	void servicoDeMLForaNaoImpedeAOrientacao() {
		when(this.core.aluno(ALUNO, this.credencial)).thenReturn(new CoreClient.Aluno(ALUNO, "Ana", "BASICO", 0, 0));
		when(this.core.recomendacoes(eq(ALUNO), eq(this.credencial), any())).thenReturn(this.recomendacoes());
		when(this.ml.buscarDocumentos(any(), anyInt())).thenThrow(new IllegalStateException("ml fora"));

		Resposta r = new OrientacaoService(this.core, this.ml, new LlmFixo("ok"))
				.orientar(ALUNO, this.credencial, null);

		assertThat(r.orientacao()).isEqualTo("ok");
		assertThat(r.documentos()).isEmpty();
	}

	@Test
	void semInteresseABuscaUsaAsAreasDosRecomendados() {
		when(this.core.aluno(ALUNO, this.credencial)).thenReturn(new CoreClient.Aluno(ALUNO, "Ana", "BASICO", 0, 0));
		when(this.core.recomendacoes(eq(ALUNO), eq(this.credencial), any())).thenReturn(this.recomendacoes());
		when(this.ml.buscarDocumentos(eq("Business"), anyInt())).thenReturn(List.of());

		new OrientacaoService(this.core, this.ml, new LlmFixo(null)).orientar(ALUNO, this.credencial, "");

		org.mockito.Mockito.verify(this.ml).buscarDocumentos(eq("Business"), anyInt());
	}

	@Test
	void contextoMencionaNomesNemEmails() {
		var aluno = new CoreClient.Aluno(ALUNO, "Ana Souza", "BASICO", 3, 2);

		String contexto = OrientacaoService.contexto(aluno, this.recomendacoes(), List.of());

		assertThat(contexto).contains("2 cursos concluídos").contains("Leadership Skills").doesNotContain("Ana Souza");
	}
}
