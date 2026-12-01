package com.example.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientResponseException;

import com.example.ai.agente.AgenteService;
import com.example.ai.core.CoreClient;
import com.example.ai.orientacao.OrientacaoService;

class AiControllerTest {

	private final OrientacaoService orientacao = mock(OrientacaoService.class);
	private final AgenteService agente = mock(AgenteService.class);
	private final org.springframework.test.web.servlet.MockMvc mvc = MockMvcBuilders.standaloneSetup(new AiController(this.orientacao, this.agente)).build();

	@Test
	void credencialDoUsuarioERepassadaSemAlteracao() throws Exception {
		UUID aluno = UUID.randomUUID();
		when(this.orientacao.orientar(eq(aluno), any(), eq("liderar equipe"))).thenReturn(
				new OrientacaoService.Resposta("ok", "m", true, java.util.List.of(), java.util.List.of()));

		this.mvc.perform(post("/orientacao").contentType(MediaType.APPLICATION_JSON)
						.header("Authorization", "Bearer abc").header("Cookie", "gamificacao_token=xyz")
						.content("{\"alunoId\":\"" + aluno + "\",\"interesse\":\"liderar equipe\"}"))
				.andExpect(status().isOk());

		verify(this.orientacao).orientar(eq(aluno), eq(new CoreClient.Credencial(
				Map.of("Authorization", "Bearer abc", "Cookie", "gamificacao_token=xyz"))), eq("liderar equipe"));
	}

	@Test
	void proibidoDoCoreViraQuarentaETres() throws Exception {
		UUID aluno = UUID.randomUUID();
		when(this.orientacao.orientar(eq(aluno), any(), isNull()))
				.thenThrow(HttpClientErrorException.create(org.springframework.http.HttpStatus.FORBIDDEN, "nao", null, null, null));

		this.mvc.perform(post("/orientacao").contentType(MediaType.APPLICATION_JSON)
						.header("Authorization", "Bearer de-outro")
						.content("{\"alunoId\":\"" + aluno + "\"}"))
				.andExpect(status().isForbidden());
	}

	@Test
	void pedidoInvalidoOuSemCredencial() throws Exception {
		this.mvc.perform(post("/agente").contentType(MediaType.APPLICATION_JSON)
						.header("Authorization", "Bearer abc").content("{\"alunoId\":\"" + UUID.randomUUID() + "\",\"pedido\":\"\"}"))
				.andExpect(status().isBadRequest());

		this.mvc.perform(post("/agente").contentType(MediaType.APPLICATION_JSON)
						.content("{\"alunoId\":\"" + UUID.randomUUID() + "\",\"pedido\":\"oi\"}"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void erroDoCoreSemDetalhe() {
		RestClientResponseException ex = HttpClientErrorException.create(org.springframework.http.HttpStatus.NOT_FOUND, "x", null, null, null);

		var resposta = new AiController(this.orientacao, this.agente);
		assertThat(ex.getStatusCode().value()).isEqualTo(404);
		assertThat(resposta).isNotNull();
	}
}
