/**
 * Paginacao com paginas numeradas: primeira, anterior, janela de numeros em
 * torno da pagina atual, proxima e ultima. A janela desliza conforme a selecao
 * (sempre com a atual no meio, ate o limite das bordas) e elide o resto com
 * reticencias. Todos os controles usam a mesma classe base.
 */
function janela(atual: number, total: number, tamanho = 5): number[] {
  const metade = Math.floor(tamanho / 2)
  const inicio = Math.max(1, Math.min(atual + 1 - metade, total - tamanho + 1))
  return Array.from({ length: Math.min(tamanho, total) }, (_, i) => inicio + i)
}

export function Pagination({ pagina, totalPaginas, aoMudar, rotulo = 'Paginação' }: {
  pagina: number
  totalPaginas: number
  aoMudar: (pagina: number) => void
  rotulo?: string
}) {
  const total = Math.max(totalPaginas, 1)
  const atual = pagina + 1
  const itens: Array<number | '…'> = []
  janela(atual, total).forEach((n, i, todos) => {
    if (i === 0 && n > 1) itens.push('…')
    itens.push(n)
    if (i === todos.length - 1 && n < total) itens.push('…')
  })
  const ir = (n: number) => aoMudar(Math.min(Math.max(n, 1), total) - 1)

  return (
    <nav className="pagination" aria-label={rotulo}>
      <button type="button" aria-label="Primeira página" disabled={atual === 1} onClick={() => ir(1)}>&laquo;</button>
      <button type="button" aria-label="Página anterior" disabled={atual === 1} onClick={() => ir(atual - 1)}>&lsaquo;</button>
      {itens.map((item, i) => item === '…'
        ? <span key={`e${i}`} className="pagination-elipse" aria-hidden="true">…</span>
        : (
          <button
            type="button"
            key={item}
            className={item === atual ? 'atual' : undefined}
            aria-current={item === atual ? 'page' : undefined}
            aria-label={`Página ${item}`}
            onClick={() => ir(item)}
          >{item}</button>
        ))}
      <button type="button" aria-label="Próxima página" disabled={atual === total} onClick={() => ir(atual + 1)}>&rsaquo;</button>
      <button type="button" aria-label="Última página" disabled={atual === total} onClick={() => ir(total)}>&raquo;</button>
    </nav>
  )
}
