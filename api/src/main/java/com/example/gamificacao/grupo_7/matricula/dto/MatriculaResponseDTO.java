package com.example.gamificacao.grupo_7.matricula.dto;

import com.example.gamificacao.grupo_7.shared.CursoStatus;

import java.util.UUID;

public record MatriculaResponseDTO(
        UUID id,
        Long cursoId,
        String titulo,
        String categoria,
        CursoStatus status,
        Double notaFinal,
        Integer avaliacao
) {
}
