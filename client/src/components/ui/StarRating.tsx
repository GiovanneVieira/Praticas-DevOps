import { useState } from 'react'
import { Icon } from './Icon'

const ESTRELAS = [1, 2, 3, 4, 5] as const

/**
 * Avaliacao de 1 a 5 estrelas. Radios nativos (teclado e leitor de tela de
 * graca) com o glifo por cima; o valor segue nos radios, lido via FormData pelo
 * formulario. Sem selecao o campo nao vai na requisicao (avaliacao opcional).
 *
 * O estado visual e controlado SO pelo React: ao passar o mouse todas as
 * estrelas ate o cursor acendem (preenchidas); ao sair, fica so a marcada. Nao
 * ha regra de :hover no CSS para as estrelas — so ela acendia uma estrela que
 * deslizasse para baixo do cursor (era o que acontecia ao remover a avaliacao).
 *
 * O botao redondo com X remove a avaliacao (title descreve a acao no hover) e
 * ocupa SEMPRE o mesmo espaco: visivel quando ha avaliacao, invisivel quando
 * nao ha. Sem isso as estrelas deslizavam para a esquerda ao limpar.
 */
export function StarRating({ name, disabled }: { name: string, disabled?: boolean }) {
  const [marcada, setMarcada] = useState<number | undefined>(undefined)
  const [foco, setFoco] = useState<number | undefined>(undefined)
  // `geracao` remonta os radios quando a avaliacao e removida
  const [geracao, setGeracao] = useState(0)
  const acesa = foco ?? marcada

  return (
    <fieldset className="star-rating" disabled={disabled}>
      <legend>Avaliação (opcional)</legend>
      <div className="star-input">
        <span className="star-opcoes" key={geracao} onMouseLeave={() => setFoco(undefined)}>
          {ESTRELAS.map(n => (
            <label
              key={n}
              className={acesa !== undefined && n <= acesa ? 'acesa' : undefined}
              onMouseEnter={() => setFoco(n)}
            >
              <input
                type="radio"
                name={name}
                value={n}
                onChange={() => setMarcada(n)}
                onFocus={() => setFoco(n)}
                onBlur={() => setFoco(undefined)}
                aria-label={`${n} estrela${n > 1 ? 's' : ''}`}
              />
              <Icon name="star" />
            </label>
          ))}
        </span>
        <button
          type="button"
          className="botao-limpar"
          title="Remover avaliação"
          aria-label="Remover avaliação"
          hidden={marcada === undefined}
          tabIndex={marcada === undefined ? -1 : 0}
          onClick={() => { setMarcada(undefined); setFoco(undefined); setGeracao(g => g + 1) }}
        >
          <Icon name="close" />
        </button>
      </div>
    </fieldset>
  )
}
