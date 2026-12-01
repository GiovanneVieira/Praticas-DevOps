package com.example.gamificacao.grupo_7.eventos;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Outbox transacional (ADR-002). Garante que todo evento externo seja
 * registrado junto com a operacao de negocio que o produziu:
 *
 *  1. registrar(...) so funciona DENTRO da transacao do negocio (MANDATORY):
 *     se a operacao for desfeita, a linha da outbox tambem e;
 *  2. publicarPendentes() envia ao RabbitMQ as linhas ainda nao publicadas e
 *     so entao as marca. Broker fora do ar = a linha fica e e reenviada na
 *     proxima rodada (a cada segundo). Nenhum evento confirmado se perde.
 *
 * Entrega e "pelo menos uma vez": se o processo cair entre o envio e a
 * marcacao, a mensagem pode ser reenviada. Por isso os consumidores sao
 * idempotentes (sinais por (aluno, curso, tipo); treinamento por jobId).
 */
@Slf4j
@Service
public class OutboxService {

    static final int LOTE = 100;
    static final int RETENCAO_HORAS = 24;

    private final EventoOutboxRepository outbox;
    private final ObjectMapper json;
    /** Ausente quando o broker esta desligado (testes, dev sem RabbitMQ). */
    private final EventosExternosPublisher publicador;

    public OutboxService(
            EventoOutboxRepository outbox,
            ObjectMapper json,
            org.springframework.beans.factory.ObjectProvider<EventosExternosPublisher> publicador){
        this.outbox = outbox;
        this.json = json;
        this.publicador = publicador.getIfAvailable();
    }

    /** Grava o evento na outbox, na transacao do chamador. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void registrar(String routingKey, Map<String, Object> payload){
        var envelope = EventoExternoEnviado.of(routingKey, payload);
        this.outbox.save(EventoOutbox.builder()
                .id(envelope.eventId())
                .exchange(EventosRabbitConfig.EXCHANGE_CURSOS)
                .routingKey(routingKey)
                .payload(this.json.writeValueAsString(envelope))
                .criadoEm(LocalDateTime.now())
                .build());
    }

    /**
     * Publica um lote de eventos pendentes. Cada evento e enviado e marcado em
     * sua propria transacao curta: uma falha nao segura os demais.
     *
     * @return quantos eventos foram publicados nesta chamada
     */
    public int publicarPendentes(){
        int publicados = 0;
        for (var evento : this.outbox.pendentes(Limit.of(LOTE))){
            if (this.publicador == null){
                return 0;
            }
            try{
                this.publicador.publicar(evento.getExchange(), evento.getRoutingKey(), evento.getPayload());
                this.marcar(evento);
                publicados++;
            } catch (Exception ex){
                log.error("Evento {} nao publicado; ficara para a proxima rodada: {}", evento.getId(), ex.getMessage());
            }
        }
        if (publicados > 0){
            log.info("Outbox: {} eventos publicados no RabbitMQ", publicados);
        }
        return publicados;
    }

    @Transactional
    void marcar(EventoOutbox evento){
        this.outbox.findById(evento.getId()).ifPresent(e -> {
            e.marcarPublicado();
            this.outbox.save(e);
        });
    }

    /** Rodada agendada: publica o que estiver pendente. Roda so com o broker ligado. */
    @Scheduled(fixedDelayString = "${app.eventos.outbox.intervalo-ms:1000}", initialDelayString = "${app.eventos.outbox.intervalo-ms:1000}")
    public void rodada(){
        this.publicarPendentes();
    }

    /** Limpeza: eventos publicados ficam 24 h como comprovante e saem. */
    @Scheduled(fixedDelayString = "${app.eventos.outbox.limpeza-ms:3600000}", initialDelayString = "${app.eventos.outbox.limpeza-ms:3600000}")
    @Transactional
    public void limpar(){
        long removidos = this.outbox.deleteByPublicadoEmBefore(LocalDateTime.now().minusHours(RETENCAO_HORAS));
        if (removidos > 0){
            log.info("Outbox: {} eventos publicados ha mais de {}h removidos", removidos, RETENCAO_HORAS);
        }
    }

    public long pendentes(){
        return this.outbox.countByPublicadoEmIsNull();
    }
}
