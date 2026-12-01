import type { CursoDTO } from '../../services/api'
import { nomeDaCategoria, ROTULO_SITUACAO, type Situacao } from '../../types'
import { Icon } from '../ui/Icon'

export function Rating({ valor }: { valor: number | null }) {
  if (valor === null) return <span className="course-rating sem-nota">Sem nota</span>
  return <span className="course-rating"><Icon name="star" />{valor.toFixed(1)}</span>
}

/**
 * Cartao de curso do catalogo: o cartao inteiro e um botao (abre os detalhes).
 * Titulo em ate 2 linhas, categoria como texto simples, nota alinhada a
 * direita — leitura de relance.
 */
export function CourseCard({ curso, aoAbrir, motivo, situacao }: {
  curso: CursoDTO, aoAbrir: (id: number) => void, motivo?: string, situacao?: Situacao
}) {
  return (
    <li>
      <button type="button" className="course-card" onClick={() => aoAbrir(curso.id)} aria-label={`Ver detalhes de ${curso.titulo}`}>
        <span className="course-card-top">
          <span className="course-card-categoria">{nomeDaCategoria(curso.categoria)}</span>
          <Rating valor={curso.rating} />
        </span>
        <b className="course-card-titulo">{curso.titulo}</b>
        {(situacao || motivo) && (
          <span className="course-card-marcadores">
            {situacao && <span className={`course-badge ${ROTULO_SITUACAO[situacao].classe}`}>{ROTULO_SITUACAO[situacao].texto}</span>}
            {motivo && <span className="course-card-motivo">{motivo}</span>}
          </span>
        )}
        <span className="course-card-foot">
          {curso.duracao && <span className="course-card-duracao"><Icon name="clock" />{curso.duracao}</span>}
          {curso.nivel && <span>{curso.nivel}</span>}
        </span>
      </button>
    </li>
  )
}
