package com.example.gamificacao.grupo_7.recomendacao.service;

import com.example.gamificacao.grupo_7.recomendacao.CursoRecomendadoDTO;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Seam interna do modulo de recomendacao: de onde vem uma lista de cursos
 * recomendados. Ha duas implementacoes (o servico de ML e o ranking local por
 * rating), por isso o seam e real; quem chama so conhece a RecomendacaoService.
 */
public interface FonteDeRecomendacao {

    /**
     * Recomenda ate {@code limite} cursos, sem repetir os ids de {@code excluir}.
     * {@code interesse} (opcional) e um texto livre do aluno usado pelo RAG; fontes
     * que nao o suportam simplesmente o ignoram.
     *
     * @return lista possivelmente vazia quando a fonte nao pode responder
     *         (servico fora do ar, sem dados). Nunca lanca excecao.
     */
    List<CursoRecomendadoDTO> recomendar(UUID alunoId, int limite, Set<Long> excluir, String interesse);

    String nome();
}
