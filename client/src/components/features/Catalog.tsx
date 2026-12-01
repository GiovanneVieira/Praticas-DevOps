import { useEffect, useMemo, useState } from 'react'
import { useAuth } from '../../context/AuthContext'
import { SEM_CATEGORIA, useCursos } from '../../hooks/useCursos'
import { useMatriculas } from '../../hooks/useMatriculas'
import { useRecomendacoes } from '../../hooks/useRecomendacoes'
import type { CursoDTO } from '../../services/api'
import { Icon } from '../ui/Icon'
import { CourseCard } from './CourseCard'
import { nomeDaCategoria, type Situacao } from '../../types'
import { Pagination } from '../ui/Pagination'
import { CourseModal } from './CourseModal'

/** Quantas recomendacoes o filtro "Recomendados" traz (teto aceito pela API). */
/** Quantas recomendacoes o filtro "Recomendados" tras (teto aceito pela API); a paginacao e local, de 12 em 12. */
const LIMITE_RECOMENDADOS = 100
/** Tamanho das paginas de "Recomendados" (a mesma grade do catalogo). */
const POR_PAGINA = 12

/**
 * Catalogo de cursos. Dois filtros que se combinam:
 *  - categorias: selecao multipla (o curso pertence a qualquer uma delas),
 *    incluindo "Sem categoria" — o dataset nao classifica a maior parte dos
 *    cursos, e eles so aparecem no filtro por essa opcao;
 *  - "Recomendados": so os cursos que o recomendador escolheu para o aluno.
 * A busca por titulo e feita no servidor, no catalogo inteiro (com atraso de
 * 300 ms), e combina com os filtros; em "Recomendados" ela filtra a lista ja
 * trazida. Fora de "Recomendados" a lista e
 * paginada pelo servidor; em "Recomendados" a API tras ate 100 e a paginacao
 * (12 por pagina) e local, com o mesmo componente. Cursos em que o aluno ja tem
 * matricula levam um marcador no cartao ("Ja matriculado", "Concluido").
 * A lista de matriculas do aluno e a mesma do dashboard — cursos ja
 * matriculados aparecem marcados.
 */
