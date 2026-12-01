package com.example.ai.llm;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

/** A escolha do adaptador da LLM depende so da presenca de um ChatModel. */
class LlmConfigTest {

	private final LlmConfig config = new LlmConfig();

	@Test
	void semChatClientUsaOAdaptadorDeAusencia() {
		var provedor = new DefaultListableBeanFactory().getBeanProvider(ChatModel.class);

		Llm llm = this.config.llm(provedor, "gemini-3.8-flash");

		assertThat(llm).isInstanceOf(LlmIndisponivel.class);
		assertThat(llm.disponivel()).isFalse();
		assertThat(llm.gerar("s", "u")).isEmpty();
		assertThat(llm.modelo()).isEqualTo("gemini-3.8-flash");
	}

	@Test
	void comChatModelUsaOAdaptadorDoSpringAi() {
		var fabrica = new DefaultListableBeanFactory();
		fabrica.registerSingleton("chatModel", Mockito.mock(ChatModel.class));

		Llm llm = this.config.llm(fabrica.getBeanProvider(ChatModel.class), "gemini-3.8-flash");

		assertThat(llm).isInstanceOf(SpringAiLlm.class);
		assertThat(llm.disponivel()).isTrue();
		assertThat(llm.modelo()).isEqualTo("gemini-3.8-flash");
	}

	@Test
	void SpringAiLlmEngoleFalhaDoFornecedor() {
		ChatClient falhando = Mockito.mock(ChatClient.class, Mockito.RETURNS_DEEP_STUBS);
		Mockito.when(falhando.prompt()).thenThrow(new IllegalStateException("cota esgotada"));

		Llm llm = new SpringAiLlm(falhando, "gemini-3.8-flash");

		assertThat(llm.disponivel()).isTrue();
		assertThat(llm.gerar("s", "u")).isEmpty();
	}

	@Test
	void SpringAiLlmDevolveOTextoGerado() {
		ChatClient ok = Mockito.mock(ChatClient.class, Mockito.RETURNS_DEEP_STUBS);
		Mockito.when(ok.prompt().system("s").user("u").call().content()).thenReturn("  orientação  ");

		assertThat(new SpringAiLlm(ok, "m").gerar("s", "u")).contains("orientação");
	}
}
