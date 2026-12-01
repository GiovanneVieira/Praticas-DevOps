package com.example.ai;

import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.util.Map;

/**
 * Sem credencial do provedor (GEMINI_API_KEY em branco) a autoconfiguracao da
 * LLM nao consegue criar o cliente e derrubaria a subida. Este processador roda
 * antes dos beans: detecta a ausencia e desliga o modelo de chat
 * ({@code spring.ai.model.chat=none}). O servico sobe e responde com o
 * fallback; com a chave definida, nada e alterado.
 */
public class AiSemChaveEnvironmentPostProcessor implements EnvironmentPostProcessor {

	static final String CHAVE = "spring.ai.google.genai.api-key";

	@Override
	public void postProcessEnvironment(ConfigurableEnvironment environment, org.springframework.boot.SpringApplication application) {
		String chave = environment.getProperty(CHAVE, "");
		String modeloDeChat = environment.getProperty("spring.ai.model.chat", "");
		if (chave.isBlank() && !modeloDeChat.equalsIgnoreCase("none")) {
			environment.getPropertySources().addFirst(new MapPropertySource("ai-sem-chave",
					Map.of("spring.ai.model.chat", "none")));
		}
	}
}
