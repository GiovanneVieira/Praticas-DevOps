import type { RecomendacaoDTO } from '../../services/api'
import { Rating } from './CourseCard'

/** "Para voce": recomendacoes com o motivo, discretas, com acao de matricula inline. */
export function RecomendacoesPanel({ recomendacoes, carregando, erro, matriculados, enviando, onMatricular, onVerCatalogo }: {
  recomendacoes: RecomendacaoDTO[]
  carregando: boolean
  erro: string
  matriculados: Set<number>
  enviando: boolean
  onMatricular: (cursoId: number) => void
  onVerCatalogo: () => void
}) {
  return (
    <section className="panel recomendacoes-panel" aria-labelledby="recomendacoes-titulo">
      <div className="panel-head recomendacoes-head">
        <div>
          <h2 id="recomendacoes-titulo">Para você</h2>
          <p>Escolhidos a partir dos cursos que você acessa e conclui.</p>
        </div>
        <button type="button" className="ranking-toggle" onClick={onVerCatalogo}>Ver catálogo</button>
      </div>

      {erro && <div className="error-box">{erro}</div>}
      {carregando && <p className="loading-note">Montando recomendações...</p>}
      {!carregando && !erro && recomendacoes.length === 0 && (
        <p className="loading-note">Ainda sem recomendações — abra alguns cursos do catálogo para o recomendador aprender suas preferências.</p>
      )}

      <ul className="recomendacao-lista">
        {recomendacoes.map(item => {
          const ja = matriculados.has(item.cursoId)
          return (
            <li className="recomendacao-item" key={item.cursoId}>
              <div className="recomendacao-info">
                <b>{item.titulo}</b>
                <span className="recomendacao-meta">{item.categoria} <Rating valor={item.rating} /></span>
                <small>{item.motivo}</small>
              </div>
              {ja ? (
                <span className="course-matriculado">Matriculado</span>
              ) : (
                <button type="button" className="secondary-button recomendacao-acao" disabled={enviando} onClick={() => onMatricular(item.cursoId)}>
                  {enviando ? '...' : 'Matricular-se'}
                </button>
              )}
            </li>
          )
        })}
      </ul>
    </section>
  )
}
