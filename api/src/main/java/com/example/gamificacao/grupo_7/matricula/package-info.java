/**
 * Caso de uso de matricula/conclusao: publica CursoConcluidoEvent e concede recompensas (orquestracao).
 * Cursos bonus vem do modulo de recomendacao (Desafio 2).
 */
@org.springframework.modulith.ApplicationModule(allowedDependencies = { "shared", "aluno", "voucher", "progressao", "catalogo", "catalogo::cursos", "recomendacao", "recomendacao::recomendacoes" })
package com.example.gamificacao.grupo_7.matricula;
