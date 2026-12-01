import { TOKEN_KEY } from '../types'

// Todos os endpoints passam a ser servidos pelo API gateway sob /api (que
// remove o prefixo antes de rotear para os módulos).
const API_URL = '/api'

export interface CreateAlunoRequest {
  name: string
  email: string
  password: string
}

export interface LoginRequest {
  email: string
  password: string
}

export type Plano = 'BASICO' | 'PREMIUM'

export type CursoStatus = 'INICIADO' | 'CONCLUIDO' | 'REPROVADO'

export interface AlunoResponseDTO {
  id: string
  name: string
  ra: string | null
  plano: Plano | null
  moedas: number | null
  cursosConcluidos: number | null
}

// Resposta de cadastro e login: o aluno + o JWT da sessão.
export type AuthResponseDTO = AlunoResponseDTO & { token: string }

export interface MatriculaResponseDTO {
  id: string
  cursoId: number
  titulo: string
  categoria: string | null
  status: CursoStatus
  notaFinal: number | null
  avaliacao: number | null
}

export interface VoucherResponseDTO {
  id: string
  nome: string
  valorEmReais: number
  descricao: string
  status: 'VALIDO' | 'UTILIZADO' | 'EXPIRADO'
  expiresAt: string | null
}

export interface ConcluirCursoResponseDTO {
  matriculaId: string
  titulo: string
  status: CursoStatus
  avaliacao: number | null
  plano: Plano
  moedas: number
  cursosLiberados: MatriculaResponseDTO[]
  voucher: VoucherResponseDTO | null
  upgradePremium: boolean
  moedasRecebidas: number
}

// RF01 (Desafio 1): entrada do ranking — read model alimentado por eventos
export interface RankingEntryDTO {
  posicao: number
  alunoId: string
  nome: string
  moedas: number
  cursosConcluidos: number
}

// RF02 (Desafio 1): item do catalogo de conquistas com estado do aluno
export interface ConquistaDTO {
  id: string
  titulo: string
  descricao: string
  desbloqueada: boolean
  concedidaEm: string | null
  progressoAtual: number | null
  progressoAlvo: number | null
}

// ---- Catálogo de cursos ----
export interface CursoDTO {
  id: number
  titulo: string
  categoria: string
  subCategoria: string | null
  rating: number | null
  visualizacoes: number
  skills: string | null
  nivel: string | null
  duracao: string | null
  url: string | null
}

export interface PaginaCursoDTO {
  content: CursoDTO[]
  numero: number
  tamanho: number
  totalElements: number
  totalPages: number
}

// ---- Recomendações ----
export interface RecomendacaoDTO {
  cursoId: number
  titulo: string
  categoria: string | null
  rating: number | null
  motivo: string
}

// ---- Treinamento de modelos (assíncrono) ----
export type TreinamentoStatus = 'QUEUED' | 'RUNNING' | 'DONE' | 'FAILED'

export interface TreinamentoDTO {
  jobId: string
  status: TreinamentoStatus
  solicitadoEm: string
  concluidoEm: string | null
  detalhe: string | null
}

// -------------------------------------------------------------------------
// Sessão JWT: o token vive ao lado do aluno (localStorage) e é anexado a
// toda requisição autenticada. Um 401 encerra a sessão — o AuthContext
// registra o callback abaixo para limpar o estado e voltar ao login. Com cookie\n// HttpOnly o cliente nao enxerga o token: um 401 com sessao ativa significa\n// cookie expirado ou removido.
// -------------------------------------------------------------------------
let aoSessaoExpirar: (() => void) | null = null

export function onSessaoExpirar(callback: (() => void) | null) {
  aoSessaoExpirar = callback
}

/**
 * Sessao por cookie (HttpOnly). O JWT nunca passa pelo JavaScript: o core o
 * grava num cookie na resposta de login/cadastro e o navegador o reenvia sozinho
 * nas chamadas same-origin. Aqui fica so um marcador de "ha sessao" para a UI
 * saber se deve hidratar o aluno e para tratar 401 como sessao expirada.
 */
export function temSessao(): boolean {
  return localStorage.getItem(TOKEN_KEY) === '1'
}

export function abrirSessao() {
  localStorage.setItem(TOKEN_KEY, '1')
}

