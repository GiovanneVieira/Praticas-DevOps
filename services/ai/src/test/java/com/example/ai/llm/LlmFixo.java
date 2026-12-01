package com.example.ai.llm;

import java.util.Optional;

/** Llm de teste: devolve sempre o mesmo texto (ou vazio, se null). Pode ser estendida para inspecionar prompts. */
public class LlmFixo implements Llm {

	private final String texto;

	public LlmFixo(String texto) {
		this.texto = texto;
	}

	@Override
	public Optional<String> gerar(String sistema, String usuario) {
		return this.texto == null ? Optional.empty() : Optional.of(this.texto);
	}

	@Override
	public String modelo() {
		return "modelo-de-teste";
	}

	@Override
	public boolean disponivel() {
		return this.texto != null;
	}
}
