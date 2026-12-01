import { useEffect, useState } from 'react'
import { getRecomendacoes, type RecomendacaoDTO } from '../services/api'

/**
 * "Para voce": recomendacoes do aluno. O parametro `versao` forca refresh
 * apos matricula/conclusao (o recomendador aprende com esses eventos). Falha
 * nao derruba o dashboard — o painel apenas mostra o erro.
 */
export function useRecomendacoes(alunoId: string | undefined, versao: number, limite = 6) {
  const [recomendacoes, setRecomendacoes] = useState<RecomendacaoDTO[]>([])
  const [carregando, setCarregando] = useState(true)
  const [erro, setErro] = useState('')

  useEffect(() => {
    if (!alunoId) return
    let cancelado = false
    getRecomendacoes(alunoId, limite)
      .then((lista) => {
        if (cancelado) return
        setRecomendacoes(lista)
        setErro('')
      })
      .catch((error) => {
        if (!cancelado) setErro(error instanceof Error ? error.message : 'Não foi possível carregar as recomendações.')
      })
      .finally(() => { if (!cancelado) setCarregando(false) })
    return () => { cancelado = true }
  }, [alunoId, versao, limite])

  return { recomendacoes, carregando, erro }
}