export function clearToken() {
  localStorage.removeItem(TOKEN_KEY)
}

/** Encerra a sessao no servidor (apaga o cookie) e no navegador. */
export async function logout(): Promise<void> {
  try {
    await fetch(`${API_URL}/logout`, { method: 'POST' })
  } catch {
    // sem rede: o marcador local e removido de qualquer forma pelo chamador
  }
  clearToken()
}

function expirarSessao() {
  clearToken()
  aoSessaoExpirar?.()
}

async function parseError(response: Response, fallback: string) {
  try {
    const body = await response.json()
    return body.message || body.error || fallback
  } catch {
    return fallback
  }
}

async function request<T>(path: string, init: RequestInit, fallbackError: string): Promise<T> {
  // same-origin: o cookie de sessao segue automaticamente (fetch default)
  const response = await fetch(`${API_URL}${path}`, init)
  if (response.status === 401 && temSessao()) expirarSessao()
  if (!response.ok) throw new Error(await parseError(response, fallbackError))
  if (response.status === 204) return undefined as T
  return response.json()
}

function jsonInit(method: string, body: unknown): RequestInit {
  return {
    method,
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  }
}

export async function checkHealth(): Promise<{ message: string }> {
  return request<{ message: string }>('/health', {}, 'API indisponível')
}

// Rotas públicas: cadastro e login devolvem o JWT junto com o aluno.
export async function createAluno(data: CreateAlunoRequest): Promise<AuthResponseDTO> {
  return request<AuthResponseDTO>('/alunos', jsonInit('POST', data), 'Não foi possível criar o aluno.')
}

export async function login(data: LoginRequest): Promise<AuthResponseDTO> {
  return request<AuthResponseDTO>('/login', jsonInit('POST', data), 'Credenciais inválidas.')
}

export async function getAlunoById(id: string): Promise<AlunoResponseDTO> {
  return request<AlunoResponseDTO>(`/alunos/${encodeURIComponent(id)}`, {}, 'Aluno não encontrado.')
}

export async function getAlunoByRA(ra: string): Promise<AlunoResponseDTO> {
  return request<AlunoResponseDTO>(`/alunos/ra/${encodeURIComponent(ra)}`, {}, 'RA não encontrado.')
}

export async function listarMatriculas(alunoId: string): Promise<MatriculaResponseDTO[]> {
  return request<MatriculaResponseDTO[]>(`/alunos/${encodeURIComponent(alunoId)}/matriculas`, {}, 'Não foi possível carregar as matrículas.')
}

export async function getVouchers(alunoId: string): Promise<VoucherResponseDTO[]> {
  return request<VoucherResponseDTO[]>(`/alunos/${encodeURIComponent(alunoId)}/vouchers`, {}, 'Não foi possível carregar os vouchers.')
}

export async function matricular(alunoId: string, cursoId: number): Promise<MatriculaResponseDTO> {
  return request<MatriculaResponseDTO>(
    `/alunos/${encodeURIComponent(alunoId)}/matriculas`,
    jsonInit('POST', { cursoId }),
    'Não foi possível criar a matrícula.',
  )
}

export async function concluirCurso(
  alunoId: string, matriculaId: string, notaFinal: number, avaliacao?: number,
): Promise<ConcluirCursoResponseDTO> {
  return request<ConcluirCursoResponseDTO>(
    `/alunos/${encodeURIComponent(alunoId)}/matriculas/${encodeURIComponent(matriculaId)}/conclusao`,
    jsonInit('PATCH', avaliacao === undefined ? { notaFinal } : { notaFinal, avaliacao }),
    'Não foi possível concluir o curso.',
  )
}

export async function desistirMatricula(alunoId: string, matriculaId: string): Promise<void> {
  const response = await fetch(`${API_URL}/alunos/${encodeURIComponent(alunoId)}/matriculas/${encodeURIComponent(matriculaId)}`, {
    method: 'DELETE',
  })
  if (response.status === 401 && temSessao()) expirarSessao()
  if (!response.ok) throw new Error(await parseError(response, 'Não foi possível remover a matrícula.'))
}

