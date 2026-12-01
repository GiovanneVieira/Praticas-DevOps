#!/usr/bin/env bash
# ============================================================================
# Wrapper da campanha FINAL do Desafio 1 — monólito modular + virtual threads,
# arquitetura declarada no application.properties da API.
#
# Suíte ÚNICA: um processo k6 roda todos os cenários escalonados (startTime no
# suite.ts) — dashboard ESTÁVEL em http://localhost:5665 pela campanha inteira.
# Este wrapper: isola o projeto (-p pratica5-loadtest), VERIFICA (não ativa)
# as virtual threads via jcmd, grava JFR de pinning, semeia a base, agenda os
# marcadores de cenário no arquivo de métricas e coleta as evidências.
#
# Uso: ./run-loadtest.sh                      # evidencias em desafio1/final
#      DESAFIO=2 ./run-loadtest.sh            # evidencias em desafio2/final
#      LOADTEST_EXTRA_COMPOSE_FILES="/tmp/portes.yaml" ./run-loadtest.sh
#        (arquivos compose extras, p/ ex. para desviar de portas ocupadas no host)
#      CENARIO=recomendacoes ./run-loadtest.sh   # UM cenario em vez da suite
#        (comeca em t=0; evidencias em desafio<N>/<cenario>/ em vez de <fase>/)
#
# A suite inclui o cenario "recomendacoes" (300 VUs), servido pelo servico de
# ML: por isso o wrapper sobe postgres + api + course-ml (e, por dependencia,
# RabbitMQ e Consul). Sem o ML a leitura cairia no fallback por rating e nao
# mediria o que RNF01 pede.
# ============================================================================
set -euo pipefail

# Git Bash no Windows (MSYS) traduz paths Unix ("/app/...") para paths do host
# ("C:/Program Files/Git/app/...") antes de passar ao docker exec — corrompendo
# todo path de container. Isto desativa a tradução; no Linux/macOS é no-op.
export MSYS_NO_PATHCONV=1

FASE=final
DESAFIO="${DESAFIO:-1}"
CENARIO="${CENARIO:-}"
CENARIOS_VALIDOS="login dashboard ranking write-flow alunos-page recomendacoes"
if [ -n "$CENARIO" ]; then
  case " $CENARIOS_VALIDOS " in
    *" $CENARIO "*) ;;
    *) echo "[loadtest] FALHA: CENARIO='$CENARIO' invalido. Valores: $CENARIOS_VALIDOS"; exit 1;;
  esac
fi
REPO_ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
PROJETO=pratica5-loadtest
# Suite inteira -> desafio<N>/final; um cenario -> desafio<N>/<cenario>.
PASTA="${CENARIO:-$FASE}"
EVIDENCIAS="$REPO_ROOT/docs/arquitetura/evidencias/desafio$DESAFIO/$PASTA"
# offsets sincronizados com tools/loadtest/config.ts (CENARIOS[].inicioSeg)
MARCADORES="login:0 dashboard:85 ranking:170 write-flow:255 alunos-page:340 recomendacoes:425"
if [ -n "$CENARIO" ]; then
  MARCADORES="$CENARIO:0"
fi

export FASE DESAFIO PASTA CENARIO
export SPRING_JPA_SHOW_SQL=false
# LOADTEST_EXTRA_COMPOSE_FILES: caminhos separados por espaco; cada um vira um "-f arquivo".
EXTRA_COMPOSE=()
for ARQUIVO in ${LOADTEST_EXTRA_COMPOSE_FILES:-}; do
  EXTRA_COMPOSE+=(-f "$ARQUIVO")
done
export K6_UID="$(id -u)" K6_GID="$(id -g)"

cd "$REPO_ROOT"
# O compose base e explicito: ao passar qualquer -f o docker compose deixa de
# carregar os arquivos padrao, entao o base entra sempre pela frente.
compose() { docker compose -p "$PROJETO" -f "$REPO_ROOT/docker-compose.yaml" ${EXTRA_COMPOSE[@]+"${EXTRA_COMPOSE[@]}"} "$@"; }

