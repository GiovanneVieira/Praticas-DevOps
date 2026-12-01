package com.example.gamificacao.grupo_7.matricula.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record ConcluirCursoRequestDTO(
        @NotNull(message = "A nota final não pode ser nula")
        @DecimalMin(value = "0.0", message = "A nota final deve ser no mínimo 0.0")
        @DecimalMax(value = "10.0", message = "A nota final deve ser no máximo 10.0")
        Double notaFinal,

        /** Opcional: avaliacao de 1 a 5 que o aluno da ao curso. */
        @Min(value = 1, message = "A avaliação deve ser no mínimo 1")
        @Max(value = 5, message = "A avaliação deve ser no máximo 5")
        Integer avaliacao
) {
}