export function Catalog() {
  const { aluno } = useAuth()
  const alunoId = aluno?.id
  const [paginaEstado, setPagina] = useState(0)
  const [categorias, setCategorias] = useState<string[]>([])
  const [soRecomendados, setSoRecomendados] = useState(false)
  const [busca, setBusca] = useState('')
  const [cursoAberto, setCursoAberto] = useState<number | null>(null)
  // Em "Recomendados" a pagina do catalogo nao importa: fica na primeira para nao refazer a consulta
  // A busca vai ao servidor com um pequeno atraso (evita uma consulta por tecla)
  const [buscaAplicada, setBuscaAplicada] = useState('')
  useEffect(() => {
    const temporizador = setTimeout(() => setBuscaAplicada(busca.trim()), 300)
    return () => clearTimeout(temporizador)
  }, [busca])

  const cursos = useCursos(soRecomendados ? 0 : paginaEstado, categorias, buscaAplicada)
  const matriculas = useMatriculas(alunoId, () => undefined)
  // versao = tamanho do historico: matricular/concluir muda o historial e refaz as recomendacoes
  const recomendacoes = useRecomendacoes(alunoId, matriculas.matriculas.length, LIMITE_RECOMENDADOS)

  const matriculados = useMemo(() => new Set(matriculas.matriculas.map(m => m.cursoId)), [matriculas.matriculas])
  const situacoes = useMemo(
    () => new Map(matriculas.matriculas.map(m => [m.cursoId, m.status] as [number, Situacao])),
    [matriculas.matriculas],
  )

  const resultado = useMemo(() => {
    const termo = busca.trim().toLocaleLowerCase('pt-BR')
    const pasaBusca = (c: { titulo: string }) => !termo || c.titulo.toLocaleLowerCase('pt-BR').includes(termo)
    const pasaCategorias = (c: CursoDTO) => categorias.length === 0
      || categorias.includes(c.categoria || SEM_CATEGORIA)

    if (soRecomendados) {
      const itens = recomendacoes.recomendacoes
        .filter(r => categorias.length === 0 || categorias.includes(r.categoria || SEM_CATEGORIA))
        .filter(pasaBusca)
        .map(r => ({
          id: r.cursoId, titulo: r.titulo, categoria: r.categoria ?? '', subCategoria: null, rating: r.rating,
          visualizacoes: 0, skills: null, nivel: null, duracao: null, url: null, motivo: r.motivo,
        }))
      return { itens, motivos: new Map(itens.map(i => [i.id, i.motivo])), total: itens.length, paginado: false }
    }
    // Fora de "Recomendados" a busca e no servidor: a pagina ja vem filtrada por titulo.
    const itens = cursos.cursos.filter(pasaCategorias)
    return { itens, motivos: new Map<number, string>(), total: cursos.totalElementos, paginado: true }
  }, [soRecomendados, recomendacoes.recomendacoes, cursos.cursos, cursos.totalElementos, busca, categorias])

  // "Recomendados" pagina localmente: a pagina nunca passa do fim da lista filtrada
  const pagina = soRecomendados
    ? Math.min(paginaEstado, Math.max(Math.ceil(resultado.itens.length / POR_PAGINA) - 1, 0))
    : paginaEstado
  const carregando = soRecomendados ? recomendacoes.carregando : cursos.carregando
  const erro = soRecomendados ? recomendacoes.erro : cursos.erro

  const alternarCategoria = (categoria: string) => {
    setCategorias(atual => atual.includes(categoria) ? atual.filter(c => c !== categoria) : [...atual, categoria])
    setPagina(0)
  }

  const limparFiltros = () => { setCategorias([]); setSoRecomendados(false); setBusca(''); setPagina(0) }

  const filtrado = categorias.length > 0 || soRecomendados || busca.trim().length > 0

  return (
    <main className="catalog-page">
      <section className="catalog-head">
        <div><h1>Catálogo.</h1><p>Explore os cursos e matricule-se com um clique.</p></div>
        <label className="catalog-search">
          <Icon name="search" />
          <span className="sr-only">Buscar por título</span>
          <input type="search" placeholder="Buscar por título" value={busca} onChange={e => setBusca(e.target.value)} />
        </label>
      </section>

      <div className="catalog-filtros" role="group" aria-label="Filtros do catálogo">
        <button
          type="button"
          className={`chip chip-destaque${soRecomendados ? ' ativo' : ''}`}
          aria-pressed={soRecomendados}
          onClick={() => { setSoRecomendados(v => !v); setPagina(0) }}
        >
          <Icon name="star" /> Recomendados
        </button>
        {cursos.categorias.map(c => (
          <button
            type="button"
            key={c}
            className={`chip${categorias.includes(c) ? ' ativo' : ''}`}
            aria-pressed={categorias.includes(c)}
            onClick={() => alternarCategoria(c)}
          >
            {c}
          </button>
        ))}
        <span className="catalog-separador" aria-hidden="true" />
        <button
          type="button"
          className={`chip${categorias.includes(SEM_CATEGORIA) ? ' ativo' : ''}`}
          aria-pressed={categorias.includes(SEM_CATEGORIA)}
          onClick={() => alternarCategoria(SEM_CATEGORIA)}
        >
          {nomeDaCategoria(null)}
        </button>
        {filtrado && (
          <button type="button" className="botao-limpar" title="Limpar filtros" aria-label="Limpar filtros" onClick={limparFiltros}>
            <Icon name="close" />
          </button>
        )}
      </div>

      {erro && <div className="error-box">{erro}</div>}
      {carregando && <p className="loading-note">Carregando cursos...</p>}

      {!carregando && !erro && (
        <>
          <p className="catalog-contagem">
            {soRecomendados
              ? (resultado.total === 1 ? '1 curso recomendado' : `${resultado.total} cursos recomendados`)
              : `${resultado.total} ${resultado.total === 1 ? 'curso' : 'cursos'}${buscaAplicada ? ` para “${buscaAplicada}”` : ''}`}
          </p>
          {!resultado.paginado && resultado.itens.length > POR_PAGINA && (
            <p className="catalog-contagem catalog-paginados">
              Página {pagina + 1} de {Math.ceil(resultado.itens.length / POR_PAGINA)}
            </p>
          )}
          {resultado.itens.length === 0 ? (
            <div className="catalog-vazio">
              <p>{soRecomendados ? 'Nenhum curso recomendado com esses filtros.' : 'Nenhum curso encontrado com esses filtros.'}</p>
              {filtrado && (
                <button type="button" className="secondary-button botao-limpar-com-texto" title="Limpar filtros" onClick={limparFiltros}>
                  <Icon name="close" /> Limpar filtros
                </button>
              )}
            </div>
          ) : (
            <ul className="course-grid">
              {(resultado.paginado ? resultado.itens : resultado.itens.slice(pagina * POR_PAGINA, (pagina + 1) * POR_PAGINA))
                .map(curso => (
                  <CourseCard
                    key={curso.id}
                    curso={curso}
                    aoAbrir={setCursoAberto}
                    motivo={resultado.motivos.get(curso.id)}
                    situacao={situacoes.get(curso.id)}
                  />
                ))}
            </ul>
          )}
          <Pagination
            pagina={pagina}
            totalPaginas={resultado.paginado ? cursos.totalPaginas : Math.ceil(resultado.itens.length / POR_PAGINA)}
            aoMudar={setPagina}
          />
        </>
      )}

      {/* key: cada curso aberto remonta o modal, resetando o estado do detalhe */}
      <CourseModal
        key={cursoAberto ?? 'fechado'}
        cursoId={cursoAberto}
        matriculado={cursoAberto !== null && matriculados.has(cursoAberto)}
        enviando={matriculas.enviando}
        erro={matriculas.erro}
        aoFechar={() => setCursoAberto(null)}
        aoMatricular={(id) => { void matriculas.matricularEmCurso(id) }}
      />
    </main>
  )
}
