package com.example.gamificacao.grupo_7.matricula;

import java.util.UUID;

/** Evento de dominio: o aluno se matriculou em um curso do catalogo. */
public record MatriculaCriadaEvent(UUID alunoId, Long cursoId) {}
