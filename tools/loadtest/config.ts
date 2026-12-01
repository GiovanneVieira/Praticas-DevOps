import http from 'k6/http'
import { check } from 'k6'
import type { Options } from 'k6/options'

/**
 * Configuração da SUÍTE final do Desafio 1 — monólito modular + virtual
 * threads (declarados no application.properties da API).
 *
 * Um único processo k6 roda TODOS os cenários, escalonados por startTime:
 * dashboard estável em http://localhost:5665 pela campanha inteira, com cada
 * cenário rotulado e timeline própria; resultado.json carrega tags por
 * cenário para análise individual.
 *
 * Executor ramping-arrival-rate: DEMANDA definida em iterações/segundo —
 * a pergunta é "sustenta a taxa-alvo com p(95)<500ms e <1% de erros?".
 * Iterações dropadas = taxa não sustentada = achado de capacidade.
 *
 * Thresholds são critérios de DIAGNÓSTICO — cruzar limite é achado, não
 * falha de build (o compose converte a saída 99 do k6 em sucesso).
 */
const FASE = __ENV.FASE || 'final'

type Executor = 'ramping-arrival-rate' | 'constant-vus'

interface CenarioDaSuite {
  nome: string
  exec: string
  executor: Executor
  taxaAlvo: number
  vusMax: number
  inicioSeg: number
}

// Ordem, taxas e offsets da suíte. login com moldura de burst matinal
// (BCrypt e lento por design — o valor do cenário e o teto por instância);
// leitura indexada e listagem paginada com ambição de teto real sob VT+pool50.
// recomendacoes: executor constant-vus (300 VUs de leitura autenticada, mesmo
// tracado de 75s) — a pergunta e a latencia do recomendador sob concorrencia
// fixa, nao uma taxa de chegada.
const CENARIOS: CenarioDaSuite[] = [
  { nome: 'login',        exec: 'cenarioLogin',          executor: 'ramping-arrival-rate', taxaAlvo: 333,   vusMax: 500,  inicioSeg: 0 },
  { nome: 'dashboard',    exec: 'cenarioDashboard',      executor: 'ramping-arrival-rate', taxaAlvo: 5000, vusMax: 800,  inicioSeg: 85 },
  { nome: 'ranking',      exec: 'cenarioRanking',        executor: 'ramping-arrival-rate', taxaAlvo: 15000, vusMax: 1200, inicioSeg: 170 },
  { nome: 'write-flow',   exec: 'cenarioWriteFlow',      executor: 'ramping-arrival-rate', taxaAlvo: 300,   vusMax: 1200, inicioSeg: 255 },
  { nome: 'alunos-page',  exec: 'cenarioAlunosPage',     executor: 'ramping-arrival-rate', taxaAlvo: 10000, vusMax: 500,  inicioSeg: 340 },
  { nome: 'recomendacoes', exec: 'cenarioRecomendacoes', executor: 'constant-vus',         taxaAlvo: 0,    vusMax: 300,  inicioSeg: 425 },
]

// duração de cada cenário — manter sincronizado com os marcadores do wrapper
export const DURACAO_CENARIO_SEG = 75
export const OFFSETS_CENARIOS = CENARIOS.map((c) => ({ nome: c.nome, inicioSeg: c.inicioSeg }))

export const NOMES_CENARIOS = CENARIOS.map((c) => c.nome)

/**
 * CENARIO=<nome> (opcional) roda UM cenario em vez da suite inteira — começa
 * em t=0 e e gravado em pasta propria (o wrapper cuida da pasta). Nome
 * desconhecido falha o k6 na inicializacao, antes de subir carga.
 */
const CENARIO_SOLICITADO = (__ENV.CENARIO || '').trim()

export function suiteFinal(): Options {
  const scenarios: Options['scenarios'] = {}
  if (CENARIO_SOLICITADO && !NOMES_CENARIOS.includes(CENARIO_SOLICITADO)) {
    throw new Error(`CENARIO desconhecido: "${CENARIO_SOLICITADO}". Valores: ${NOMES_CENARIOS.join(', ')}`)
  }
  const ativos = CENARIO_SOLICITADO ? CENARIOS.filter((c) => c.nome === CENARIO_SOLICITADO) : CENARIOS
  for (const c of ativos) {
    const inicioSeg = CENARIO_SOLICITADO ? 0 : c.inicioSeg
    if (c.executor === 'constant-vus') {
      scenarios[`${FASE}-${c.nome}`] = {
        executor: 'constant-vus',
        exec: c.exec,
        startTime: `${inicioSeg}s`,
        vus: c.vusMax,
        duration: `${DURACAO_CENARIO_SEG}s`,
      }
      continue
    }
    scenarios[`${FASE}-${c.nome}`] = {
      executor: 'ramping-arrival-rate',
      exec: c.exec,
      startTime: `${inicioSeg}s`,
      preAllocatedVUs: Math.min(c.vusMax, 50),
      maxVUs: c.vusMax,
      stages: [
        { target: c.taxaAlvo, duration: '20s' }, // rampa até a taxa-alvo
        { target: c.taxaAlvo, duration: '45s' }, // platô: percentuais estáveis
        { target: 0, duration: '10s' },         // descida
      ],
    }
  }
  return {
    scenarios,
    thresholds: {
      http_req_duration: ['p(95)<500'],
      http_req_failed: ['rate<0.01'],
      // recomendacoes: leitura computada (score por aluno) — p95 abaixo de 2s
      'http_req_duration{endpoint:recomendacoes}': ['p(95)<2000'],
    },
    tags: { fase: FASE },
  }
}

