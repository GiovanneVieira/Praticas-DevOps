-- Desafio 2: baseline do schema do core (gerado a partir do mapeamento Hibernate).
-- A base de dev anterior ao Desafio 2 deve ser recriada: docker compose down -v
CREATE TABLE alunos (
    cursos_concluidos integer,
    moedas integer,
    created_at timestamp(6) without time zone NOT NULL,
    updated_at timestamp(6) without time zone NOT NULL,
    id uuid NOT NULL,
    email character varying(255) NOT NULL,
    name character varying(255) NOT NULL,
    password character varying(255) NOT NULL,
    papel character varying(255) NOT NULL,
    plano character varying(255) NOT NULL,
    ra character varying(255) NOT NULL,
    CONSTRAINT alunos_papel_check CHECK (((papel)::text = ANY ((ARRAY['ALUNO'::character varying, 'ADMIN'::character varying])::text[]))),
    CONSTRAINT alunos_plano_check CHECK (((plano)::text = ANY ((ARRAY['PREMIUM'::character varying, 'BASICO'::character varying])::text[])))
);
CREATE TABLE conquistas_concedidas (
    concedida_em timestamp(6) without time zone NOT NULL,
    aluno_id uuid NOT NULL,
    id uuid NOT NULL,
    conquista character varying(255) NOT NULL,
    CONSTRAINT conquistas_concedidas_conquista_check CHECK (((conquista)::text = ANY ((ARRAY['PRIMEIRA_CONCLUSAO'::character varying, 'ESTUDANTE_DEDICADO'::character varying, 'MARATONISTA'::character varying, 'COLECIONADOR'::character varying, 'MAGNATA'::character varying, 'ELITE'::character varying])::text[])))
);
CREATE TABLE cursos (
    rating double precision,
    id bigint NOT NULL,
    visualizacoes bigint,
    url character varying(1024),
    categoria character varying(255),
    duracao character varying(255),
    nivel character varying(255),
    skills text,
    sub_categoria character varying(255),
    titulo character varying(255) NOT NULL
);
CREATE TABLE event_publication (
    completion_attempts integer NOT NULL,
    completion_date timestamp(6) with time zone,
    last_resubmission_date timestamp(6) with time zone,
    publication_date timestamp(6) with time zone NOT NULL,
    id uuid NOT NULL,
    event_type character varying(255) NOT NULL,
    listener_id character varying(255) NOT NULL,
    serialized_event character varying(255) NOT NULL,
    status character varying(255),
    CONSTRAINT event_publication_status_check CHECK (((status)::text = ANY ((ARRAY['PUBLISHED'::character varying, 'PROCESSING'::character varying, 'COMPLETED'::character varying, 'FAILED'::character varying, 'RESUBMITTED'::character varying])::text[])))
);
CREATE TABLE matriculas (
    avaliacao integer,
    nota_final double precision,
    created_at timestamp(6) without time zone NOT NULL,
    curso_id bigint NOT NULL,
    data_conclusao timestamp(6) without time zone,
    updated_at timestamp(6) without time zone NOT NULL,
    aluno_id uuid NOT NULL,
    id uuid NOT NULL,
    status character varying(255) NOT NULL,
    CONSTRAINT matriculas_status_check CHECK (((status)::text = ANY ((ARRAY['INICIADO'::character varying, 'REPROVADO'::character varying, 'CONCLUIDO'::character varying])::text[])))
);
CREATE TABLE ranking_entries (
    cursos_concluidos integer,
    moedas integer,
    atualizado_em timestamp(6) without time zone NOT NULL,
    aluno_id uuid NOT NULL,
    id uuid NOT NULL,
    nome_aluno character varying(255) NOT NULL
);
CREATE TABLE treinamentos (
    concluido_em timestamp(6) without time zone,
    solicitado_em timestamp(6) without time zone NOT NULL,
    aluno_id uuid NOT NULL,
    id uuid NOT NULL,
    detalhe text,
    status character varying(255) NOT NULL,
    CONSTRAINT treinamentos_status_check CHECK (((status)::text = ANY ((ARRAY['QUEUED'::character varying, 'RUNNING'::character varying, 'DONE'::character varying, 'FAILED'::character varying])::text[])))
);
CREATE TABLE vouchers (
    valor_em_centavos double precision,
    created_at timestamp(6) without time zone NOT NULL,
    expires_at timestamp(6) without time zone,
    updated_at timestamp(6) without time zone NOT NULL,
    aluno_id uuid NOT NULL,
    id uuid NOT NULL,
    descricao character varying(255),
    nome character varying(255) NOT NULL,
    status character varying(255),
    CONSTRAINT vouchers_status_check CHECK (((status)::text = ANY ((ARRAY['VALIDO'::character varying, 'UTILIZADO'::character varying, 'EXPIRADO'::character varying])::text[])))
);
ALTER TABLE ONLY alunos
    ADD CONSTRAINT alunos_pkey PRIMARY KEY (id);
ALTER TABLE ONLY conquistas_concedidas
    ADD CONSTRAINT conquistas_concedidas_pkey PRIMARY KEY (id);
ALTER TABLE ONLY cursos
    ADD CONSTRAINT cursos_pkey PRIMARY KEY (id);
ALTER TABLE ONLY event_publication
    ADD CONSTRAINT event_publication_pkey PRIMARY KEY (id);
ALTER TABLE ONLY matriculas
    ADD CONSTRAINT matriculas_pkey PRIMARY KEY (id);
ALTER TABLE ONLY ranking_entries
    ADD CONSTRAINT ranking_entries_pkey PRIMARY KEY (id);
ALTER TABLE ONLY treinamentos
    ADD CONSTRAINT treinamentos_pkey PRIMARY KEY (id);
ALTER TABLE ONLY conquistas_concedidas
    ADD CONSTRAINT uk_conquista_aluno UNIQUE (aluno_id, conquista);
ALTER TABLE ONLY ranking_entries
    ADD CONSTRAINT uk_ranking_aluno UNIQUE (aluno_id);
ALTER TABLE ONLY vouchers
    ADD CONSTRAINT vouchers_pkey PRIMARY KEY (id);
CREATE INDEX idx_ranking_ordenacao ON ranking_entries USING btree (moedas DESC, cursos_concluidos DESC);
ALTER TABLE ONLY vouchers
    ADD CONSTRAINT fkh8o71pyd9ik67rqcsl7oj7kgt FOREIGN KEY (aluno_id) REFERENCES alunos(id);
ALTER TABLE ONLY matriculas
    ADD CONSTRAINT fkrwsrt4qf6q7fghkawume7g1ya FOREIGN KEY (aluno_id) REFERENCES alunos(id);
ALTER TABLE ONLY matriculas
    ADD CONSTRAINT fktgxnkauqy13npoi9q2t9n0ol5 FOREIGN KEY (curso_id) REFERENCES cursos(id);
