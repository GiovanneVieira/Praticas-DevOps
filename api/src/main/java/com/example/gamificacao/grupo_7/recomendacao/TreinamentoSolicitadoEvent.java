package com.example.gamificacao.grupo_7.recomendacao;

import java.util.UUID;

/**
 * Evento de dominio: o aluno pediu um treinamento do modelo. Segue para a
 * fila ml.treinamento via modulo de eventos; o jobId e definido aqui para
 * que o core e o servico de ML falem do mesmo trabalho.
 */
public record TreinamentoSolicitadoEvent(UUID jobId, UUID alunoId) {}
