package com.example.gamificacao.grupo_7.recomendacao.service;

import com.example.gamificacao.grupo_7.catalogo.Curso;
import com.example.gamificacao.grupo_7.catalogo.service.CursoService;
import com.example.gamificacao.grupo_7.recomendacao.CursoRecomendadoDTO;
import com.example.gamificacao.grupo_7.recomendacao.Treinamento;
import com.example.gamificacao.grupo_7.recomendacao.TreinamentoSolicitadoEvent;
import com.example.gamificacao.grupo_7.recomendacao.TreinamentoStatus;
import com.example.gamificacao.grupo_7.recomendacao.repository.TreinamentoRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class RecomendacaoServiceTest {

    @Mock
    FonteDeRecomendacao ml;
    @Mock
    FonteDeRecomendacao rating;
    @Mock
    CursoService cursoService;
    @Mock
    TreinamentoRepository treinamentoRepository;
    @Mock
    ApplicationEventPublisher eventPublisher;

    private RecomendacaoService servico(){
        return new RecomendacaoService(List.of(this.ml, this.rating), this.cursoService, this.treinamentoRepository, this.eventPublisher);
    }

    private Curso curso(long id){
        return Curso.builder().id(id).titulo("Curso " + id).categoria("Tech").rating(4.5).build();
    }

    @Test
    void deveUsarAMlQuandoElaRespondeEHidratarNoCatalogo(){
        when(this.ml.recomendar(any(), eq(2), anySet(), isNull())).thenReturn(List.of(
                new CursoRecomendadoDTO(1L, "do ml", "x", 1.0, "Parecido com cursos que voce cursou", "rating"),
                new CursoRecomendadoDTO(999L, "id inexistente", "x", 1.0, "motivo", "rating")));
        when(this.cursoService.buscarPorIds(List.of(1L, 999L))).thenReturn(Map.of(1L, this.curso(1)));

        var resultado = this.servico().recomendarPara(UUID.randomUUID(), 2, Set.of(), null);

        assertEquals(1, resultado.size());
        assertEquals("Curso 1", resultado.getFirst().titulo(), "titulo e categoria vem do catalogo do core");
        assertEquals(4.5, resultado.getFirst().rating());
        assertEquals("Parecido com cursos que voce cursou", resultado.getFirst().motivo());
        verifyNoInteractions(this.rating);
    }

    @Test
    void mlForaDoArDeveCairNoRankingPorRating(){
        when(this.ml.recomendar(any(), anyInt(), anySet(), any())).thenReturn(List.of());
        when(this.rating.recomendar(any(), eq(3), anySet(), isNull())).thenReturn(List.of(
                new CursoRecomendadoDTO(2L, "x", "x", 1.0, RatingFonteDeRecomendacao.MOTIVO, "rating")));
        when(this.cursoService.buscarPorIds(List.of(2L))).thenReturn(Map.of(2L, this.curso(2)));

        var resultado = this.servico().recomendarPara(UUID.randomUUID(), 3, Set.of(), null);

        assertEquals(2L, resultado.getFirst().cursoId());
        assertEquals(RatingFonteDeRecomendacao.MOTIVO, resultado.getFirst().motivo());
    }

    @Test
    void cursosExcluidosEDuplicadosDevemSairDoResultado(){
        when(this.ml.recomendar(any(), eq(4), anySet(), isNull())).thenReturn(List.of(
                new CursoRecomendadoDTO(1L, "a", "x", 1.0, "m", "rating"),
                new CursoRecomendadoDTO(1L, "a", "x", 1.0, "m", "rating"),
                new CursoRecomendadoDTO(7L, "ja matriculado", "x", 1.0, "m", "rating")));
        when(this.cursoService.buscarPorIds(any())).thenReturn(Map.of(1L, this.curso(1), 7L, this.curso(7)));

        var resultado = this.servico().recomendarPara(UUID.randomUUID(), 4, Set.of(7L), null);

        assertEquals(List.of(1L), resultado.stream().map(CursoRecomendadoDTO::cursoId).toList());
    }

    @Test
    void limiteZeroNaoConsultaFontes(){
        assertTrue(this.servico().recomendarPara(UUID.randomUUID(), 0, Set.of(), null).isEmpty());
        verifyNoInteractions(this.ml, this.rating, this.cursoService);
    }

    @Test
    void solicitarTreinamentoDeveRegistrarQueuedEPublicarOComando(){
        when(this.treinamentoRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        var alunoId = UUID.randomUUID();

        var dto = this.servico().solicitarTreinamento(alunoId);

        assertEquals(TreinamentoStatus.QUEUED, dto.status());
        assertNotNull(dto.jobId());
        var evento = ArgumentCaptor.forClass(TreinamentoSolicitadoEvent.class);
        verify(this.eventPublisher).publishEvent(evento.capture());
        assertEquals(dto.jobId(), evento.getValue().jobId());
        assertEquals(alunoId, evento.getValue().alunoId());
    }

    @Test
    void statusDoMlDeveAtualizarTreinamentoEmAndamento(){
        var treinamento = Treinamento.builder().id(UUID.randomUUID()).status(TreinamentoStatus.QUEUED)
                .solicitadoEm(LocalDateTime.now()).build();
        when(this.treinamentoRepository.findById(treinamento.getId())).thenReturn(Optional.of(treinamento));

        this.servico().registrarStatusTreinamento(treinamento.getId(), TreinamentoStatus.RUNNING, "ajustando vetores");

        assertEquals(TreinamentoStatus.RUNNING, treinamento.getStatus());
        assertEquals("ajustando vetores", treinamento.getDetalhe());
        assertNull(treinamento.getConcluidoEm());
    }

    @Test
    void treinamentoEncerradoNaoVoltaAtras(){
        var done = Treinamento.builder().id(UUID.randomUUID()).status(TreinamentoStatus.DONE).concluidoEm(LocalDateTime.now()).build();
        when(this.treinamentoRepository.findById(done.getId())).thenReturn(Optional.of(done));

        this.servico().registrarStatusTreinamento(done.getId(), TreinamentoStatus.RUNNING, null);

        assertEquals(TreinamentoStatus.DONE, done.getStatus());
    }

    @Test
    void jobDesconhecidoEIgnorado(){
        var jobId = UUID.randomUUID();
        when(this.treinamentoRepository.findById(jobId)).thenReturn(Optional.empty());

        assertDoesNotThrow(() -> this.servico().registrarStatusTreinamento(jobId, TreinamentoStatus.FAILED, "x"));
    }

    @Test
    void statusFinalMarcaADataDeConclusao(){
        var t = Treinamento.builder().id(UUID.randomUUID()).status(TreinamentoStatus.RUNNING).solicitadoEm(LocalDateTime.now()).build();
        when(this.treinamentoRepository.findById(t.getId())).thenReturn(Optional.of(t));

        this.servico().registrarStatusTreinamento(t.getId(), TreinamentoStatus.FAILED, "sem memoria");

        assertEquals(TreinamentoStatus.FAILED, t.getStatus());
        assertNotNull(t.getConcluidoEm());
    }
}
