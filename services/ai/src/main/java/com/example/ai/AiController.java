package com.example.ai;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClientResponseException;

import com.example.ai.agente.AgenteService;
import com.example.ai.core.CoreClient;
import com.example.ai.orientacao.OrientacaoService;

import lombok.RequiredArgsConstructor;

/**
 * Entrada do servico de IA. Nao autentica por conta propria: so o gateway o
 * alcansa, e o gateway exige sessao. A credencial recebida (header
 * Authorization ou cookie) e a credencial DO USUARIO, repassada ao core em cada
 * chamada — o core decide o que o usuario pode (dono do recurso e papel).
 */
@RestController
@RequiredArgsConstructor
public class AiController {

	public record OrientacaoRequest(
			@NotNull UUID alunoId,
			@Size(max = 300) String interesse) {}

	public record AgenteRequest(
			@NotNull UUID alunoId,
			@NotBlank @Size(max = 500) String pedido,
			/** Autorizacao explicita: ausente ou nulo conta como NAO autorizado. */
			Boolean autorizado) {}

	public record Erro(int status, String erro, String mensagem) {}

	private final OrientacaoService orientacao;
	private final AgenteService agente;

	/** POST /orientacao — orientacao de estudo (RAG + geracao). */
	@PostMapping("/orientacao")
	public ResponseEntity<?> orientar(@Valid @RequestBody OrientacaoRequest corpo, HttpServletRequest request) {
		try{
			return ResponseEntity.ok(this.orientacao.orientar(corpo.alunoId(), credencial(request), corpo.interesse()));
		} catch (RestClientResponseException ex) {
			return erro(ex, "Não foi possível montar a orientação");
		}
	}

	/** POST /agente — assistente com ferramentas, mediante autorizacao do usuario. */
	@PostMapping("/agente")
	public ResponseEntity<?> conversar(@Valid @RequestBody AgenteRequest corpo, HttpServletRequest request) {
		try{
			return ResponseEntity.status(HttpStatus.OK)
					.body(this.agente.conversar(corpo.alunoId(), credencial(request), corpo.pedido(),
							Boolean.TRUE.equals(corpo.autorizado())));
		} catch (RestClientResponseException ex) {
			return erro(ex, "Não foi possível atender o pedido");
		}
	}

	/** Repassa a credencial do usuario sem interpretar (token relay). */
	static CoreClient.Credencial credencial(HttpServletRequest request) {
		var cabecalhos = new java.util.HashMap<String, String>();
		for (String nome : List.of("Authorization", "Cookie")) {
			String valor = request.getHeader(nome);
			if (valor != null && !valor.isBlank()) {
				cabecalhos.put(nome, valor);
			}
		}
		if (cabecalhos.isEmpty()) {
			throw new IllegalStateException("credencial ausente");
		}
		return new CoreClient.Credencial(Map.copyOf(cabecalhos));
	}

	/** Sem credencial do usuario nao ha o que repassar ao core: o chamador precisa autenticar-se. */
	@org.springframework.web.bind.annotation.ExceptionHandler(IllegalStateException.class)
	public ResponseEntity<Erro> credencialAusente(IllegalStateException ex) {
		return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
				.body(new Erro(401, "credencial_ausente", "Envie a credencial do usuário (sessão pelo gateway)."));
	}

	private static ResponseEntity<Erro> erro(RestClientResponseException ex, String mensagem) {
		int status = ex.getStatusCode().value();
		String detalhe = status == 403
				? "Este usuário não tem acesso aos dados solicitados."
				: status == 404 ? "Colaborador não encontrado." : mensagem + " agora. Tente novamente.";
		return ResponseEntity.status(status == 403 || status == 404 ? status : 502)
				.body(new Erro(status, "requisicao_recusada", detalhe));
	}
}