export async function getRanking(top = 20): Promise<RankingEntryDTO[]> {
  return request<RankingEntryDTO[]>(`/ranking?top=${encodeURIComponent(top)}`, {}, 'Não foi possível carregar o ranking.')
}

export async function getConquistas(alunoId: string): Promise<ConquistaDTO[]> {
  return request<ConquistaDTO[]>(`/alunos/${encodeURIComponent(alunoId)}/conquistas`, {}, 'Não foi possível carregar as conquistas.')
}

// ---- Catálogo ----
/** Lista uma página do catálogo; com `categorias`, só cursos de qualquer uma delas (filtro "ou"). */
export async function listarCursos(
  pagina: number, tamanho: number, categorias: string[] = [], semCategoria = false, titulo = '',
): Promise<PaginaCursoDTO> {
  const params = new URLSearchParams({ pagina: String(pagina), tamanho: String(tamanho) })
  categorias.forEach(categoria => params.append('categorias', categoria))
  // Busca no servidor, em todo o catalogo (nao so na pagina corrente).
  if (titulo.trim()) params.set('titulo', titulo.trim())
  // O dataset nao traz categoria para a maior parte dos cursos: o filtro os inclui sob "Sem categoria".
  if (semCategoria) params.set('semCategoria', 'true')
  return request<PaginaCursoDTO>(`/cursos?${params}`, {}, 'Não foi possível carregar os cursos.')
}

/** Todas as categorias do catálogo (para os filtros), independentemente da página. */
export async function listarCategorias(): Promise<string[]> {
  return request<string[]>('/cursos/categorias', {}, 'Não foi possível carregar as categorias.')
}

export async function getCursoById(id: number): Promise<CursoDTO> {
  return request<CursoDTO>(`/cursos/${id}`, {}, 'Curso não encontrado.')
}

// Registra o acesso para o recomendador; falha é ignorada (não bloqueia a tela).
export function registrarAcessoCurso(id: number): void {
  fetch(`${API_URL}/cursos/${id}/acessos`, { method: 'POST' }).catch(() => undefined)
}

// ---- Recomendações ----
export async function getRecomendacoes(alunoId: string, limit = 6): Promise<RecomendacaoDTO[]> {
  return request<RecomendacaoDTO[]>(`/alunos/${encodeURIComponent(alunoId)}/recomendacoes?limit=${limit}`, {}, 'Não foi possível carregar as recomendações.')
}

// ---- Treinamentos ----
export async function getTreinamentos(alunoId: string): Promise<TreinamentoDTO[]> {
  return request<TreinamentoDTO[]>(`/alunos/${encodeURIComponent(alunoId)}/treinamentos`, {}, 'Não foi possível carregar os treinamentos.')
}

export async function solicitarTreinamento(alunoId: string): Promise<TreinamentoDTO> {
  return request<TreinamentoDTO>(`/alunos/${encodeURIComponent(alunoId)}/treinamentos`, { method: 'POST' }, 'Não foi possível solicitar o treinamento.')
}

// ---- IA (Spring AI): orientação de estudo (RAG + geração) e assistente com ferramentas ----
export interface OrientacaoDTO {
  orientacao: string
  modelo: string | null
  geradoPorLlm: boolean
  documentos: Array<{ documento: string, secao: string }>
  recomendacoes: Array<{ cursoId: number, titulo: string, motivo: string, origem: string }>
}

export interface AgenteDTO {
  resposta: string
  modelo: string | null
  geradoPorLlm: boolean
  autorizado: boolean
  ferramentasUsadas: string[]
}

/** Orientação de estudo: perfil + recomendações + trechos dos documentos institucionais → texto. */
export async function gerarOrientacao(alunoId: string, interesse?: string): Promise<OrientacaoDTO> {
  return request<OrientacaoDTO>('/ai/orientacao', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ alunoId, interesse: interesse?.trim() || null }),
  }, 'Não foi possível gerar a orientação.')
}

/** Assistente: só age quando `autorizado` é true; as ferramentas usam a sessão do próprio usuário. */
export async function conversarComAgente(alunoId: string, pedido: string, autorizado: boolean): Promise<AgenteDTO> {
  return request<AgenteDTO>('/ai/agente', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ alunoId, pedido, autorizado }),
  }, 'O assistente não pôde atender agora.')
}

