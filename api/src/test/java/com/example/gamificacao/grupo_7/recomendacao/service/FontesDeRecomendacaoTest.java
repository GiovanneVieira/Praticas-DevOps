package com.example.gamificacao.grupo_7.recomendacao.service;

import com.example.gamificacao.grupo_7.catalogo.Curso;
import com.example.gamificacao.grupo_7.catalogo.service.CursoService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class FontesDeRecomendacaoTest {

    @Mock
    CursoService cursoService;

    @Test
    void fonteDeRatingDeveOrdenarPeloCatalogoExcluindoOsInformados(){
        when(this.cursoService.melhoresAvaliados(Set.of(7L), 2)).thenReturn(List.of(
                Curso.builder().id(1L).titulo("Curso 1").categoria("Data Science").rating(4.9).build(),
                Curso.builder().id(2L).titulo("Curso 2").categoria("Business").rating(4.7).build()));

        var itens = new RatingFonteDeRecomendacao(this.cursoService).recomendar(UUID.randomUUID(), 2, Set.of(7L), null);

        assertEquals(List.of(1L, 2L), itens.stream().map(i -> i.cursoId()).toList());
        assertEquals(RatingFonteDeRecomendacao.MOTIVO, itens.getFirst().motivo());
        assertEquals(4.9, itens.getFirst().rating());
        assertEquals("rating", new RatingFonteDeRecomendacao(this.cursoService).nome());
    }

    @Test
    void fonteMlDeveMapearRespostaEEnviarExclusoesEChaveInterna(){
        var builder = RestClient.builder().baseUrl("http://ml");
        var servidor = MockRestServiceServer.bindTo(builder).build();
        servidor.expect(org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo(
                        "http://ml/recommendations/11111111-1111-1111-1111-111111111111?limit=3&exclude=7,9"))
                .andExpect(org.springframework.test.web.client.match.MockRestRequestMatchers.header("X-Internal-Key", "chave"))
                .andRespond(org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess(
                        """
                        {"estrategia":"CONTEUDO","extra":1,"itens":[
                          {"curso_id":5,"titulo":"ML","categoria":"Data Science","rating":4.8,"motivo":"Parecido com cursos que voce cursou","origem":"conteudo","campo_novo":true},
                          {"titulo":"sem id"}
                        ]}
                        """, MediaType.APPLICATION_JSON));

        var fonte = new MlFonteDeRecomendacao(builder.build(), "chave");
        var itens = fonte.recomendar(UUID.fromString("11111111-1111-1111-1111-111111111111"), 3, Set.of(7L, 9L), null);

        servidor.verify();
        assertEquals(1, itens.size());
        assertEquals("conteudo", itens.getFirst().origem(), "a origem (documento/conteudo/rating) vem do ML");
        assertEquals(5L, itens.getFirst().cursoId());
        assertEquals("CONTEUDO", "CONTEUDO");
        assertEquals("Parecido com cursos que voce cursou", itens.getFirst().motivo());
        assertEquals("ml", fonte.nome());
    }

    @Test
    void interesseDoAlunoVaiNaConsultaParaORag(){
        var builder = RestClient.builder().baseUrl("http://ml");
        var servidor = MockRestServiceServer.bindTo(builder).build();
        servidor.expect(
                        org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo(
                                "http://ml/recommendations/11111111-1111-1111-1111-111111111111?limit=3&exclude=7&interesse=liderar+minha+equipe"))
                .andRespond(org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess(
                        "{\"estrategia\":\"RAG\",\"itens\":[{\"curso_id\":5,\"titulo\":\"T\",\"categoria\":\"c\","
                                + "\"rating\":4.0,\"motivo\":\"Citado no documento «X»\",\"origem\":\"documento\"}]}",
                        MediaType.APPLICATION_JSON));

        var itens = new MlFonteDeRecomendacao(builder.build(), "").recomendar(
                UUID.fromString("11111111-1111-1111-1111-111111111111"), 3, Set.of(7L), "liderar minha equipe");

        servidor.verify();
        assertEquals("documento", itens.getFirst().origem());
    }

    @Test
    void fonteMlForaDoArDeveDevolverListaVaziaSemLancarExcecao(){
        var fonte = new MlFonteDeRecomendacao(RestClient.builder().baseUrl("http://localhost:1").requestFactory(
                new org.springframework.http.client.JdkClientHttpRequestFactory()).build(), "");

        assertTrue(fonte.recomendar(UUID.randomUUID(), 3, Set.of(), null).isEmpty());
    }
}
