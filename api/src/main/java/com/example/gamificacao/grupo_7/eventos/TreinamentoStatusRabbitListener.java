package com.example.gamificacao.grupo_7.eventos;

import com.example.gamificacao.grupo_7.shared.EventoExterno;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Entrada do broker: recebe o progresso do treinamento publicado pelo ML e
 * reentrega internamente como EventoExterno (in-process), para que o modulo
 * de recomendacao atualize o status sem conhecer RabbitMQ.
 *
 * Erro de processamento propaga: com default-requeue-rejected=false a
 * mensagem vai para ml.treinamento.status.dlq em vez de voltar em loop.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.eventos.rabbit.enabled", havingValue = "true")
public class TreinamentoStatusRabbitListener {

    private final ApplicationEventPublisher eventPublisher;

    @RabbitListener(queues = EventosRabbitConfig.FILA_STATUS)
    public void aoReceberStatus(Map<String, Object> mensagem){
        log.info("Status de treinamento recebido: {}", mensagem);
        this.eventPublisher.publishEvent(new EventoExterno(EventosRabbitConfig.TIPO_TREINAMENTO_STATUS, mensagem));
    }
}
