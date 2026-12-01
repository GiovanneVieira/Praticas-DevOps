-- ============================================================================
-- Seed de carga (Desafio 1 e Desafio 2 — recomendacoes)
-- Gera 10.000 alunos com distribuicao enviesada (maioria com pouco progresso,
-- cauda com maratonistas/premium), espelhando as regras de negocio da AC1:
--   - moedas = 3 a cada 12 cursos concluidos (PoliticaProgressaoPadrao)
--   - plano PREMIUM a partir de 12 cursos concluidos
-- IDs deterministicos (0000a000-0000-4000-8000-<seq em 12 digitos>) para que
-- os scripts k6 enderecem alunos pelo indice sem consulta previa.
-- OBS: password e hash BCrypt REAL de '123456' (custo 10) — o cenario login
-- exercita a verificacao criptografica de verdade (~100ms CPU por tentativa).
-- ============================================================================

-- Idempotente: re-execucoes (accidentais ou manuais) recomecam do zero.
-- O catalogo (cursos, 8.092 linhas da migracao V2) NAO e tocado: ele e a
-- base das recomendacoes e das matriculas por cursoId.
TRUNCATE alunos, matriculas, vouchers, ranking_entries, conquistas_concedidas, event_publication, treinamentos, eventos_outbox;

SELECT setseed(0.42);

WITH progresso AS (
    SELECT
        s,
        floor(power(random(), 2) * 40)::int AS cursos
    FROM generate_series(1, 10000) AS s
)
INSERT INTO alunos (id, name, email, password, ra, papel, plano, moedas, cursos_concluidos, created_at, updated_at)
SELECT
    ('0000a000-0000-4000-8000-' || lpad(s::text, 12, '0'))::uuid,
    'Aluno Carga ' || s::text,
    'aluno.carga.' || s::text || '@gamificacao.local',
    '$2a$10$KY4SCjhUGuVfmi5OKg2pr.9OQJZQCGB8sU168iznPkROi649Ndi9K',
    lpad(s::text, 6, '0'),
    'ALUNO',
    CASE WHEN cursos >= 12 THEN 'PREMIUM' ELSE 'BASICO' END,
    3 * (cursos / 12),
    cursos,
    now() - (s % 365) * interval '1 day',
    now()
FROM progresso;

-- Administrador de carga (RBAC): o TRUNCATE acima remove o administrador que
-- a API cria na subida, entao o seed recreia um com credenciais proprias.
-- Hash BCrypt (custo 10) de 'carga-admin-123' — as mesmas credenciais vao para
-- o k6 (ADMIN_EMAIL / ADMIN_PASSWORD no compose) no cenario alunos-page.
INSERT INTO alunos (id, name, email, password, ra, papel, plano, moedas, cursos_concluidos, created_at, updated_at)
VALUES (
    'a0000000-0000-4000-8000-000000000001',
    'Administrador de Carga',
    'admin.carga@gamificacao.local',
    '$2a$10$5tNfyd5U01PfpGg9chuCUee6Xz9EhB0crMAiESIVQdRlg6PzuDhDe',
    '000000',
    'ADMIN',
    'BASICO',
    0,
    0,
    now(),
    now()
);

-- Read model do ranking: apenas alunos que concluíram ao menos 1 curso
-- (mesma semantica do listener: entra no ranking quem tem evento de conclusao).
INSERT INTO ranking_entries (id, aluno_id, nome_aluno, moedas, cursos_concluidos, atualizado_em)
SELECT gen_random_uuid(), id, name, moedas, cursos_concluidos, now()
FROM alunos
WHERE cursos_concluidos > 0;

ANALYZE alunos;
ANALYZE ranking_entries;
