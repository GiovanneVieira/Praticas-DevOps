# Teste de Carga — Runbook

Cobertura de carga por módulo para o Desafio 1 (B1). Suíte única k6 (TypeScript, `ramping-arrival-rate`) contra a arquitetura declarada na API (Modulith + VT + pool 50). Orquestrado pelo wrapper; topologia no perfil `loadtest` do `docker-compose.yaml`.

## Rodar

```bash
cd tools/loadtest && ./run-loadtest.sh
```

~15 min no total: build+boot (~2min) → verificação de VT (jcmd) → seed 10k alunos → suíte (~8min30: 5 cenários × 75s por taxa-alvo + `recomendacoes` a 300 VUs) → coleta + resumo.

**Durante a campanha**:
- Dashboard estável: **http://localhost:5665** (cada cenário com rótulo e timeline)
- Terminal: `[loadtest] >>> CENARIO CORRENTE: <nome>` a cada troca + barras de progresso do k6
- JFR de pinning gravado na JVM da aplicação (`pinning-eventos.txt` na coleta)

**Resultado** em `docs/arquitetura/evidencias/desafio1/final/`:
- `suite/dashboard.html` — relatório interativo (abre no navegador)
- `suite/metricas-por-cenario.json` + `resumo.json` — números que sustentam o registro arquitetural
- `vt-verificacao.txt`, `pinning-eventos.txt`, `ambiente.txt`

## Cuidados antes de rodar

