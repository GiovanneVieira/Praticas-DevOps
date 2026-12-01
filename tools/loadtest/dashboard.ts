import http from 'k6/http'
import { check } from 'k6'
import { autenticado, BASE_URL, sessaoDoVU } from './config.ts'

/**
 * Módulos aluno/matricula/voucher/conquistas no caminho de leitura — o
 * "refresh do dashboard": 4 GETs em paralelo (http.batch), exatamente como o
 * client carrega a tela. Tags por request mantêm a atribuição de gargalo por
 * endpoint nos relatórios. Autenticado: JWT obtido no primeiro login do VU.
 */
export function cenarioDashboard(): void {
  const sessao = sessaoDoVU('dashboard')
  if (sessao === null) return

  const respostas = http.batch([
    ['GET', `${BASE_URL}/alunos/${sessao.alunoId}`, undefined, autenticado(sessao.token, { tags: { name: 'GET /alunos/{id}' } })],
    ['GET', `${BASE_URL}/alunos/${sessao.alunoId}/matriculas`, undefined, autenticado(sessao.token, { tags: { name: 'GET /alunos/{id}/matriculas' } })],
    ['GET', `${BASE_URL}/alunos/${sessao.alunoId}/vouchers`, undefined, autenticado(sessao.token, { tags: { name: 'GET /alunos/{id}/vouchers' } })],
    ['GET', `${BASE_URL}/alunos/${sessao.alunoId}/conquistas`, undefined, autenticado(sessao.token, { tags: { name: 'GET /alunos/{id}/conquistas' } })],
  ])

  check(respostas[0], { 'aluno 200': (r) => r.status === 200 })
  check(respostas[1], { 'matriculas 200': (r) => r.status === 200 })
  check(respostas[2], { 'vouchers 200': (r) => r.status === 200 })
  check(respostas[3], { 'conquistas 200': (r) => r.status === 200 })
}
