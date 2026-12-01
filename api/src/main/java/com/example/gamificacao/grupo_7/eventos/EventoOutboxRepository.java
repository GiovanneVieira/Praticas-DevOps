package com.example.gamificacao.grupo_7.eventos;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.UUID;import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface EventoOutboxRepository extends JpaRepository<EventoOutbox, UUID> {

    /**
     * Eventos ainda nao publicados, mais antigos primeiro. Entrega e pelo
     * menos uma vez, entao duas instancias publicando o mesmo evento nao e
     * erro (os consumidores sao idempotentes).
     */
    @Query("select o from EventoOutbox o where o.publicadoEm is null order by o.criadoEm, o.id")
    List<EventoOutbox> pendentes(Limit limit);

    long countByPublicadoEmIsNull();

    long deleteByPublicadoEmBefore(LocalDateTime limite);
}
