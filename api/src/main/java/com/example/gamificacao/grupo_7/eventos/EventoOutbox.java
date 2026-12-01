package com.example.gamificacao.grupo_7.eventos;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Uma linha da outbox: um evento externo que AINDA tem de ser publicado no
 * RabbitMQ. Gravada na mesma transacao da operacao de negocio que a produziu,
 * entao ou ambos existem ou nenhum existe. O publicador envia e marca
 * {@code publicadoEm}; falha de publicacao deixa a linha para a proxima rodada.
 */
@Entity
@Table(name = "eventos_outbox")
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class EventoOutbox {

    @Id
    private UUID id;

    @Column(name = "exchange", nullable = false)
    private String exchange;

    @Column(name = "routing_key", nullable = false)
    private String routingKey;

    /** Envelope JSON pronto para envio (EventoExternoEnviado serializado). */
    @Column(name = "payload", nullable = false, columnDefinition = "text")
    private String payload;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private LocalDateTime criadoEm;

    @Column(name = "publicado_em")
    private LocalDateTime publicadoEm;

    public boolean pendente(){
        return this.publicadoEm == null;
    }

    public void marcarPublicado(){
        this.publicadoEm = LocalDateTime.now();
    }
}
