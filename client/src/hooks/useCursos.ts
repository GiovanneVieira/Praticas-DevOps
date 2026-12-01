import { useEffect, useState } from 'react'
import { listarCategorias, listarCursos, type CursoDTO } from '../services/api'

/**
 * Filtro a parte do catalogo: o dataset nao traz categoria para a maior parte
 * dos cursos (mais da metade), e sem esta opcao eles nao aparecem em nenhum
 * filtro. O valor nunca e enviado a API — vira o parametro semCategoria=true.
 */
export const SEM_CATEGORIA = '__sem_categoria__'

/**
 * Catalogo de cursos: pagina corrente (tamanho fixo) filtrada por uma OU MAIS
 * categorias (vazio = todas). As categorias vem do endpoint /cursos/categorias
 * — a lista completa, nao so as vistas nas paginas carregadas.
 * A busca por titulo vai ao servidor (parametro `titulo`), cobrindo o
 * catalogo inteiro, e combina com os filtros de categoria.
 */
const TAMANHO_PAGINA = 12

export function useCursos(pagina: number, categorias: string[], titulo = '') {
  const [cursos, setCursos] = useState<CursoDTO[]>([])
  const [totalPaginas, setTotalPaginas] = useState(0)
  const [totalElementos, setTotalElementos] = useState(0)
  const [todasCategorias, setTodasCategorias] = useState<string[]>([])
  const [carregando, setCarregando] = useState(true)
  const [erro, setErro] = useState('')

  useEffect(() => {
    let cancelado = false
    listarCategorias()
      .then((lista) => { if (!cancelado) setTodasCategorias([...lista].sort((a, b) => a.localeCompare(b, 'pt-BR'))) })
      .catch(() => undefined) // sem a lista, os filtros simplesmente nao aparecem
    return () => { cancelado = true }
  }, [])

  // A ordem nao importa para o filtro; a chave estavel evita refetch a cada render
  const semCategoria = categorias.includes(SEM_CATEGORIA)
  const chaveCategorias = [...categorias].sort().join('|')

  useEffect(() => {
    let cancelado = false
    // sem setCarregando(true) aqui: a pagina anterior fica visivel ate a nova chegar
    const reais = chaveCategorias ? chaveCategorias.split('|').filter(c => c !== SEM_CATEGORIA) : []
    listarCursos(pagina, TAMANHO_PAGINA, reais, semCategoria, titulo)
      .then((paginaCurso) => {
        if (cancelado) return
        setCursos(paginaCurso.content)
        setTotalPaginas(paginaCurso.totalPages)
        setTotalElementos(paginaCurso.totalElements)
        setErro('')
      })
      .catch((error) => {
        if (!cancelado) setErro(error instanceof Error ? error.message : 'Não foi possível carregar os cursos.')
      })
      .finally(() => { if (!cancelado) setCarregando(false) })
    return () => { cancelado = true }
  }, [pagina, chaveCategorias, semCategoria, titulo])

  return { cursos, totalPaginas, totalElementos, categorias: todasCategorias, carregando, erro }
}
