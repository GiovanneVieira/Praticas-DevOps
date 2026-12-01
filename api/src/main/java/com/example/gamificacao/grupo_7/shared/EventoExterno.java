package com.example.gamificacao.grupo_7.shared;

import java.util.Map;

/**
 * Mensagem que chegou do broker (RabbitMQ) e foi reentregue internamente
 * pelo modulo de eventos. O tipo e a routing key do mensaje; os dados sao o
 * payload JSON original. Vive em shared para que o modulo de eventos nao
 * precise depender dos modulos que consomem mensagens (evita ciclo).
 */
public record EventoExterno(String tipo, Map<String, Object> dados) {}
