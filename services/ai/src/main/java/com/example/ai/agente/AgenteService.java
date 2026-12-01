package com.example.ai.agente;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Service;

import com.example.ai.core.CoreClient;
import com.example.ai.llm.Llm;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * RF04: agente de IA que coordena tarefas de orientacao e acompanhamento — só
 * com autorização explicita do usuario.
 *
 * <p>Como a autorizacao funciona: cada pedido ao agente carrega a credencial do
 * proprio usuario (token relay). As ferramentas chamam o core com ESSA
 * credencial, entao o agente so consegue o que o usuario conseguiria fazer sozinho
 * (o core aplica dono do recurso e papel). E as ferramentas que mudam estado
 * (solicitar treinamento) so existem quando o usuario marca "autorizo".
 *
 * <p>Objetivo por pedido: as ferramentas recebem o contexto da requisicao
 * (aluno e credencial); nada e compartilhado entre usuarios.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgenteService {

	static final String SISTEMA = """
			Você é o assistente de aprendizagem da plataforma LevelUp. Responda em português do Brasil, em texto
			corrente e de forma breve. Para falar de cursos, matrículas ou treinamentos do colaborador, use SOMENTE as
			ferramentas disponíveis; não invente dados. Se uma ação não for permitida, explique e diga ao colaborador
			como autorizá-la na tela.
			""";

	public record Resposta(
			String resposta,
			String modelo,
			boolean geradoPorLlm,
			boolean autorizado,
			List<String> ferramentasUsadas) {}

	private final CoreClient core;
	private final Llm llm;

	public Resposta conversar(UUID alunoId, CoreClient.Credencial credencial, String pedido, boolean autorizado) {
		var ferramentas = new FerramentasDoAluno(alunoId, credencial, autorizado);
		// valida a credencial e a posse do recurso antes de qualquer coisa
		var aluno = this.core.aluno(alunoId, credencial);

		if (!autorizado) {
			return new Resposta(MENSAGEM_SEM_AUTORIZACAO, this.llm.modelo(), false, false, List.of());
		}
		String contexto = "Colaborador: plano %s, %d cursos concluídos.\nPedido: %s"
				.formatted(aluno.plano(), aluno.cursosConcluidos(), pedido);
		String resposta = this.llm.gerar(SISTEMA, contexto + "\n\nDados consultados pelas ferramentas:\n"
				+ this.consultar(ferramentas, pedido))
				.orElseGet(() -> this.respostaSemLlm(ferramentas));
		return new Resposta(resposta, this.llm.modelo(), this.llm.disponivel() && !resposta.startsWith(
				OrientacaoSemLlm.PREFIXO), true, ferramentas.usadas());
	}

	/**
	 * Consulta deterministica: so as ferramentas de LEITURA, sempre que o pedido
	 * se refere a recomendacoes ou matriculas. A ferramenta que muda estado
	 * (solicitar treinamento) nunca e disparada por heuristica de texto: so
	 * quando o pedido pede explicitamente o retreinamento.
	 */
	private String consultar(FerramentasDoAluno ferramentas, String pedido) {
		var texto = new StringBuilder();
		String p = pedido == null ? "" : pedido.toLowerCase();
		if (p.matches(".*(recomend|curso|orienta|estud|aprender|matr[ií]cul|hist[oó]rico|progresso).*")) {
			texto.append("Recomendacoes:\n").append(ferramentas.listar_recomendacoes());
			texto.append("Matriculas:\n").append(ferramentas.listar_matriculas());
		}
		if (p.matches(".*(treinament|retreinar|modelo).*")) {
			texto.append(ferramentas.solicitar_treinamento()).append('\n');
		}
		return texto.length() == 0 ? "(nenhuma)" : texto.toString();
	}

	static final String MENSAGEM_SEM_AUTORIZACAO = """
			Para usar o assistente é preciso autorizá-lo a acessar seus dados e a agir em seu nome. \
			Marque a opção "Autorizo o assistente" e repita o pedido. Sem a autorização, nenhuma informação sua \
			é lida e nenhuma ação é executada.""";

	/** Sem LLM: executa um plano fixo (recomendações e matrículas) e devolve em texto. */
	private String respostaSemLlm(FerramentasDoAluno ferramentas) {
		var texto = new StringBuilder(OrientacaoSemLlm.PREFIXO);
		try{
			texto.append(" Suas recomendações atuais: ").append(ferramentas.listar_recomendacoes());
			texto.append(" Suas matrículas: ").append(ferramentas.listar_matriculas());
		} catch (RuntimeException ex) {
			texto.append(" Não foi possível consultar seus dados agora.");
		}
		return texto.toString();
	}

	static final class OrientacaoSemLlm {

		static final String PREFIXO = "O assistente de IA não está disponível agora.";

		private OrientacaoSemLlm() {}
	}

	/**
	 * Ferramentas do agente para UM pedido. Sao metodos de instancia porque o
	 * contexto (aluno, credencial, autorizacao) e por requisicao: nada vaza
	 * entre usuarios.
	 */
	final class FerramentasDoAluno {

		private final UUID alunoId;
		private final CoreClient.Credencial credencial;
		private final boolean autorizado;
		private final List<String> usadas = new ArrayList<>();

		FerramentasDoAluno(UUID alunoId, CoreClient.Credencial credencial, boolean autorizado) {
			this.alunoId = alunoId;
			this.credencial = credencial;
			this.autorizado = autorizado;
		}

		List<String> usadas() {
			return List.copyOf(this.usadas);
		}

		private void registra(String nome) {
			if (!this.usadas.contains(nome)) {
				this.usadas.add(nome);
			}
		}

		@Tool(description = "Lista os cursos recomendados para o colaborador, com o motivo de cada recomendação.")
		public String listar_recomendacoes() {
			this.registra("listar_recomendacoes");
			var itens = AgenteService.this.core.recomendacoes(this.alunoId, this.credencial, null);
			if (itens.isEmpty()) {
				return "nenhuma recomendação no momento";
			}
			var sb = new StringBuilder();
			for (var r : itens) {
				sb.append("- ").append(r.titulo()).append(" (").append(r.motivo()).append(")\n");
			}
			return sb.toString();
		}

		@Tool(description = "Lista as matrículas do colaborador com o status de cada curso.")
		public String listar_matriculas() {
			this.registra("listar_matriculas");
			var itens = AgenteService.this.core.matriculas(this.alunoId, this.credencial);
			if (itens.isEmpty()) {
				return "nenhuma matrícula";
			}
			var sb = new StringBuilder();
			for (var m : itens) {
				sb.append("- ").append(m.titulo()).append(" [").append(m.status()).append("]\n");
			}
			return sb.toString();
		}

		@Tool(description = "Solicita o retreinamento do modelo de recomendacao. Muda o estado: use somente quando o "
				+ "colaborador pedir explicitamente e houver autorizacao.")
		public String solicitar_treinamento() {
			if (!this.autorizado) {
				return "sem autorização do colaborador para solicitar treinamento";
			}
			this.registra("solicitar_treinamento");
			var t = AgenteService.this.core.solicitarTreinamento(this.alunoId, this.credencial);
			return "treinamento solicitado: " + t.jobId() + " (" + t.status() + ")";
		}
	}
}
