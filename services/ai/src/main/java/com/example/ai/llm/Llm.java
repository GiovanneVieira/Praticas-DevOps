package com.example.ai.llm;

import java.util.Optional;

/**
 * Porta de acesso a LLM. E a UNICA dependencia do servico em relacao a
 * inteligencia artificial generativa: orientacao e agente falam com esta
 * interface e nao com Gemini nem com o Spring AI.
 *
 * <p>O adaptador {@link SpringAiLlm} implementa a chamada com Spring AI; o
 * provedor (Gemini hoje) e o modelo ficam na configuracao. Sem credencial
 * configurada, {@link LlmIndisponivel} responde "vazio" e o servico segue no
 * ar com o fallback de cada caso de uso.
 */
public interface Llm {

	/**
	 * Gera um texto a partir de instrucoes de sistema e de usuario.
	 *
	 * @return o texto gerado, ou vazio quando a LLM nao esta configurada ou falhou
	 */
	Optional<String> gerar(String sistema, String usuario);

	/** Nome do modelo configurado (informativo; vai na resposta). */
	String modelo();

	/** Se ha um provedor configurado para gerar texto. */
	boolean disponivel();
}
