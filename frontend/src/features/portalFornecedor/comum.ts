import { MESES } from '../receita/formato'

/** Usado nas telas internas e no portal do fornecedor: não importar nada das telas internas aqui. */
export type SituacaoEnvio = 'ENVIADA' | 'CONFERIDA' | 'DEVOLVIDA'

export interface ArquivoEnviado { id: number; nome: string; tamanho: number }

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
  /** A nota pode ser de mais de uma Unidade; vazio nos demais documentos. */
  unidades: string[]
  situacao: SituacaoEnvio
  enviadoEm: string
  analisadoEm: string | null
  motivoDevolucao: string | null
  arquivo: ArquivoEnviado
  /** Só na nota fiscal, quando o fornecedor juntou. */
  xml: ArquivoEnviado | null
  /** O que o XML da nota, ou o PDF quando não há XML, tem de diferente do que foi digitado, uma frase por diferença. */
  divergencias: string[]
}

export const SITUACOES: Record<SituacaoEnvio, { rotulo: string; cor: string; icone: string }> = {
  ENVIADA: { rotulo: 'Em conferência', cor: 'info', icone: 'sym_r_schedule' },
  CONFERIDA: { rotulo: 'Conferido', cor: 'positive', icone: 'sym_r_check_circle' },
  DEVOLVIDA: { rotulo: 'Devolvido', cor: 'negative', icone: 'sym_r_undo' },
}

export const tituloDoEnvio = (e: Envio) => e.documento ?? `Nota fiscal ${e.numeroNota}`

/** Meses de "de" até "ate", no formato "2026-11", com os dois incluídos. */
export function mesesEntre(de: string, ate: string): string[] {
  const meses: string[] = []
  for (let m = de; m <= ate; m = mesSeguinte(m)) meses.push(m)
  return meses
}
export function mesSeguinte(m: string): string {
  const [ano = 0, mes = 0] = m.split('-').map(Number)
  return mes === 12 ? `${ano + 1}-01` : `${ano}-${String(mes + 1).padStart(2, '0')}`
}

const instante = new Intl.DateTimeFormat('pt-BR', { dateStyle: 'short', timeStyle: 'short', timeZone: 'America/Sao_Paulo' })
export const formatarInstante = (iso: string) => instante.format(new Date(iso))

/** "2026-11-01" ou "2026-11" → "Novembro/2026". */
export function formatarMes(iso: string): string {
  const [ano, mes] = iso.split('-')
  return `${MESES[Number(mes) - 1]}/${ano}`
}