export const BASE_URL = __ENV.BASE_URL || 'http://api:8080'

export const JSON_HEADERS = { headers: { 'Content-Type': 'application/json' } }

/**
 * IDs determinísticos do seed: 0000a000-0000-4000-8000-<seq em 12 dígitos>.
 * Permite que o k6 enderece qualquer um dos 10k alunos sem consulta prévia.
 */
export function uuidDoAluno(indice: number): string {
  return `0000a000-0000-4000-8000-${String(indice).padStart(12, '0')}`
}

/**
 * Aluno fixo por VU (1..10000, deterministico). Cenarios autenticados
 * trabalham sempre com o mesmo aluno — o login (BCrypt, caro) acontece UMA
 * vez por VU e o JWT e reutilizado em todas as iteracoes.
 */
export function indiceDoAlunoDoVU(): number {
  return (((__VU - 1) % 10_000) + 1)
}

// estado por VU (cada VU tem o proprio runtime JS no k6)
let tokenEmCache: string | null = null
let indiceDoToken = -1

/**
 * Autenticacao JWT: POST /login do aluno seedado (email deterministico,
 * senha 123456) e captura do `token`. Reusa o token ja obtido pelo VU.
 * Retorna null se o login falhar — o chamador deve abortar a iteracao
 * (as requisicoes seguintes seriam 401 e poluiriam a metrica de erro).
 */
export function tokenDoAluno(indice: number, nomeCenario: string): string | null {
  if (tokenEmCache !== null && indiceDoToken === indice) return tokenEmCache

  const resposta = http.post(
    `${BASE_URL}/login`,
    JSON.stringify({ email: `aluno.carga.${indice}@gamificacao.local`, password: '123456' }),
    { ...JSON_HEADERS, tags: { name: 'POST /login', endpoint: 'login', cenario: nomeCenario } },
  )
  const ok = check(resposta, {
    'login para token 200': (r) => r.status === 200 && Boolean(r.json('token')),
    'aluno correto': (r) => r.status === 200 && r.json('id') === uuidDoAluno(indice),
  })
  if (!ok) return null

  tokenEmCache = String(resposta.json('token'))
  indiceDoToken = indice
  return tokenEmCache
}

/** Parametros com `Authorization: Bearer <token>` para qualquer requisicao. */
/**
 * Sessao do ADMINISTRADOR (RBAC, Desafio 2): GET /alunos — listagem de todos
 * os alunos — passou a ser exclusiva de ADMIN; um aluno comum recebe 403.
 * Credenciais vem do ambiente do container k6 (ADMIN_EMAIL / ADMIN_PASSWORD,
 * as mesmas do .env que criam o administrador inicial). Token em cache: um
 * login por VU.
 */
let tokenAdmin: string | null = null

export function sessaoAdmin(): string | null {
  if (tokenAdmin !== null) return tokenAdmin
  const resposta = http.post(
    `${BASE_URL}/login`,
    JSON.stringify({ email: __ENV.ADMIN_EMAIL, password: __ENV.ADMIN_PASSWORD }),
    { ...JSON_HEADERS, tags: { name: 'POST /login', endpoint: 'login', cenario: 'alunos-page' } },
  )
  const ok = check(resposta, {
    'login do admin 200': (r) => r.status === 200 && Boolean(r.json('token')),
    'papel ADMIN': (r) => r.status === 200 && r.json('papel') === 'ADMIN',
  })
  if (!ok) return null
  tokenAdmin = String(resposta.json('token'))
  return tokenAdmin
}

export function autenticado(token: string, params: http.Params = {}): http.Params {
  return { ...params, headers: { ...(params.headers ?? {}), Authorization: `Bearer ${token}` } }
}

/**
 * Login + aluno do VU em uma chamada. Devolve null (com o login ja checkado)
 * quando a autenticacao falha; o cenario retorna cedo.
 */
export function sessaoDoVU(nomeCenario: string): { alunoId: string, token: string } | null {
  const indice = indiceDoAlunoDoVU()
  const token = tokenDoAluno(indice, nomeCenario)
  if (token === null) return null
  return { alunoId: uuidDoAluno(indice), token }
}
