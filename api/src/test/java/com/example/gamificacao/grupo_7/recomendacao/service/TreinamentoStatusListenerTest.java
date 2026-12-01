package com.example.gamificacao.grupo_7.recomendacao.service;

import com.example.gamificacao.grupo_7.recomendacao.TreinamentoStatus;
import com.example.gamificacao.grupo_7.shared.EventoExterno;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;
import java.util.UUID;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class TreinamentoStatusListenerTest {

    @Mock
    RecomendacaoService recomendacaoService;

    @InjectMocks
    TreinamentoStatusListener listener;

    @Test
    void statusValidoDeveAtualizarOTreinamento(){
        var jobId = UUID.randomUUID();

        this.listener.aoReceberStatus(new EventoExterno("treinamento.status",
                Map.of("jobId", jobId.toString(), "status", "DONE", "detalhe", "acuracia 0.9")));

        verify(this.recomendacaoService).registrarStatusTreinamento(jobId, TreinamentoStatus.DONE, "acuracia 0.9");
    }

    @Test
    void outroTipoDeEventoDeveSerIgnorado(){
        this.listener.aoReceberStatus(new EventoExterno("curso.concluido", Map.of("status", "DONE")));

        verifyNoInteractions(this.recomendacaoService);
    }

    @Test
    void mensagemInvalidaDeveSerDescartada(){
        this.listener.aoReceberStatus(new EventoExterno("treinamento.status",
                Map.of("jobId", "nao-e-uuid", "status", "DONE")));
        this.listener.aoReceberStatus(new EventoExterno("treinamento.status",
                Map.of("jobId", UUID.randomUUID().toString(), "status", "NAO_EXISTE")));
        this.listener.aoReceberStatus(new EventoExterno("treinamento.status", Map.of()));

        verifyNoInteractions(this.recomendacaoService);
    }
}
