import { useState } from 'react'
import * as api from '../../services/api'
import type { AgenteDTO, OrientacaoDTO } from '../../services/api'
import { Icon } from '../ui/Icon'

const ROTULO_FERRAMENTA: Record<string, string> = {
  listar_recomendacoes: 'consultou suas recomendações',
  listar_matriculas: 'consultou suas matrículas',
  solicitar_treinamento: 'solicitou um treinamento do modelo',
}

/** "consultou suas recomendações e consultou suas matrículas" em uma frase legível. */
function descreverFerramentas(usadas: string[]): string {
  const frases = usadas.map(f => ROTULO_FERRAMENTA[f] ?? f)
  if (frases.length <= 1) return frases[0] ?? 'não usou ferramentas'
  return frases.slice(0, -1).join(', ') + ' e ' + frases[frases.length - 1]
}

/**
 * IA generativa (serviço Spring AI), em duas partes:
 *  - Orientação de estudo: RAG (trechos dos documentos institucionais) + texto
 *    gerado pela LLM sobre o perfil e as recomendações do aluno;
 *  - Assistente: agente com ferramentas que só age com autorização explícita,
 *    sempre com a sessão do próprio usuário (o que ele não pode fazer, o
 *    agente também não pode).
 * Sem LLM configurada (ou com falha do fornecedor) as duas respondem com um
 * texto fixo montado com os mesmos dados — e dizem que não usaram IA.
 */
export function AssistentePanel({ alunoId }: { alunoId: string }) {
  const [interesse, setInteresse] = useState('')
  const [orientacao, setOrientacao] = useState<OrientacaoDTO | null>(null)
  const [gerando, setGerando] = useState(false)

  const [pedido, setPedido] = useState('')
  const [autorizado, setAutorizado] = useState(false)
  const [resposta, setResposta] = useState<AgenteDTO | null>(null)
  const [perguntando, setPerguntando] = useState(false)
  const [erro, setErro] = useState('')

  const gerar = async () => {
    setGerando(true)
    setErro('')
    try{
      setOrientacao(await api.gerarOrientacao(alunoId, interesse))
    } catch (e) {
      setErro(e instanceof Error ? e.message : 'Não foi possível gerar a orientação.')
    } finally {
      setGerando(false)
    }
  }

  const perguntar = async () => {
    if (!pedido.trim()) return
    setPerguntando(true)
    setErro('')
    try{
      setResposta(await api.conversarComAgente(alunoId, pedido.trim(), autorizado))
    } catch (e) {
      setErro(e instanceof Error ? e.message : 'O assistente não pôde atender.')
    } finally {
      setPerguntando(false)
    }
  }

  return (
    <section className="panel assistente-panel" aria-labelledby="assistente-titulo">
      <div className="panel-head recomendacoes-head">
        <div>
          <h2 id="assistente-titulo">Orientação de estudo</h2>
          <p>Recomendações e documentos institucionais da empresa (as trilhas de formação), lidos por um assistente de IA. Informe a área em que quer trabalhar para buscar nas trilhas.</p>
        </div>
      </div>

      {erro && <div className="error-box">{erro}</div>}

      <div className="assistente-bloco">
        <label className="assistente-campo">
          <span>Em que área você quer trabalhar? (opcional; é o que dispara a busca nas trilhas)</span>
          <input
            type="text"
            maxLength={300}
            placeholder="Ex.: liderar minha primeira equipe"
            value={interesse}
            onChange={e => setInteresse(e.target.value)}
          />
        </label>
        <button type="button" className="primary-button" disabled={gerando} onClick={() => { void gerar() }}>
          {gerando ? 'Gerando...' : orientacao ? 'Gerar de novo' : 'Gerar orientação'}
        </button>
      </div>

      {orientacao && (
        <div className="assistente-resposta" aria-live="polite">
          <p className="assistente-texto">{orientacao.orientacao}</p>
          <small className="assistente-origem">
            {orientacao.geradoPorLlm
              ? `Texto gerado por ${orientacao.modelo ?? 'IA'} a partir de ${orientacao.recomendacoes.length} recomendações`
              : 'Resposta montada pela plataforma (IA generativa indisponível)'}
            {orientacao.documentos.length > 0 && ` · documentos: ${orientacao.documentos.map(d => `«${d.documento}»`).join(', ')}`}
          </small>
        </div>
      )}

      <div className="assistente-bloco">
        <label className="assistente-checkbox">
          <input type="checkbox" checked={autorizado} onChange={e => setAutorizado(e.target.checked)} />
          <span>Autorizo o assistente a ler meus dados e a solicitar treinamentos em meu nome</span>
        </label>
        <label className="assistente-campo">
          <span className="sr-only">Pedido ao assistente</span>
          <input
            type="text"
            maxLength={500}
            placeholder="Ex.: quais cursos você recomenda para mim?"
            value={pedido}
            onChange={e => setPedido(e.target.value)}
            onKeyDown={e => { if (e.key === 'Enter') void perguntar() }}
          />
        </label>
        <button type="button" className="secondary-button" disabled={perguntando || !pedido.trim()} onClick={() => { void perguntar() }}>
          {perguntando ? 'Pensando...' : 'Perguntar'}
        </button>
      </div>

      {resposta && (
        <div className="assistente-resposta" aria-live="polite">
          <p className="assistente-texto">{resposta.resposta}</p>
          {resposta.autorizado && resposta.ferramentasUsadas.length > 0 && (
            <small className="assistente-origem">
              <Icon name="check" /> O assistente {descreverFerramentas(resposta.ferramentasUsadas)}.
            </small>
          )}
          {resposta.autorizado && resposta.geradoPorLlm === false && (
            <small className="assistente-origem">Resposta montada pela plataforma (IA generativa indisponível).</small>
          )}
        </div>
      )}
    </section>
  )
}
