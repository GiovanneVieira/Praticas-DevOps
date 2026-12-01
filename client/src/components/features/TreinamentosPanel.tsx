import type { TreinamentoDTO, TreinamentoStatus } from '../../services/api'
import { Icon } from '../ui/Icon'

const ROTULO_STATUS: Record<TreinamentoStatus, string> = {
  QUEUED: 'Na fila',
  RUNNING: 'Em execução',
  DONE: 'Concluído',
  FAILED: 'Falhou',
}

function formatarData(iso: string) {
  const data = new Date(iso)
  return Number.isNaN(data.getTime()) ? iso : data.toLocaleString('pt-BR')
}

/** Treinamento de modelos: solicitacao assincrona com status em pt-BR. */
export function TreinamentosPanel({ treinamentos, carregando, enviando, sondando, erro, onSolicitar }: {
  treinamentos: TreinamentoDTO[]
  carregando: boolean
  enviando: boolean
  sondando: boolean
  erro: string
  onSolicitar: () => void
}) {
  return (
    <section className="panel treinamentos-panel" aria-labelledby="treinamentos-titulo">
      <div className="panel-head recomendacoes-head">
        <div>
          <h2 id="treinamentos-titulo">Treinamentos</h2>
          <p>O recomendador é retreinado com o histórico da plataforma; a solicicação roda em segundo plano.</p>
        </div>
        <button type="button" className="primary-button treinamento-solicitar" onClick={onSolicitar} disabled={enviando}>
          {enviando ? 'Solicitando...' : 'Solicitar treinamento de modelos'}
        </button>
      </div>

      {erro && <div className="error-box">{erro}</div>}
      {carregando && <p className="loading-note">Carregando treinamentos...</p>}
      {!carregando && !erro && treinamentos.length === 0 && (
        <p className="loading-note">Nenhuma solicitação ainda.</p>
      )}
      {sondando && <p className="loading-note" role="status">Atualizando a cada 5 s enquanto há treinamento em andamento...</p>}

      <ul className="treinamento-lista">
        {treinamentos.map(t => (
          <li className="treinamento-item" key={t.jobId}>
            <span className={`treinamento-status ${t.status.toLowerCase()}`}>{ROTULO_STATUS[t.status]}</span>
            <div className="treinamento-info">
              <b>{t.jobId}</b>
              <small>
                Solicitado em {formatarData(t.solicitadoEm)}
                {t.concluidoEm ? ` · concluído em ${formatarData(t.concluidoEm)}` : ''}
              </small>
              {t.detalhe && <small className="treinamento-detalhe">{t.detalhe}</small>}
            </div>
            {t.status === 'RUNNING' && <Icon name="clock" />}
          </li>
        ))}
      </ul>
    </section>
  )
}