# Docker 29/compose 5.3 exibem race transitória ("No such container") ao
# criar+iniciar containers em rajada — retry curto contorna (3x, 5s).
retry() {
  local tentativa
  for tentativa in 1 2 3; do
    if "$@"; then return 0; fi
    echo "[loadtest] tentativa $tentativa falhou; repetindo em 5s"
    sleep 5
  done
  return 1
}

# jcmd com retry (attach flaky: "Premature EOF" transitorio)
jcmd_retry() {
  local tentativa
  for tentativa in 1 2 3 4 5; do
    if docker exec "$API_CID" jcmd "$@" >/dev/null 2>&1; then return 0; fi
    sleep 2
  done
  return 1
}

cleanup() {
  echo "[loadtest] encerrando..."
  compose down -v --remove-orphans >/dev/null 2>&1 || true
  # docker 29.x: containers de `run` ressuscitam e seguram a network
  docker ps -aq --filter "label=com.docker.compose.project=$PROJETO" | xargs -r docker rm -f >/dev/null 2>&1 || true
  docker network rm "${PROJETO}_default" >/dev/null 2>&1 || true
}
trap cleanup EXIT

# limpeza pre-emptiva: resíduos de execuções interrompidas + containers k6
# zumbis (o Docker 29.x ressuscita containers de binds falhos)
compose down -v --remove-orphans >/dev/null 2>&1 || true
docker ps -aq --filter "label=com.docker.compose.project=$PROJETO" | xargs -r docker rm -f >/dev/null 2>&1 || true
docker network rm "${PROJETO}_default" >/dev/null 2>&1 || true
docker ps -q --filter "label=com.docker.compose.project=$PROJETO" --filter "name=k6" \
  | xargs -r docker rm -f >/dev/null 2>&1 || true

if curl -sf --max-time 2 http://localhost:8080/health >/dev/null 2>&1; then
  echo "[loadtest] FALHA: algo ja ocupa a porta 8080 (dev compose?). Campanhas exigem a maquina quieta."
  exit 1
fi

# Trava contra apagar evidencia sem querer: a pasta e limpa antes da campanha,
# entao uma pasta com conteudo so e substituida com LOADTEST_SUBSTITUIR=1
# (ex.: rode DESAFIO=2 para gravar em desafio2/ sem tocar nas evidencias do Desafio 1).
if [ -d "$EVIDENCIAS" ] && [ -n "$(ls -A "$EVIDENCIAS" 2>/dev/null)" ] && [ "${LOADTEST_SUBSTITUIR:-0}" != 1 ]; then
  echo "[loadtest] FALHA: $EVIDENCIAS ja tem conteudo. Confira se e o desafio certo (DESAFIO=$DESAFIO) ou repita com LOADTEST_SUBSTITUIR=1."
  exit 1
fi
mkdir -p "${EVIDENCIAS}/suite"
rm -rf "${EVIDENCIAS:?}/suite/"*

echo "[loadtest] fase=$FASE (modulith + VT, declarados na API) — subindo postgres+api+course-ml"
retry compose --profile loadtest up -d --build postgres api course-ml

echo "[loadtest] aguardando api saudavel..."
API_CID=$(compose ps -q api)
until [ "$(docker inspect --format '{{.State.Health.Status}}' "$API_CID")" = healthy ]; do
  sleep 5
done
ML_CID=$(compose ps -q course-ml)
if [ -z "$ML_CID" ] || [ "$(docker inspect --format '{{.State.Health.Status}}' "$ML_CID")" != healthy ]; then
  echo "[loadtest] aguardando course-ml saudavel..."
  for _ in $(seq 1 60); do
    [ "$(docker inspect --format '{{.State.Health.Status}}' "$ML_CID" 2>/dev/null)" = healthy ] && break
    sleep 5
  done
fi


# A app roda como FILHO do maven (dev target: mvn spring-boot:run faz fork) —
# jcmd no PID 1 miraria a JVM do Maven. Resolve o PID real da aplicacao.
APP_PID=$(docker exec "$API_CID" sh -c "jcmd -l | grep gamificacao | cut -d' ' -f1" | tr -d '[:space:]')
if [ -z "$APP_PID" ]; then
  echo "[loadtest] FALHA: processo da aplicacao (com.example...Application) nao encontrado no container."
  exit 1
