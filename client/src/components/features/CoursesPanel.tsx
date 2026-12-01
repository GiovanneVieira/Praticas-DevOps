import { useMemo, useState } from 'react'
import type { MatriculaResponseDTO } from '../../services/api'
import { Icon } from '../ui/Icon'
import { StarRating } from '../ui/StarRating'
import { nomeDaCategoria } from '../../types'

const categoriaDe = (matricula: MatriculaResponseDTO) => nomeDaCategoria(matricula.categoria)

interface CoursesPanelProps {
  matriculas: MatriculaResponseDTO[]
  carregando: boolean
  erro: string
  enviando: boolean
  onConcluir: (matriculaId: string, notaTexto: string, avaliacao?: number) => void
  onDesistir: (matricula: MatriculaResponseDTO) => void
  onAbrirCatalogo: () => void
}

/**
 * Painel de matriculas (AC1): lista e acoes por curso; a matricula nasce do
 * catalogo. Filtro por categoria com selecao multipla (as categorias listadas
 * sao as dos cursos em que o aluno se matriculou), mais "Sem categoria" para os
 * cursos que o dataset nao classifica.
 */
export function CoursesPanel({ matriculas, carregando, erro, enviando, onConcluir, onDesistir, onAbrirCatalogo }: CoursesPanelProps) {
  const [selecionadas, setSelecionadas] = useState<string[]>([])

  const categorias = useMemo(
    () => [...new Set(matriculas.map(categoriaDe))].sort((a, b) => a.localeCompare(b, 'pt-BR')),
    [matriculas],
  )
  const visiveis = useMemo(
    () => selecionadas.length === 0 ? matriculas : matriculas.filter(m => selecionadas.includes(categoriaDe(m))),
    [matriculas, selecionadas],
  )
  const alternar = (categoria: string) =>
    setSelecionadas(atual => atual.includes(categoria) ? atual.filter(c => c !== categoria) : [...atual, categoria])

  return (
    <div className="panel courses-panel">
      <div className="panel-head"><div><span>APRENDIZADO</span><h2>Minhas matrículas</h2></div><button type="button" className="ranking-toggle" onClick={onAbrirCatalogo}>Explorar catálogo</button></div>

      {categorias.length > 1 && (
        <div className="catalog-filtros cursos-filtros" role="group" aria-label="Filtrar matrículas por categoria">
          {categorias.map(categoria => (
            <button
              type="button"
              key={categoria}
              className={`chip${selecionadas.includes(categoria) ? ' ativo' : ''}`}
              aria-pressed={selecionadas.includes(categoria)}
              onClick={() => alternar(categoria)}
            >
              {categoria}
            </button>
          ))}
          {selecionadas.length > 0 && (
            <button
              type="button"
              className="botao-limpar"
              title="Limpar filtros"
              aria-label="Limpar filtros"
              onClick={() => setSelecionadas([])}
            >
              <Icon name="close" />
            </button>
          )}
        </div>
      )}

      {erro && <div className="error-box">{erro}</div>}
      {carregando && <p className="loading-note">Carregando matrículas...</p>}

      <div className="course-list">
        {!carregando && matriculas.length > 0 && visiveis.length === 0 && (
          <p className="loading-note">Nenhuma matrícula nas categorias selecionadas.</p>
        )}
        {!carregando && matriculas.length === 0 && (
          <p className="loading-note">Nenhuma matrícula ainda. Escolha um curso no catálogo para começar.</p>
        )}
        {visiveis.map(matricula => (
          <div className="course-row" key={matricula.id}>
            <div className="course-icon"><Icon name={matricula.status === 'CONCLUIDO' ? 'check' : matricula.status === 'REPROVADO' ? 'close' : 'book'} /></div>
            <div className="course-info">
              <b>{matricula.titulo}</b>
              <small className="course-categoria">{categoriaDe(matricula)}</small>
              <small>
                {matricula.status === 'INICIADO'
                  ? 'Curso em andamento'
                  : `Nota final: ${matricula.notaFinal?.toFixed(1) ?? '—'}${matricula.avaliacao != null ? ` · avaliação ${matricula.avaliacao}/5` : ''}`}
              </small>
              <div className="progress"><i style={{ width: matricula.status === 'CONCLUIDO' ? '100%' : matricula.status === 'REPROVADO' ? '35%' : '55%' }} /></div>
            </div>
            <div className="course-actions">
              {matricula.status === 'INICIADO' && (
                <form className="concluir-form" onSubmit={(e) => {
                  e.preventDefault()
                  const dados = new FormData(e.currentTarget)
                  const nota = String(dados.get('nota') || '')
                  // mesmo nome do grupo de radios do StarRating (avaliacao-<id da matricula>)
                  const avaliacaoTexto = String(dados.get(`avaliacao-${matricula.id}`) || '')
                  onConcluir(matricula.id, nota, avaliacaoTexto ? Number(avaliacaoTexto) : undefined)
                }}>
                  <input name="nota" type="number" min={0} max={10} step={0.1} placeholder="Nota" aria-label="Nota final" required />
                  <StarRating name={`avaliacao-${matricula.id}`} />
                  <button type="submit" disabled={enviando}>Concluir</button>
                </form>
              )}
              <button
                type="button"
                className="desistir-button"
                disabled={enviando}
                onClick={() => onDesistir(matricula)}
              >
                {matricula.status === 'INICIADO' ? 'Desistir' : 'Apagar'}
              </button>
              <span className={`status-chip ${matricula.status.toLowerCase()}`}>{matricula.status}</span>
            </div>
          </div>
        ))}
      </div>
    </div>
  )
}
