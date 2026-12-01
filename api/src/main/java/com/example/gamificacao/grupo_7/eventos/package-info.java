/**
 * Desafio 2: segregacao do event management. Unico modulo que fala com o
 * RabbitMQ: traduz eventos de dominio internos em mensagens publicadas apos
 * o commit e reentrega mensagens recebidas do broker como EventoExterno.
 * Modulos de negocio publicam ApplicationEvents e nao sabem que existe broker.
 */
@org.springframework.modulith.ApplicationModule(allowedDependencies = { "shared", "matricula", "catalogo", "recomendacao" })
package com.example.gamificacao.grupo_7.eventos;