| Cuidado | Por quê |
|---|---|
| **Máquina quieta** (dev compose desligado) | O wrapper aborta se a porta 8080 estiver ocupada; medição exige CPU livre |
| `docker compose down` (sem `-v`) desliga o dev preservando o banco | O projeto de carga é isolado (`-p pratica5-loadtest`) — o dev nunca é tocado |
| ~5GB livres em disco | Ver [Higiene de disco](#higiene-de-disco-arquivos-que-crescem-sem-aviso) abaixo |

## Higiene de disco (arquivos que crescem sem aviso)

- **`resultado.json` cresce para GBs** (pontos de métrica por requisição). Ele é **`.gitignore`d** — nunca o commite (GitHub bloqueia arquivos >100MB e o histórico inflacionou para 441MB antes do purge). **Após cada campanha**: extraia a análise e delete o bruto:
  ```bash
  # o wrapper já extrai metricas-por-cenario.json; depois:
  rm docs/arquitetura/evidencias/desafio1/final/suite/resultado.json
  ```
- **Build cache do Docker** cresce ~1-2GB por ciclo de builds. Periodicamente: `docker builder prune -af`
- Console do k6 (`k6-console.txt`) pode passar de dezenas de MB em cenários de falha — trunque mantendo o final (onde está o sumário): `tail -c 2000000 f > f.tmp && mv f.tmp f`

## Limpar o ambiente de carga (dropar o compose)

O comando exato para derrubar **tudo** do ambiente de carga (containers + rede + volume do Postgres de carga — **o banco do dev não é tocado**, o projeto é isolado por `-p`):

```bash
docker compose -p pratica5-loadtest down -v --remove-orphans
```

Se sobrar algum container k6 zumbi (bug de ressurreição do Docker 29.x — ver seção abaixo):

```bash
docker ps -a --filter name=loadtest -q | xargs -r docker rm -f
```

Se a **network** `pratica5-loadtest_default` reclamar *"Resource is still in use"* mesmo depois do `down` (container fantasma anexado invisivelmente — mesmo bug):

```bash
docker ps -aq --filter label=com.docker.compose.project=pratica5-loadtest | xargs -r docker rm -f
docker network rm pratica5-loadtest_default
```

> O wrapper já executa **todas** essas limpezas automaticamente no início e no fim de cada campanha — o manual é para o caso de uma execução morta no meio (Ctrl+C, kill etc.).

## Peculiaridades do Docker 29.x (defesas já embutidas no wrapper)

- **Containers fantasma**: binds de porta que "falham" deixam alocação fantasma e o daemon às vezes ressuscita o container minutos depois. Defesas: porta do dashboard **efêmera**, cenários via `compose run --rm` (um container por vez), limpeza pre-emptiva de zumbis no início. Se ainda assim um bind falhar com "port is already allocated": `docker ps -a | grep loadtest` → `docker rm -f` no culpado.
- **Network presa ("Resource is still in use")**: containers de `compose run` ressuscitados ficam anexados à network mesmo após o `down`. Defesa: o wrapper remove todos os containers do projeto (por label) e a network no início/fim. Manual: ver [Limpar o ambiente](#limpar-o-ambiente-de-carga-dropar-o-compose).
- **Race "No such container"** na criação em rajada: o wrapper tem `retry` curto (3×5s) nas operações de compose.

## Detalhes internos (por que o wrapper faz o que faz)

- **PID da JVM**: no target dev, `mvn spring-boot:run` faz fork — o PID 1 é o **launcher Maven**; a app roda como filho. Todo `jcmd` resolve o PID real via `jcmd -l | grep gamificacao` (a primeira geração de medições JFR mirava o Maven — bug corrigido).
- **Verificação de VT**: o dump do JDK 21.0.3 omite VTs de request; o sinal canônico é do Tomcat — executor clássico `http-nio-exec` **ausente** + `VirtualThread-unparker` **presente**.
- **Seed**: 10k alunos determinísticos (distribuição coerente com as regras AC1), hash BCrypt real de `123456` (o cenário `login` exercita a verificação criptográfica de verdade), idempotente (TRUNCATE antes dos INSERTs).
- **`grep -c` retorna exit 1 quando conta 0** — no bash com `set -e`, isso mata o script em silêncio justamente no resultado de sucesso. Todos os contadores usam `|| true`.

## Taxas-alvo e parâmetros

Centralizados em `config.ts` (`CENARIOS[]`): login 333/s (burst matinal) · dashboard 5.000 lotes/s · ranking 10.000/s · write-flow 300 it/s · alunos-page 10.000/s. Durações: rampa 20s → platô 45s → descida 10s por cenário.

## Autenticação JWT (token)

Todos os módulos, exceto `POST /login` e `POST /alunos`, exigem `Authorization: Bearer <token>`. O k6 continua batendo **direto no core** (`http://api:8080`, **sem** o prefixo `/api` — quem o remove é o gateway, que não está no caminho de carga), mas precisa do token:

- `config.ts` → `sessaoDoVU(cenario)`: cada VU trabalha com **um aluno fixo** (`indiceDoAlunoDoVU()`, determinístico sobre os 10k seedados), faz login **uma vez** e guarda o JWT em estado do módulo (por VU no k6). `autenticado(token, params)` injeta o header nas requisições.
- Login falho ⇒ a iteração **retorna cedo** (não dispara 401 em cascata nem polui `http_req_failed`); o login extra entra na métrica com a tag `endpoint: login` para poder ser filtrado.
- `run-loadtest.sh`: o **seed roda antes da verificação de VT** (o aquecimento de 20k requests em `/ranking` agora precisa de um aluno seedado para fazer login; o token é extraído com `sed`, sem `jq`) e o `ambiente.txt` registra o modo de auth.

## Cenário `recomendacoes` (novo)

`recomendacoes.ts` exercita `GET /alunos/{id}/recomendacoes?limit=6` ("Para você"). Diferente dos outros, usa executor **`constant-vus`** (300 VUs, 75 s, `startTime` 425 s — logo após `alunos-page`): a pergunta é a latência do recomendador sob concorrência fixa, não uma taxa de chegada. Cada VU faz login uma vez e repete a leitura com `sleep(1)` (~1 req/s por VU, ~300 req/s).

- Threshold próprio: `http_req_duration{endpoint:recomendacoes}` com **p(95) < 2 s**, além dos thresholds globais da suíte.
- O wrapper marca o cenário em `MARCADORES` (`recomendacoes:425`); manter os offsets sincronizados com `CENARIOS[].inicioSeg` ao mudar a suíte. Duração total da campanha: ~15 min (era ~12). Iterações **dropadas** = taxa não sustentada = achado de capacidade.

## ⚠️ Re-executar APAGA as evidências anteriores

O wrapper limpa `docs/arquitetura/evidencias/desafio1/final/` no início de cada campanha (evidência fresca a cada run, bruto de GBs não acumula). **Antes de re-rodar**, garanta que a análise anterior (`metricas-por-cenario.json`) já foi extraída/commitada — ou arquive a pasta: `mv docs/arquitetura/evidencias/desafio1/final docs/arquitetura/evidencias/desafio1/final-anterior`.

## Desafio 2 — cenário `recomendacoes` e evidências separadas

```bash
DESAFIO=2 ./run-loadtest.sh                       # evidências em docs/arquitetura/evidencias/desafio2/final
DESAFIO=2 LOADTEST_SUBSTITUIR=1 ./run-loadtest.sh  # substitui uma pasta de evidências que já tem conteúdo
LOADTEST_EXTRA_COMPOSE_FILES="/tmp/portes.yaml" ./run-loadtest.sh   # arquivos compose extras (-f), ex.: porta do Postgres
```

- O wrapper sobe `postgres + api + course-ml` (RabbitMQ e Consul vêm por dependência) e **falha se a recomendação não
  vier do `course-ml`** — senão o cenário `recomendacoes` (300 VUs, `p(95) < 2000 ms` por tag `endpoint`) mediria o
  fallback por rating do core.
- O seed **não toca no catálogo** (`cursos`) e recreia um administrador de carga (`admin.carga@gamificacao.local`),
  porque `GET /alunos` é exclusivo de `ADMIN` (RBAC) e o cenário `alunos-page` entra com ele.
- `resultado.json` (saída bruta do k6, GBs) é apagado ao fim; ficam `resumo.json`, `k6-console.txt` e `dashboard.html`.
- A pasta de evidências só é limpa com `LOADTEST_SUBSTITUIR=1`, para não apagar a de outro desafio sem querer.

## Rodar um cenário só

```bash
DESAFIO=2 CENARIO=recomendacoes LOADTEST_SUBSTITUIR=1 ./run-loadtest.sh
```

`CENARIO` aceita `login`, `dashboard`, `ranking`, `write-flow`, `alunos-page` ou `recomendacoes`. O cenário começa em t=0
(duração de 75 s) e as evidências vão para `docs/arquitetura/evidencias/desafio<N>/<cenario>/` — a suíte inteira continua
indo para `desafio<N>/final/`, então as duas não se misturam. O ambiente (postgres, api, course-ml, seed e a conferência
de que a recomendação vem do ML) é o mesmo da suíte; sem `CENARIO` nada muda.

