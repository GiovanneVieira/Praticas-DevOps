package com.example.ai.orientacao;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.example.ai.core.CoreClient;
import com.example.ai.llm.Llm;
import com.example.ai.ml.MlClient;

import lombok.RequiredArgsConstructor;

/**
 * RF03 (RAG) + geracao: monta o contexto do aluno (perfil, recomendacoes com a
 * origem de cada uma e os trechos dos documentos institucionais) e pede a LLM
 * uma orientacao curta. Sem LLM, responde o mesmo contexto em texto fixo — o
 * usuario nunca fica sem resposta por causa do fornecedor do modelo.
 */
@Service
@RequiredArgsConstructor
public class OrientacaoService {

	static final String SISTEMA = """
			Você é o orientador de aprendizagem da plataforma LevelUp, de uma empresa de educação corporativa.
			Escreva em português do Brasil, em texto corrido (sem markdown), entre 80 e 160 palavras.
			Receberá o perfil de um colaborador, cursos recomendados e trechos de documentos institucionais.
			Oriente os próximos passos de estudo desse colaborador, citando apenas cursos que aparecem na lista
			recebida e justificando com os trechos dos documentos quando existirem.
			Não invente cursos, notas, nomes ou fatos que não estejam no contexto. Se o contexto for insuficiente,
			diga isso e sugira que o colaborador explore o catálogo e avalie os cursos que concluir.
			""";

	public record Documento(String documento, String secao) {}

	public record Recomendado(Long cursoId, String titulo, String motivo, String origem) {}

	public record Resposta(
			String orientacao,
			String modelo,
			boolean geradoPorLlm,
			List<Documento> documentos,
			List<Recomendado> recomendacoes) {}

	private final CoreClient core;
	private final MlClient ml;
	private final Llm llm;

	public Resposta orientar(UUID alunoId, CoreClient.Credencial credencial, String interesse) {
		var aluno = this.core.aluno(alunoId, credencial);
		var recomendacoes = this.core.recomendacoes(alunoId, credencial, interesse);
		var passagens = this.buscarPassagens(interesse, recomendacoes);

		List<Documento> documentos = passagens.stream()
				.map(p -> new Documento(p.documento(), p.secao()))
				.distinct()
				.toList();
		List<Recomendado> recomendados = recomendacoes.stream()
				.map(r -> new Recomendado(r.cursoId(), r.titulo(), r.motivo(), r.origem()))
				.toList();

		String contexto = this.contexto(aluno, recomendacoes, passagens);
		String orientacao = this.llm.gerar(SISTEMA, contexto)
				.orElseGet(() -> this.fallback(recomendacoes, passagens));
		return new Resposta(orientacao, this.llm.modelo(), this.llm.disponivel() && !orientacao.startsWith(FALLBACK_PREFIX),
				documentos, recomendados);
	}

	/** Consulta aos documentos: o interesse digitado ou, sem ele, as áreas dos cursos recomendados. */
	private List<MlClient.Passagem> buscarPassagens(String interesse, List<CoreClient.Recomendacao> recomendacoes) {
		String consulta = interesse;
		if (!MlClient.consultaValida(consulta)) {
			Set<String> areas = new LinkedHashSet<>();
			recomendacoes.forEach(r -> {
				if (r.categoria() != null && !r.categoria().isBlank()) {
					areas.add(r.categoria());
				}
			});
			consulta = String.join(" ", areas);
		}
		if (!MlClient.consultaValida(consulta)) {
			return List.of();
		}
		try{
			List<MlClient.Passagem> passagens = this.ml.buscarDocumentos(consulta, 3);
			return passagens == null ? List.of() : passagens;
		} catch (RuntimeException ex) {
			return List.of(); // servico de ML fora: a orientacao segue sem os trechos
		}
	}

	static String contexto(CoreClient.Aluno aluno, List<CoreClient.Recomendacao> recomendacoes,
			List<MlClient.Passagem> passagens) {
		var sb = new StringBuilder();
		sb.append("Perfil do colaborador: plano ").append(aluno.plano())
				.append(", ").append(aluno.cursosConcluidos()).append(" cursos concluídos na plataforma.\n\n");
		sb.append("Cursos recomendados (título | área | por que foi recomendado):\n");
		if (recomendacoes.isEmpty()) {
			sb.append("- (nenhuma recomendação no momento)\n");
		}
		for (var r : recomendacoes) {
			sb.append("- ").append(r.titulo()).append(" | ").append(r.categoria()).append(" | ").append(r.motivo())
					.append('\n');
		}
		sb.append("\nTrechos de documentos institucionais relevantes:\n");
		if (passagens.isEmpty()) {
			sb.append("- (nenhum trecho recuperado)\n");
		}
		for (var p : passagens) {
			sb.append("- Documento «").append(p.documento()).append("», seção ").append(p.secao()).append(": ")
					.append(p.texto()).append('\n');
		}
		return sb.toString();
	}

	static final String FALLBACK_PREFIX = "O assistente de IA não está disponível agora";

	/** Sem LLM: a orientacao vira um resumo deterministico do mesmo contexto. */
	static String fallback(List<CoreClient.Recomendacao> recomendacoes, List<MlClient.Passagem> passagens) {
		var sb = new StringBuilder(FALLBACK_PREFIX).append(". Estes são os próximos passos sugeridos pela plataforma");
		if (!passagens.isEmpty()) {
			sb.append(", com base no documento «").append(passagens.getFirst().documento()).append("»");
		}
		sb.append(": ");
		var partes = new ArrayList<String>();
		for (int i = 0; i < Math.min(3, recomendacoes.size()); i++) {
			var r = recomendacoes.get(i);
			partes.add(r.titulo() + " (" + r.motivo().toLowerCase() + ")");
		}
		if (partes.isEmpty()) {
			sb.append("explore o catálogo e abra os cursos que tiver interesse, para o recomendador aprender suas preferências.");
		} else {
			sb.append(String.join("; ", partes)).append('.');
		}
		return sb.toString();
	}
}
