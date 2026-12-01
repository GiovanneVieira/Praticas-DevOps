-- Desafio 2 (ADR-002, revisao): outbox transacional. Cada evento externo e
-- gravado aqui na mesma transacao da operacao de negocio e publicado no
-- RabbitMQ pelo OutboxService; publicado_em NULL = ainda pendente.
CREATE TABLE eventos_outbox (
    id uuid NOT NULL,
    exchange character varying(255) NOT NULL,
    routing_key character varying(255) NOT NULL,
    payload text NOT NULL,
    criado_em timestamp(6) without time zone NOT NULL,
    publicado_em timestamp(6) without time zone,
    CONSTRAINT eventos_outbox_pkey PRIMARY KEY (id)
);

CREATE INDEX idx_eventos_outbox_pendentes ON eventos_outbox (publicado_em, criado_em);
