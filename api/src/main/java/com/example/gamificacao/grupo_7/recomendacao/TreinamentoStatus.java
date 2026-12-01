package com.example.gamificacao.grupo_7.recomendacao;

public enum TreinamentoStatus {
    QUEUED,
    RUNNING,
    DONE,
    FAILED;

    public boolean terminal(){
        return this == DONE || this == FAILED;
    }
}