fi
echo "[loadtest] jvm da aplicacao: pid $APP_PID (pid 1 e o launcher maven)"

# Seed ANTES da verificacao de VT: com auth JWT nenhuma rota de leitura e
# publica, e o aquecimento precisa de um aluno seedado para fazer login.
echo "[loadtest] subindo metrics + seed"
retry compose --profile loadtest up -d metrics
compose --profile loadtest run --rm --no-deps seed 2>&1 | tee "$EVIDENCIAS/seed-run.log" | tail -8

# ---------- VERIFICACAO de arquitetura: virtual threads realmente ativas ----------
# A decisão vive no application.properties; a campanha confere o runtime.
# O dump do JDK 21.0.3 omite VTs de request (fora de containers), então o
# sinal canônico é do Tomcat: com VT ativa o executor classico some — threads
# http-nio-8080-exec-* ABSENTES (restam Acceptor/Poller) e
# VirtualThread-unparker PRESENTE (nasce no primeiro uso de VT).
docker exec "$API_CID" grep -q '^spring.threads.virtual.enabled=true' /app/src/main/resources/application.properties \
  || { echo "[loadtest] FALHA: imagem da API desatualizada (properties sem VT). Rode: docker compose -p $PROJETO build --no-cache api"; exit 1; }

# Aquecimento autenticado: /ranking exige JWT — login de um aluno seedado
# (wget, sem jq) e o token segue no header Authorization das 20k requisicoes.
TOKEN_WARMUP=$(docker exec "$API_CID" sh -c \
  "wget -q -O - --header='Content-Type: application/json' --post-data='{\"email\":\"aluno.carga.1@gamificacao.local\",\"password\":\"123456\"}' http://localhost:8080/login" \
  | sed -n 's/.*"token":"\([^"]*\)".*/\1/p')
if [ -z "$TOKEN_WARMUP" ]; then
  echo "[loadtest] FALHA: login do aquecimento nao devolveu token (seed ou /login sem JWT?)."
  exit 1
fi
# Recomendacao de um aluno seedado tem de vir do servico de ML (RATING), e
# nao do fallback local do core: senao o cenario "recomendacoes" mede a
# reserva e nao o ML (RNF01).
# aspas duplas no header para o token ser expandido; "|| true" para o pipefail
# nao encerrar o script em silencio quando a chamada falha (o case abaixo decide)
MOTIVO_ML=$( (docker exec "$API_CID" wget -q -O - --header="Authorization: Bearer $TOKEN_WARMUP" \
  "http://localhost:8080/alunos/0000a000-0000-4000-8000-000000000001/recomendacoes?limit=1" || true) \
  | grep -o '"motivo":"[^"]*"' | head -1 || true)
case "$MOTIVO_ML" in
  *"Bem avaliado"*) echo "[loadtest] recomendacoes servidas pelo course-ml ($MOTIVO_ML)";;
  *) echo "[loadtest] FALHA: recomendacao nao veio do course-ml (motivo: ${MOTIVO_ML:-vazio}). Subir o servico ML."; exit 1;;
esac
docker exec "$API_CID" sh -c \
  "(i=0; while [ \$i -lt 20000 ]; do wget -q -O /dev/null --header='Authorization: Bearer $TOKEN_WARMUP' 'http://localhost:8080/ranking?top=1'; i=\$((i+1)); done) >/dev/null 2>&1 &"
sleep 2
DUMP_OK=""
for _ in 1 2 3 4 5; do
  if docker exec "$API_CID" jcmd "$APP_PID" Thread.dump_to_file /tmp/vt-check.txt >/dev/null 2>&1; then
    DUMP_OK=1; break
  fi
  sleep 2
done
if [ -z "$DUMP_OK" ]; then
  echo "[loadtest] FALHA: dump de threads nao gerado (jcmd attach falhou apos retries, jvm pid $APP_PID)."
  exit 1
