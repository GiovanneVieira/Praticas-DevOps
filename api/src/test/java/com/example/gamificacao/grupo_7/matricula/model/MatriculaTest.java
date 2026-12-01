package com.example.gamificacao.grupo_7.matricula.model;

import com.example.gamificacao.grupo_7.shared.CursoStatus;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * TDD3 - teste de unidade da transicao de estado que sustenta o cenario:
 *
 *   Quando o aluno conclui o curso
 *   E obtem nota final igual ou inferior a 7,0
 *   Entao nenhum curso adicional deve ser liberado
 *   E o progresso para o plano Premium nao deve ser incrementado
 *
 * A reprovacao (status REPROVADO) e o que impede a liberacao de bonus na
 * PoliticaProgressao. A nota exatamente igual a 7,0 reprova porque os cenarios
 * TDD1/TDD2 exigem nota "superior a 7,0". Desde o Desafio 2 o estado e da
 * Matricula: o curso do catalogo e compartilhado e nao muda por aluno.
 */
public class MatriculaTest {

    private Matricula buildMatricula(){
        return Matricula.builder().status(CursoStatus.INICIADO).build();
    }

    @Test
    void matriculaComNotaSuperiorASeteDeveFicarConcluida(){
        var matricula = this.buildMatricula();

        matricula.conclui(7.1);

        assertEquals(CursoStatus.CONCLUIDO, matricula.getStatus());
        assertEquals(7.1, matricula.getNotaFinal());
    }

    @Test
    void matriculaComNotaIgualASeteDeveFicarReprovada(){
        var matricula = this.buildMatricula();

        matricula.conclui(7.0);

        assertEquals(CursoStatus.REPROVADO, matricula.getStatus());
    }

    @Test
    void matriculaComNotaInferiorASeteDeveFicarReprovada(){
        var matricula = this.buildMatricula();

        matricula.conclui(6.5);

        assertEquals(CursoStatus.REPROVADO, matricula.getStatus());
    }

    @Test
    void avaliacaoDeveEstarEntreUmECinco(){
        var matricula = this.buildMatricula();

        matricula.avalia(5);
        assertEquals(5, matricula.getAvaliacao());
        assertThrows(IllegalArgumentException.class, () -> matricula.avalia(0));
        assertThrows(IllegalArgumentException.class, () -> matricula.avalia(6));
    }
}
