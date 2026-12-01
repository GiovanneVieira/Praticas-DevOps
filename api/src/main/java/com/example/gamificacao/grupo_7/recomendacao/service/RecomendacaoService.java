package com.example.gamificacao.grupo_7.recomendacao.service;

import com.example.gamificacao.grupo_7.catalogo.service.CursoService;
import com.example.gamificacao.grupo_7.recomendacao.CursoRecomendadoDTO;
import com.example.gamificacao.grupo_7.recomendacao.Treinamento;
import com.example.gamificacao.grupo_7.recomendacao.TreinamentoDTO;
import com.example.gamificacao.grupo_7.recomendacao.TreinamentoSolicitadoEvent;
import com.example.gamificacao.grupo_7.recomendacao.TreinamentoStatus;
import com.example.gamificacao.grupo_7.recomendacao.repository.TreinamentoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Modulo de recomendacao (Desafio 2). Tres coisas por tras de uma interface
 * pequena:
 *
 *  - recomendarPara: pergunta ao servico de ML e, se ele nao responder, cai
 *    no ranking local por rating. Os ids retornados sao sempre hidratados no
 *    catalogo do core, que segue sendo a fonte da verdade dos cursos;
 *  - solicitarTreinamento: registra a solicitacao (QUEUED) e publica o
 *    comando para a fila do ML - funciona mesmo com o ML fora do ar;
 *  - registrarStatusTreinamento: recebe o progresso publicado pelo ML e
 *    atualiza o que o aluno acompanha (RF05).
 */
@Service
@RequiredArgsConstructor
public class RecomendacaoService {

    private final List<FonteDeRecomendacao> fontes;
    private final CursoService cursoService;
    private final TreinamentoRepository treinamentoRepository;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * Recomenda ate {@code limite} cursos que nao estejam em {@code excluir}.
     * Consulta as fontes em ordem (ML primeiro, rating como fallback) e
     * devolve a primeira resposta nao vazia, hidratada no catalogo.
     */
    public List<CursoRecomendadoDTO> recomendarPara(UUID alunoId, int limite, Set<Long> excluir, String interesse){
        if (limite <= 0){
            return List.of();
        }
        var busca = interesse == null ? null : interesse.trim();
        for (var fonte : this.fontes){
            var itens = fonte.recomendar(alunoId, limite, excluir, busca);
            if (itens.isEmpty()){
                continue;
            }
            var hidratados = this.hidratar(itens, excluir);
            if (!hidratados.isEmpty()){
                return hidratados;
            }
        }
        return List.of();
    }

    /** Resolve cada id no catalogo, preservando a ordem e o motivo da fonte. */
    private List<CursoRecomendadoDTO> hidratar(List<CursoRecomendadoDTO> itens, Set<Long> excluir){
        var cursos = this.cursoService.buscarPorIds(itens.stream().map(CursoRecomendadoDTO::cursoId).toList());
        return itens.stream()
                .filter(item -> excluir == null || !excluir.contains(item.cursoId()))
                .map(item -> {
                    var curso = cursos.get(item.cursoId());
                    return curso == null ? null : new CursoRecomendadoDTO(
                            curso.getId(), curso.getTitulo(), curso.getCategoria(), curso.getRating(), item.motivo(),
                            item.origem());
                })
                .filter(Objects::nonNull)
                .distinct()
                .toList();
    }

    @Transactional
    public TreinamentoDTO solicitarTreinamento(UUID alunoId){
        var treinamento = Treinamento.builder()
                .id(UUID.randomUUID())
                .alunoId(alunoId)
                .status(TreinamentoStatus.QUEUED)
                .solicitadoEm(java.time.LocalDateTime.now())
                .build();
        var salvo = this.treinamentoRepository.save(treinamento);
        this.eventPublisher.publishEvent(new TreinamentoSolicitadoEvent(salvo.getId(), alunoId));
        return toDTO(salvo);
    }

    public List<TreinamentoDTO> listarTreinamentos(UUID alunoId){
        return this.treinamentoRepository.findAllByAlunoIdOrderBySolicitadoEmDesc(alunoId).stream()
                .map(RecomendacaoService::toDTO)
                .toList();
    }

    /**
     * Progresso publicado pelo servico de ML. Solicitacoes ja encerradas nao
     * voltam atras (um RUNNING atrasado nao reabre um DONE) e job desconhecido
     * e ignorado: quem publica e o ML, nao o usuario.
     */
    @Transactional
    public void registrarStatusTreinamento(UUID jobId, TreinamentoStatus status, String detalhe){
        this.treinamentoRepository.findById(jobId).ifPresent(treinamento -> {
            if (treinamento.getStatus().terminal()){
                return;
            }
            treinamento.atualizarStatus(status, detalhe);
        });
    }

    private static TreinamentoDTO toDTO(Treinamento treinamento){
        return new TreinamentoDTO(
                treinamento.getId(),
                treinamento.getStatus(),
                treinamento.getSolicitadoEm(),
                treinamento.getConcluidoEm(),
                treinamento.getDetalhe()
        );
    }
}
