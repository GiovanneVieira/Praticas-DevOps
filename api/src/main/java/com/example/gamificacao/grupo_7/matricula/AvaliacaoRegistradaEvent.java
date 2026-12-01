package com.example.gamificacao.grupo_7.matricula;

import java.util.UUID;

/** Evento de dominio: o aluno avaliou um curso de 1 a 5 ao conclui-lo. */
public record AvaliacaoRegistradaEvent(UUID alunoId, Long cursoId, int avaliacao) {}