fi
# grep -c devolve exit 1 quando conta 0 — que aqui e o resultado CORRETO:
# o || true dentro do sh -c evita que o set -e mate o script em silencio.
EXEC_CLASSICAS=$(docker exec "$API_CID" sh -c 'grep -c "http-nio-8080-exec" /tmp/vt-check.txt || true' | tr -d ' ')
UNPARKER=$(docker exec "$API_CID" sh -c 'grep -c "VirtualThread-unparker" /tmp/vt-check.txt || true' | tr -d ' ')
echo "[loadtest] VT check: executor classico http-nio-exec=$EXEC_CLASSICAS (0=correto) | VirtualThread-unparker=$UNPARKER (>=1=correto)"
if [ "${EXEC_CLASSICAS:-1}" -ne 0 ] || [ "${UNPARKER:-0}" -eq 0 ]; then
  echo "[loadtest] FALHA: Tomcat nao esta no executor de virtual threads (verificar spring.threads.virtual.enabled no boot da API)."
  exit 1
fi
{
  echo "virtual-threads: ATIVAS (executor classico http-nio-exec ausente; VirtualThread-unparker presente; jvm pid $APP_PID)"
  echo "dump: $(docker exec "$API_CID" sh -c 'grep -cE "^\#" /tmp/vt-check.txt || true') threads no dump"
} > "$EVIDENCIAS/vt-verificacao.txt"

# JFR de pinning (evento jdk.VirtualThreadPinned, limiar 20ms) na JVM da APP.
# Best-effort: se o attach nao pegar, a campanha segue sem pinning (aviso).
echo "[loadtest] iniciando gravacao JFR (pinning, jvm pid $APP_PID)"
if ! jcmd_retry "$APP_PID" JFR.start name=pinning filename=/tmp/pinning.jfr; then
  echo "[loadtest] AVISO: JFR de pinning nao iniciou (attach instavel); seguindo sem pinning."
fi


# ---------- SUÍTE única ----------
# Marcadores de cenário agendados no arquivo de métricas (host-side), nos
# mesmos offsets do startTime da suíte (config.ts) — e ecoados no terminal
# para o cenario corrente ficar visivel durante a campanha.
(
  INICIO=$SECONDS
  echo "== suite inicio $(date -Iseconds) ==" >> "$EVIDENCIAS/metricas-actuator.txt"
  for PAR in $MARCADORES; do
    NOME="${PAR%%:*}"; OFFSET="${PAR##*:}"
    ESPERA=$((OFFSET - (SECONDS - INICIO)))
    [ "$ESPERA" -gt 0 ] && sleep "$ESPERA"
    echo "[loadtest] >>> CENARIO CORRENTE: $NOME ($(date +%H:%M:%S))" | tee -a "$EVIDENCIAS/metricas-actuator.txt"
    sleep 75
    echo "== cenario: $NOME fim $(date -Iseconds) ==" >> "$EVIDENCIAS/metricas-actuator.txt"
  done
) &
MARC_PID=$!

if [ -n "$CENARIO" ]; then
  echo "[loadtest] === cenario unico: $CENARIO (75s) — dashboard: http://localhost:5665 ==="
else
  echo "[loadtest] === suite (6 cenarios: 5 por taxa-alvo + recomendacoes a 300 VUs) — dashboard: http://localhost:5665 ==="
fi
# tee: barras de progresso do k6 (uma por cenario ativo) ao vivo no terminal
# e gravadas no arquivo; pipefail (global) propaga falha do compose pro retry.
retry compose --profile loadtest run --rm --no-deps --service-ports k6-suite \
  2>&1 | tee "$EVIDENCIAS/suite/k6-console.txt" \
  || { kill "$MARC_PID" 2>/dev/null; tail -30 "$EVIDENCIAS/suite/k6-console.txt"; exit 1; }
kill "$MARC_PID" 2>/dev/null || true
tail -25 "$EVIDENCIAS/suite/k6-console.txt"
compose stop metrics >/dev/null 2>&1 || true

# ---------- coleta de evidencias ----------
compose logs api > "$EVIDENCIAS/api.log" 2>&1 || true

