package com.example.gamificacao.grupo_7.recomendacao;

public record CursoRecomendadoDTO(
        Long cursoId,
        String titulo,
        String categoria,
        Double rating,
        String motivo,
        /** De onde veio: "documento" (RAG), "conteudo" ou "rating". */
        String origem
) {

    public CursoRecomendadoDTO {
        if (origem == null || origem.isBlank()){
            origem = "rating";
        }
    }
}
