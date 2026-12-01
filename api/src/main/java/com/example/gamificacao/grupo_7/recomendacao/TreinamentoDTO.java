package com.example.gamificacao.grupo_7.recomendacao;

import java.time.LocalDateTime;
import java.util.UUID;

public record TreinamentoDTO(
        UUID jobId,
        TreinamentoStatus status,
        LocalDateTime solicitadoEm,
        LocalDateTime concluidoEm,
        String detalhe
) {}
