import { useEffect, useState } from 'react'
import { nomeDaCategoria } from '../../types'
import { getCursoById, registrarAcessoCurso, type CursoDTO } from '../../services/api'
import { Icon } from '../ui/Icon'
import { Modal } from '../ui/Modal'
import { Rating } from './CourseCard'

const SKILL_SEPARATOR = /[,;|]/

/** Detalhes do curso; `matriculado` desabilita a acao principal. */
export function CourseModal({ cursoId, matriculado, enviando, erro, aoFechar, aoMatricular }: {
  cursoId: number | null
  matriculado: boolean
  enviando: boolean
  erro: string
  aoFechar: () => void
  aoMatricular: (cursoId: number) => void
}) {
  const [curso, setCurso] = useState<CursoDTO | null>(null)
  const [erroCurso, setErroCurso] = useState('')

  useEffect(() => {
    if (cursoId === null) return
    // o Catalog remonta este componente (key) a cada curso aberto, entao o
    // estado ja nasce limpo — nada a resetar aqui
    let cancelado = false
    getCursoById(cursoId)
      .then((detalhe) => {
        if (cancelado) return
        setCurso(detalhe)
        // registra o interesse para o recomendador (best-effort)
        registrarAcessoCurso(cursoId)
      })
      .catch((error) => {
        if (!cancelado) setErroCurso(error instanceof Error ? error.message : 'Não foi possível carregar o curso.')
      })
    return () => { cancelado = true }
  }, [cursoId])

  return (
    <Modal aberto={cursoId !== null} onFechar={aoFechar}>
      <div className="course-modal">
        {!curso && !erroCurso && <p className="loading-note">Carregando curso...</p>}
        {erroCurso && <div className="error-box">{erroCurso}</div>}
        {curso && (
          <>
            <div className="course-modal-head">
              <span className="course-card-categoria">{curso.subCategoria ? `${nomeDaCategoria(curso.categoria)} · ${curso.subCategoria}` : curso.categoria}</span>
              <Rating valor={curso.rating} />
            </div>
            <h3>{curso.titulo}</h3>
            <dl className="course-modal-meta">
              {curso.duracao && <div><dt>Duração</dt><dd>{curso.duracao}</dd></div>}
              {curso.nivel && <div><dt>Nível</dt><dd>{curso.nivel}</dd></div>}
              <div><dt>Visualizações</dt><dd>{curso.visualizacoes.toLocaleString('pt-BR')}</dd></div>
            </dl>
            {curso.skills && (
              <>
                <h4>Habilidades</h4>
                <ul className="course-skills">
                  {curso.skills.split(SKILL_SEPARATOR).map(h => h.trim()).filter(Boolean).map((habilidade, i) => <li key={`${i}-${habilidade}`}>{habilidade}</li>)}
                </ul>
              </>
            )}
            {erro && <div className="error-box">{erro}</div>}
            <div className="modal-actions">
              {matriculado ? (
                <span className="course-matriculado"><Icon name="check" /> Você já está matriculado</span>
              ) : (
                <button className="primary-button" onClick={() => aoMatricular(curso.id)} disabled={enviando}>
                  {enviando ? 'Matriculando...' : 'Matricular-se'}
                </button>
              )}
              {curso.url && (
                <a className="secondary-button course-link" href={curso.url} target="_blank" rel="noreferrer">Abrir curso</a>
              )}
            </div>
          </>
        )}
      </div>
    </Modal>
  )
}
