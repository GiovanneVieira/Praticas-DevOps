/**
 * Desafio 2 (RF02/RF05): recomendacao de cursos e solicitacoes de treinamento.
 * Modulo profundo: esconde o cliente do servico de ML, o fallback por rating
 * e a persistencia do status dos treinamentos.
 */
@org.springframework.modulith.ApplicationModule(allowedDependencies = { "shared", "catalogo", "catalogo::cursos" })
package com.example.gamificacao.grupo_7.recomendacao;
