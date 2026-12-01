package com.example.gamificacao.grupo_7.catalogo.dto;

import java.util.List;

/** Janela do catalogo: nunca a lista inteira (8 mil cursos) numa resposta so. */
public record CursoPaginadoResponseDTO(
        List<CursoDTO> content,
        int numero,
        int tamanho,
        long totalElements,
        int totalPages
) {}
