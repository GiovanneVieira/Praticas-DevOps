import http from 'k6/http'
import { check, sleep } from 'k6'
import { autenticado, BASE_URL, sessaoDoVU } from './config.ts'

/**
 * Recomendações ("Para você") — GET /alunos/{id}/recomendacoes?limit=6,
 * leitura computada pelo recomendador. Executor constant-vus (300 VUs, ver
 * config.ts): cada VU faz login uma vez e repete a leitura com pausa curta
 * (~1 req/s por VU). Threshold proprio: p95 < 2s, via tag `endpoint`.
 */
export function cenarioRecomendacoes(): void {
  const sessao = sessaoDoVU('recomendacoes')
  if (sessao === null) return

  const resposta = http.get(
    `${BASE_URL}/alunos/${sessao.alunoId}/recomendacoes?limit=6`,
    autenticado(sessao.token, { tags: { name: 'GET /alunos/{id}/recomendacoes?limit=6', endpoint: 'recomendacoes' } }),
  )
  const itens = resposta.json() as Array<{ cursoId: number; motivo: string }>
  check(resposta, {
    'recomendacoes 200': (r) => r.status === 200,
    'ate 6 itens com motivo': () => itens.length <= 6 && itens.every((i) => typeof i.motivo === 'string'),
  })
  sleep(1)
}
