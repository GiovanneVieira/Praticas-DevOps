package com.example.gamificacao.grupo_7.matricula.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record MatriculaRequestDTO(
        @NotNull(message = "O curso deve ser informado")
        @PositiveOrZero(message = "O curso deve ser informado")
        Long cursoId
) {
}