API_CID=$(compose ps -q api)
APP_PID=$(docker exec "$API_CID" sh -c "jcmd -l | grep gamificacao | cut -d' ' -f1" | tr -d '[:space:]')
jcmd_retry "$APP_PID" JFR.stop name=pinning || true
docker exec "$API_CID" sh -c \
  "jfr print --events jdk.VirtualThreadPinned /tmp/pinning.jfr 2>/dev/null | head -300" \
  > "$EVIDENCIAS/pinning-eventos.txt" || true

{
  echo "date: $(date -Iseconds)"
  echo "harness: docker-compose profile loadtest (projeto $PROJETO) — ${CENARIO:-suite unica} (dashboard estavel :5665)"
  echo "arquitetura: modulith + virtual threads + pool 50 (declarados no application.properties da API); recomendacoes pelo course-ml (FastAPI)"
  echo "course-ml: $(docker inspect --format '{{.State.Health.Status}}' "$ML_CID" 2>/dev/null) $(docker exec "$ML_CID" python -c 'import sklearn, fastapi; print("scikit-learn", sklearn.__version__, "fastapi", fastapi.__version__)' 2>/dev/null)"
  echo "verificacao-vt: $(head -1 "$EVIDENCIAS/vt-verificacao.txt" 2>/dev/null)"
  echo "executor: ramping-arrival-rate (taxas-alvo: login 333 | dashboard 5000 | ranking 15000 | write-flow 300 | alunos-page 10000) + constant-vus 300 (recomendacoes); auth: JWT Bearer"
  echo "uname: $(uname -srmo) / cpus: $(nproc) / mem: $(free -h | awk '/Mem:/{print $2}')"
  echo "k6: $(docker run --rm grafana/k6:latest version 2>/dev/null)"
  echo "postgres: $(docker exec "$(compose ps -q postgres)" psql -U postgres -tAc 'select version()' 2>/dev/null | head -1)"
  echo "jdk-api: $(docker exec "$API_CID" java -version 2>&1 | head -1)"
} > "$EVIDENCIAS/ambiente.txt"

# ---------- resumo por cenario (a partir do resultado.json taggeado) ----------
echo "[loadtest] === resumo por cenario (sustentou a taxa-alvo?) ==="
python3 - "$EVIDENCIAS/suite/resultado.json" <<'PY'
import json, sys
from collections import defaultdict

dur, fail, drops = defaultdict(list), defaultdict(lambda: [0, 0]), defaultdict(int)
cenarios = set()
with open(sys.argv[1]) as f:
    for linha in f:
        try:
            e = json.loads(linha)
        except json.JSONDecodeError:
            continue
        if e.get("type") != "Point":
            continue
        d, m = e.get("data", {}), e.get("metric", "")
        c = d.get("tags", {}).get("scenario", "?")
        if m == "http_req_duration":
            dur[c].append(d.get("value", 0)); cenarios.add(c)
        elif m == "http_req_failed":
            # [nao-ok, ok]
            fail[c][0 if d.get("value") else 1] += 1; cenarios.add(c)
        elif m == "dropped_iterations":
            drops[c] += int(d.get("value", 0))

print(f"{'cenario':28} {'reqs':>9} {'p95(ms)':>9} {'max(ms)':>9} {'falhas':>7} {'drops':>6}")
for c in sorted(cenarios):
    vals = sorted(dur[c])
    if not vals: continue
    p95 = vals[int(len(vals) * 0.95)] if len(vals) > 1 else vals[0]
    nok, ok = fail[c]
    taxa = 100 * nok / (ok + nok) if (ok + nok) else 0
    print(f"{c:28} {len(vals):>9} {p95:>9.0f} {vals[-1]:>9.0f} {taxa:>6.1f}% {drops[c]:>6}")
PY
# resultado.json e a saida bruta do k6 (GBs por rodada; fora do git por .gitignore).
# O que fica como evidencia e resumo.json + k6-console.txt + dashboard.html.
rm -f "$EVIDENCIAS/suite/resultado.json"
echo "[loadtest] evidencias em $EVIDENCIAS"
