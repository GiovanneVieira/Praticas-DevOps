package com.example.gamificacao.grupo_7.eventos;

import com.example.gamificacao.grupo_7.catalogo.CursoDetalhadoEvent;
import com.example.gamificacao.grupo_7.matricula.AvaliacaoRegistradaEvent;
import com.example.gamificacao.grupo_7.matricula.CursoConcluidoEvent;
import com.example.gamificacao.grupo_7.matricula.MatriculaCriadaEvent;
import com.example.gamificacao.grupo_7.recomendacao.TreinamentoSolicitadoEvent;
import com.example.gamificacao.grupo_7.shared.Plano;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Cada evento de dominio vira UMA linha na outbox, com routing key e payload proprios. */
@ExtendWith(MockitoExtension.class)
public class EventosDeNegocioListenerTest {

    @Mock
    OutboxService outbox;

    @InjectMocks
    EventosDeNegocioListener listener;

    @Test
    void cadaEventoDeDominioDeveVirarUmaLinhaDaOutbox(){
        var aluno = UUID.randomUUID();

        this.listener.aoMatricular(new MatriculaCriadaEvent(aluno, 10L));
        this.listener.aoDetalharCurso(new CursoDetalhadoEvent(aluno, 20L));
        this.listener.aoConcluirCurso(new CursoConcluidoEvent(aluno, "Aluno", 3, 12, Plano.PREMIUM, 30L));
        this.listener.aoRegistrarAvaliacao(new AvaliacaoRegistradaEvent(aluno, 30L, 5));
        this.listener.aoSolicitarTreinamento(new TreinamentoSolicitadoEvent(UUID.randomUUID(), aluno));

        var tipos = ArgumentCaptor.forClass(String.class);
        var payloads = ArgumentCaptor.forClass(Map.class);
        verify(this.outbox, times(5)).registrar(tipos.capture(), payloads.capture());
        assertEquals(List.of("matricula.criada", "curso.detalhado", "curso.concluido", "avaliacao.registrada",
                "treinamento.solicitado"), tipos.getAllValues());

        var matricula = payloads.getAllValues().get(0);
        assertEquals(aluno.toString(), matricula.get("alunoId"));
        assertEquals(10L, matricula.get("cursoId"));
        assertNull(matricula.get("avaliacao"), "payload traz so identificadores");
        assertEquals(5, payloads.getAllValues().get(3).get("avaliacao"));
        assertEquals(aluno.toString(), payloads.getAllValues().get(4).get("alunoId"));
        assertNotNull(payloads.getAllValues().get(4).get("jobId"));
    }
}
