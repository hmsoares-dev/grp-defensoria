import { MESES } from '../receita/formato'

/** Usado nas telas internas e no portal do fornecedor: não importar nada das telas internas aqui. */
export const SITUACOES = {
  ENVIADA: { rotulo: 'Em conferência', cor: 'info', icone: 'sym_r_schedule' },
  CONFERIDA: { rotulo: 'Conferida', cor: 'positive', icone: 'sym_r_check_circle' },
  DEVOLVIDA: { rotulo: 'Devolvida', cor: 'negative', icone: 'sym_r_undo' },
} as const

const instante = new Intl.DateTimeFormat('pt-BR', { dateStyle: 'short', timeStyle: 'short', timeZone: 'America/Sao_Paulo' })
export const formatarInstante = (iso: string) => instante.format(new Date(iso))

/** "2026-11-01" ou "2026-11" → "Novembro/2026". */
export function formatarMes(iso: string): string {
  const [ano, mes] = iso.split('-')
  return `${MESES[Number(mes) - 1]}/${ano}`
}
