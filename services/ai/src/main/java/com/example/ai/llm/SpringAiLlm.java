package com.example.ai.llm;

import java.util.Optional;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;

/**
 * Adaptador da LLM pelo Spring AI. O codigo nao menciona Gemini: o provedor e
 * o starter configurado e o modelo vem de {@code spring.ai.google.genai.chat.options.model}
 * (variavel de ambiente AI_MODEL). Falhas de rede, cota ou autenticacao viram
 * um resultado vazio — quem chama decide o fallback.
 */
@Slf4j
public record SpringAiLlm(ChatClient chatClient, String modelo) implements Llm {

	@Override
	public Optional<String> gerar(String sistema, String usuario) {
		try{
			String texto = this.chatClient.prompt()
					.system(sistema)
					.user(usuario)
					.call()
					.content();
			return texto == null || texto.isBlank() ? Optional.empty() : Optional.of(texto.trim());
		} catch (Exception ex){
			log.warn("Llm indisponivel ({}): {}", ex.getClass().getSimpleName(), ex.getMessage());
			return Optional.empty();
		}
	}

	@Override
	public boolean disponivel() {
		return true;
	}
}
