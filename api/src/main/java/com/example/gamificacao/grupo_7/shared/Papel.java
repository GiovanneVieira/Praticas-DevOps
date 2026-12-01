package com.example.gamificacao.grupo_7.shared;

/**
 * Papel do usuario (RBAC, RNF03). ALUNO acessa apenas os proprios dados;
 * ADMIN consulta qualquer aluno (listagem e recursos por id). O papel viaja
 * no JWT e vira authority ROLE_ALUNO / ROLE_ADMIN na validacao.
 */
public enum Papel {
    ALUNO,
    ADMIN;
}
