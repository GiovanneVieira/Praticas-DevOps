package com.example.gamificacao.grupo_7.recomendacao;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Solicitacao de treinamento do modelo de recomendacao feita por um aluno
 * (RF05). O andamento e o que o aluno acompanha; o status avanca conforme
 * o servico de ML publica eventos de progresso no RabbitMQ.
 *
 * A solicitacao fica registrada no core mesmo com o ML fora do ar: e o que
 * garante RNF02 (aceitar solicitacoes com o servico de ML indisponivel) -
 * elas ficam na fila do broker e sao processadas quando o ML volta.
 */
@Entity
@Table(name = "treinamentos")
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class Treinamento {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "aluno_id", nullable = false)
    private UUID alunoId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private TreinamentoStatus status;

    @Column(name = "detalhe", columnDefinition = "text")
    private String detalhe;

    @Column(name = "solicitado_em", nullable = false, updatable = false)
    private LocalDateTime solicitadoEm;

    @Column(name = "concluido_em")
    private LocalDateTime concluidoEm;

    public void atualizarStatus(TreinamentoStatus novoStatus, String detalhe){
        this.status = novoStatus;
        this.detalhe = detalhe;
        if (novoStatus.terminal()){
            this.concluidoEm = LocalDateTime.now();
        }
    }
}
