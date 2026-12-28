import { MESES } from '../receita/formato'

/** Usado nas telas internas e no portal do fornecedor: não importar nada das telas internas aqui. */
export type SituacaoEnvio = 'ENVIADA' | 'CONFERIDA' | 'DEVOLVIDA'

/** Uma nota fiscal ou um dos demais documentos, de um contrato e de um mês. */
export interface Envio {
  id: number
  protocolo: string
  contratoId: number
  contrato: string
  /** "2026-11" */
  mesReferencia: string
  documentoCodigo: string | null
  /** Nulo na nota fiscal; nos demais documentos, os dados da nota é que são nulos. */
  documento: string | null
  numeroNota: string | null
  dataEmissao: string | null
  valorTotal: number | null
  unidade: string | null
  situacao: SituacaoEnvio
  enviadoEm: string
  analisadoEm: string | null
  motivoDevolucao: string | null
  arquivo: { id: number; nome: string; tamanho: number }
}

export const SITUACOES: Record<SituacaoEnvio, { rotulo: string; cor: string; icone: string }> = {
  ENVIADA: { rotulo: 'Em conferência', cor: 'info', icone: 'sym_r_schedule' },
  CONFERIDA: { rotulo: 'Conferido', cor: 'positive', icone: 'sym_r_check_circle' },
  DEVOLVIDA: { rotulo: 'Devolvido', cor: 'negative', icone: 'sym_r_undo' },
}

export const tituloDoEnvio = (e: Envio) => e.documento ?? `Nota fiscal ${e.numeroNota}`

const instante = new Intl.DateTimeFormat('pt-BR', { dateStyle: 'short', timeStyle: 'short', timeZone: 'America/Sao_Paulo' })
export const formatarInstante = (iso: string) => instante.format(new Date(iso))

/** "2026-11-01" ou "2026-11" → "Novembro/2026". */
export function formatarMes(iso: string): string {
  const [ano, mes] = iso.split('-')
  return `${MESES[Number(mes) - 1]}/${ano}`
}
