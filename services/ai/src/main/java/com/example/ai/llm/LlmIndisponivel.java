package com.example.ai.llm;

import java.util.Optional;

/** Adaptador de ausencia: nenhuma LLM configurada. O servico funciona sem ela. */
public record LlmIndisponivel(String modelo) implements Llm {

	@Override
	public Optional<String> gerar(String sistema, String usuario) {
		return Optional.empty();
	}

	@Override
	public boolean disponivel() {
		return false;
	}
}
