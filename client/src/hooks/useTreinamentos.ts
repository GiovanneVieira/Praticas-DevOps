import { useCallback, useEffect, useState } from 'react'
import { getTreinamentos, solicitarTreinamento, type TreinamentoDTO } from '../services/api'

const INTERVALO_POLLING_MS = 5000

function emAndamento(lista: TreinamentoDTO[]) {
  return lista.some(t => t.status === 'QUEUED' || t.status === 'RUNNING')
}

/**
 * Treinamento de modelos (assincrono): lista das solicitacoes + acao de
 * solicitar. Enquanto houver job QUEUED/RUNNING a lista e reconsultada a cada
 * 5s; assim que tudo termina o polling para e `aoTerminar` e chamado (o
 * recomendador pode ter sido retreinado — o Dashboard refaz a leitura).
 */
export function useTreinamentos(
  alunoId: string | undefined, versao: number, aoTerminar: () => void = () => undefined,
) {
  const [treinamentos, setTreinamentos] = useState<TreinamentoDTO[]>([])
  const [carregando, setCarregando] = useState(true)
  const [enviando, setEnviando] = useState(false)
  const [erro, setErro] = useState('')
  const [sondando, setSondando] = useState(false)

  const carregar = useCallback(async () => {
    if (!alunoId) return
    try {
      const lista = await getTreinamentos(alunoId)
      setTreinamentos(lista)
      setSondando(emAndamento(lista))
      setErro('')
    } catch (error) {
      setSondando(false)
      setErro(error instanceof Error ? error.message : 'Não foi possível carregar os treinamentos.')
    } finally {
      setCarregando(false)
    }
  }, [alunoId])

  useEffect(() => {
    if (!alunoId) return
    let cancelado = false
    getTreinamentos(alunoId)
      .then((lista) => {
        if (cancelado) return
        setTreinamentos(lista)
        setSondando(emAndamento(lista))
        setErro('')
      })
      .catch((error) => {
        if (!cancelado) setErro(error instanceof Error ? error.message : 'Não foi possível carregar os treinamentos.')
      })
      .finally(() => { if (!cancelado) setCarregando(false) })
    return () => { cancelado = true }
  }, [alunoId, versao])

  // polling: so existe enquanto ha job em andamento; a ultima resposta (sem
  // nada em andamento) dispara aoTerminar
  useEffect(() => {
    if (!sondando || !alunoId) return
    let cancelado = false
    const temporizador = setInterval(() => {
      getTreinamentos(alunoId)
        .then((lista) => {
          if (cancelado) return
          setTreinamentos(lista)
          if (!emAndamento(lista)) aoTerminar()
          setSondando(emAndamento(lista))
        })
        .catch(() => undefined)
    }, INTERVALO_POLLING_MS)
    return () => {
      cancelado = true
      clearInterval(temporizador)
    }
  }, [sondando, alunoId, aoTerminar])

  const solicitar = useCallback(async () => {
    if (!alunoId) return
    setErro('')
    try {
      setEnviando(true)
      const job = await solicitarTreinamento(alunoId)
      setTreinamentos((atuais) => [job, ...atuais])
      setSondando(true)
    } catch (error) {
      setErro(error instanceof Error ? error.message : 'Não foi possível solicitar o treinamento.')
    } finally {
      setEnviando(false)
    }
  }, [alunoId])

  return { treinamentos, carregando, enviando, sondando, erro, solicitar, recarregar: carregar }
}
