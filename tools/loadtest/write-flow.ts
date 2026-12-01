import http from 'k6/http'
import { check } from 'k6'
import { autenticado, BASE_URL, JSON_HEADERS, sessaoDoVU } from './config.ts'

// ids de curso validos no catalogo semeado (0..8000)
const TOTAL_CURSOS = 8001

/**
 * Fluxo crítico de escrita: cada iteração matricula e conclui um curso de um
 * aluno seedado — matricula (por cursoId do catalogo) -> conclusao (nota +
 * avaliacao) -> progressao -> recompensas -> evento -> listeners (ranking +
 * conquistas). Tags de nome normalizam a URL dinamica (UUID por aluno) — sem
 * elas, uma serie por aluno (10k grupos). O curso varia por iteracao.
 */
export function cenarioWriteFlow(): void {
  const sessao = sessaoDoVU('write-flow')
  if (sessao === null) return
  const cursoId = (__VU * 1_000 + __ITER) % TOTAL_CURSOS

  const matricula = http.post(
    `${BASE_URL}/alunos/${sessao.alunoId}/matriculas`,
    JSON.stringify({ cursoId }),
    autenticado(sessao.token, { ...JSON_HEADERS, tags: { name: 'POST /alunos/{id}/matriculas' } }),
  )
  check(matricula, {
    'matricula 201': (r) => r.status === 201,
    'matricula com cursoId': (r) => r.status === 201 && r.json('cursoId') === cursoId,
  })

  if (matricula.status === 201) {
    const conclusao = http.patch(
      `${BASE_URL}/alunos/${sessao.alunoId}/matriculas/${matricula.json('id')}/conclusao`,
      JSON.stringify({ notaFinal: 9.0, avaliacao: 5 }),
      autenticado(sessao.token, { ...JSON_HEADERS, tags: { name: 'PATCH /alunos/{id}/matriculas/{mid}/conclusao' } }),
    )
    check(conclusao, { 'conclusao 200': (r) => r.status === 200 })
  }
}
