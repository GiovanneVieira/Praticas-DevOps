package com.example.gamificacao.grupo_7.recomendacao.service;

import com.example.gamificacao.grupo_7.catalogo.Curso;
import com.example.gamificacao.grupo_7.catalogo.service.CursoService;
import com.example.gamificacao.grupo_7.recomendacao.CursoRecomendadoDTO;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Fallback local: recomenda pelos cursos mais bem avaliados do catalogo
 * (rating, desempate por visualizacoes). E a mesma estrategia de cold start
 * do servico de ML, calculada no core, e mantem a recomendacao (e a regra
 * "concluiu, ganhou 3 cursos") funcionando com o ML fora do ar.
 */
@Component
@Order(20)
@RequiredArgsConstructor
public class RatingFonteDeRecomendacao implements FonteDeRecomendacao {

    public static final String MOTIVO = "Entre os cursos mais bem avaliados da plataforma";

    private final CursoService cursoService;

    @Override
    public List<CursoRecomendadoDTO> recomendar(UUID alunoId, int limite, Set<Long> excluir, String interesse){
        return this.cursoService.melhoresAvaliados(excluir, limite)
                .stream()
                .map(curso -> toDTO(curso, MOTIVO))
                .toList();
    }

    @Override
    public String nome(){
        return "rating";
    }

    static CursoRecomendadoDTO toDTO(Curso curso, String motivo){
        return new CursoRecomendadoDTO(
                curso.getId(), curso.getTitulo(), curso.getCategoria(), curso.getRating(), motivo, "rating");
    }
}
