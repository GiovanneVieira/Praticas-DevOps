import http from 'k6/http'
import { check } from 'k6'
import { autenticado, BASE_URL, sessaoAdmin } from './config.ts'

/**
 * Validação da paginação de GET /alunos (correção executada a partir da
 * evidência de carga): janela de 20 sobre a base de 10k — o antes/depois
 * (~60 rps, p95 3-5s, resposta ~1,4MB) quantifica o ganho da correção.
 *
 * Desafio 2 (RBAC): a listagem de alunos é exclusiva de ADMIN — o cenário se
 * autentica como administrador (sessaoAdmin), senão mediria 403.
 */
export function cenarioAlunosPage(): void {
  const token = sessaoAdmin()
  if (token === null) return

  const resposta = http.get(`${BASE_URL}/alunos?pagina=0&tamanho=20`, autenticado(token, { tags: { name: 'GET /alunos?pagina&tamanho' } }))
  const pagina = resposta.json('conteudo') as unknown[]
  check(resposta, {
    'status 200': (r) => r.status === 200,
    '20 itens': () => pagina?.length === 20,
  })
}
