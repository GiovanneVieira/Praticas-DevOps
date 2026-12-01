package com.example.gamificacao.grupo_7.catalogo.dto;

public record CursoDTO(
        Long id,
        String titulo,
        String categoria,
        String subCategoria,
        Double rating,
        Long visualizacoes,
        String skills,
        String nivel,
        String duracao,
        String url
) {}
