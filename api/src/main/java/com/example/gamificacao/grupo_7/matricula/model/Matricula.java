package com.example.gamificacao.grupo_7.matricula.model;

import com.example.gamificacao.grupo_7.aluno.Aluno;
import com.example.gamificacao.grupo_7.catalogo.Curso;
import com.example.gamificacao.grupo_7.shared.CursoStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Matricula de um aluno em um curso do catalogo. O curso e compartilhado por
 * todos os alunos; o que e proprio desta matricula (status, nota final,
 * avaliacao e data de conclusao) mora aqui. Desistir remove a matricula, nunca
 * o curso.
 */
@Entity
@Table(name = "matriculas")
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class Matricula {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne
    @JoinColumn(name = "aluno_id", referencedColumnName = "id", nullable = false)
    private Aluno aluno;

    @ManyToOne
    @JoinColumn(name = "curso_id", referencedColumnName = "id", nullable = false)
    private Curso curso;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    @Builder.Default
    private CursoStatus status = CursoStatus.INICIADO;

    private Double notaFinal;

    /** Avaliacao de 1 a 5 dada pelo aluno ao concluir (sinal para o recomendador). */
    @Column(name = "avaliacao")
    private Integer avaliacao;

    @Column(name = "data_conclusao")
    private LocalDateTime dataConclusao;

    @CreationTimestamp
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;

    /**
     * TDD3 - regra de nota final derivada do cenario BDD da planilha:
     *
     *   Dado um aluno matriculado em um curso da grade
     *   Quando o aluno conclui o curso e obtem nota final igual ou inferior a 7,0
     *   Entao nenhum curso adicional deve ser liberado
     *   E o progresso para o plano Premium nao deve ser incrementado
     *
     * A nota exatamente igual a 7,0 reprova (os cenarios TDD1/TDD2 exigem nota
     * "superior a 7,0" para liberar recompensas). O status resultante alimenta a
     * PoliticaProgressao, que decide as recompensas de cada cenario.
     */
    public void conclui(Double notaFinal){
        this.notaFinal = notaFinal;
        this.status = notaFinal > 7 ? CursoStatus.CONCLUIDO : CursoStatus.REPROVADO;
        this.dataConclusao = LocalDateTime.now();
    }

    public void avalia(Integer nota){
        if (nota != null && (nota < 1 || nota > 5)){
            throw new IllegalArgumentException("A avaliacao deve estar entre 1 e 5");
        }
        this.avaliacao = nota;
    }

    public boolean estaEmAndamento(){
        return this.status == CursoStatus.INICIADO;
    }
}
