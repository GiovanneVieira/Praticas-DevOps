// Tipos e constantes compartilhados da UI.
// Mantidos em um modulo proprio para que componentes/hooks nao importem
// uns aos outros apenas por constantes (evita acoplamento artificial).

export type Page = 'home' | 'register' | 'login' | 'dashboard' | 'catalog'

export const ALUNO_ID_KEY = 'gamificacao-aluno-id'
/** Marcador local de sessao; a credencial real e o cookie HttpOnly do servidor. */
export const TOKEN_KEY = 'gamificacao-token'
export const PAGE_KEY = 'gamificacao-page'

/** O dataset não classifica a maior parte dos cursos: os componentes nomeiam isso em vez de deixar vazio. */
export const ROTULO_SEM_CATEGORIA = 'Sem categoria'
export const nomeDaCategoria = (categoria: string | null | undefined) => categoria?.trim() || ROTULO_SEM_CATEGORIA

/** Situação do aluno em um curso, para o marcador no cartão (vem de `MatriculaResponseDTO.status`). */
export type Situacao = 'INICIADO' | 'CONCLUIDO' | 'REPROVADO'

export const ROTULO_SITUACAO: Record<Situacao, { texto: string, classe: string }> = {
  INICIADO: { texto: 'Já matriculado', classe: 'matriculado' },
  CONCLUIDO: { texto: 'Concluído', classe: 'concluido' },
  REPROVADO: { texto: 'Reprovado', classe: 'reprovado' },
}
