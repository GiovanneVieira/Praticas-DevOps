package com.example.gamificacao.grupo_7.eventos;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Envelope de toda mensagem publicada no RabbitMQ. Contrato com o servico de
 * ML: o tipo e a routing key, e o payload traz apenas identificadores (nunca
 * nome, e-mail ou outros dados pessoais - RNF03).
 */
public record EventoExternoEnviado(
        UUID eventId,
        String eventType,
        Instant timestamp,
        Map<String, Object> payload
) {
    public static EventoExternoEnviado of(String tipo, Map<String, Object> payload){
        return new EventoExternoEnviado(UUID.randomUUID(), tipo, Instant.now(), payload);
    }
}
