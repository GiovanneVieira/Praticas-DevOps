package com.example.gamificacao.grupo_7.catalogo;

import java.util.UUID;

/**
 * Evento de dominio: um aluno abriu os detalhes de um curso. E o sinal mais
 * fraco de interesse que o recomendador recebe (peso 1); matricular e concluir
 * pesam mais. Leva apenas identificadores, sem dados pessoais.
 */
public record CursoDetalhadoEvent(UUID alunoId, Long cursoId) {}
