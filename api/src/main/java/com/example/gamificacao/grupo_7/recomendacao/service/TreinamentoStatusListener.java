package com.example.gamificacao.grupo_7.recomendacao.service;

import com.example.gamificacao.grupo_7.recomendacao.TreinamentoStatus;
import com.example.gamificacao.grupo_7.shared.EventoExterno;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Traduz o evento de progresso vindo do broker em uma atualizacao de status
 * do treinamento. Payload esperado: {"jobId": "...", "status": "DONE",
 * "detalhe": "..."}. Mensagens invalidas sao descartadas com aviso (nunca
 * reprocessadas em loop).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TreinamentoStatusListener {

    static final String TIPO = "treinamento.status";

    private final RecomendacaoService recomendacaoService;

    @EventListener
    public void aoReceberStatus(EventoExterno evento){
        if (!TIPO.equals(evento.tipo())){
            return;
        }
        var dados = evento.dados();
        try{
            var jobId = UUID.fromString(String.valueOf(dados.get("jobId")));
            var status = TreinamentoStatus.valueOf(String.valueOf(dados.get("status")));
            var detalhe = dados.get("detalhe") == null ? null : String.valueOf(dados.get("detalhe"));
            this.recomendacaoService.registrarStatusTreinamento(jobId, status, detalhe);
        } catch (IllegalArgumentException | NullPointerException ex){
            log.warn("Evento de status de treinamento invalido descartado: {}", evento);
        }
    }
}
