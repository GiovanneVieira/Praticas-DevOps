package com.example.ai.llm;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Escolhe o adaptador da LLM: com credencial configurada, o Spring AI (ChatClient
 * auto-configurado pelo starter do provedor); sem credencial, o adaptador de
 * ausencia. A decisao e so esta — o restante do servico conhece apenas {@link Llm}.
 */
@Configuration
public class LlmConfig {

	@Bean
	public Llm llm(
			org.springframework.beans.factory.ObjectProvider<ChatModel> modeloDeChat,
			@Value("${app.ai.modelo:}") String modelo) {
		ChatModel chatModel = modeloDeChat.getIfAvailable();
		return chatModel == null ? new LlmIndisponivel(modelo) : new SpringAiLlm(ChatClient.create(chatModel), modelo);
	}
}
