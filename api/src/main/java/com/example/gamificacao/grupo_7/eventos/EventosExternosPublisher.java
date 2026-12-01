package com.example.gamificacao.grupo_7.eventos;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;


/**
 * Publica eventos externos no exchange de cursos. Quem chama e o
 * OutboxService, a partir de linhas gravadas na mesma transacao da operacao
 * de negocio: nada e publicado para uma operacao desfeita, e nada confirmado
 * fica sem publicar.
 *
 * Falha de publicacao PROPAGA (AmqpException): o OutboxService deixa a linha
 * pendente e reenvia na rodada seguinte. O broker fora do ar nunca derruba
 * matricula, conclusao ou recomendacao (RNF02/RNF04) - o envio acontece em
 * segundo plano, fora da requisicao do usuario.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.eventos.rabbit.enabled", havingValue = "true")
public class EventosExternosPublisher {

    private final RabbitTemplate eventosRabbitTemplate;

    /** Envelope JSON ja serializado pela outbox; o formato e o mesmo de antes. */
    public void publicar(String exchange, String routingKey, String envelopeJson){
        var props = new org.springframework.amqp.core.MessageProperties();
        props.setContentType(org.springframework.amqp.core.MessageProperties.CONTENT_TYPE_JSON);
        this.eventosRabbitTemplate.send(exchange, routingKey, new org.springframework.amqp.core.Message(
                envelopeJson.getBytes(java.nio.charset.StandardCharsets.UTF_8), props));
    }
}
