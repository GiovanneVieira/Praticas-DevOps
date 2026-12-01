package com.example.ai;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import com.example.ai.llm.Llm;
import com.example.ai.llm.LlmIndisponivel;

/**
 * O servico tem de subir SEM chave de LLM e sem Consul (cenario de
 * "docker compose up --build" num clone limpo): os endpoints respondem com o
 * fallback em vez de derrubar a aplicacao.
 */
@SpringBootTest
@TestPropertySource(properties = {
		"spring.cloud.consul.enabled=false",
		"spring.cloud.consul.discovery.enabled=false",
		"spring.cloud.discovery.enabled=false",
		"spring.ai.google.genai.api-key=",
		"app.ai.modelo=gemini-3.8-flash"
})
class AiApplicationTests {

	@Test
	void semChaveUsaOAdaptadorDeAusencia(@org.springframework.beans.factory.annotation.Autowired Llm llm) {
		assertThat(llm).isInstanceOf(LlmIndisponivel.class);
		assertThat(llm.modelo()).isEqualTo("gemini-3.8-flash");
		assertThat(llm.disponivel()).isFalse();
	}
}

class AiSemChaveEnvironmentPostProcessorTest {

	private org.springframework.core.env.ConfigurableEnvironment ambiente(String chave, String chat) {
		var env = new org.springframework.core.env.StandardEnvironment();
		env.getPropertySources().addFirst(new org.springframework.core.env.MapPropertySource("teste",
				java.util.Map.of("spring.ai.google.genai.api-key", chave, "spring.ai.model.chat", chat)));
		return env;
	}

	@Test
	void semChaveODialogoComOModeloEDesligado() {
		var env = this.ambiente("  ", "google-genai");

		new AiSemChaveEnvironmentPostProcessor().postProcessEnvironment(env, null);

		assertThat(env.getProperty("spring.ai.model.chat")).isEqualTo("none");
	}

	@Test
	void comChaveNadaMuda() {
		var env = this.ambiente("AIza...", "google-genai");

		new AiSemChaveEnvironmentPostProcessor().postProcessEnvironment(env, null);

		assertThat(env.getProperty("spring.ai.model.chat")).isEqualTo("google-genai");
	}
}
