import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { deleteJson, getJson, postJson } from '../../api/cliente'
import { formatarData, MESES } from '../receita/formato'

export type TipoDia = 'TODO_ANO' | 'PASCOA' | 'DATA_UNICA'

/** Dia que não conta nos prazos em dias úteis. */
export interface DiaSemExpediente {
  id: number
  nome: string
  tipo: TipoDia
  dia: number | null
  mes: number | null
  diasDaPascoa: number | null
  inicio: string
  fim: string | null
  motivo: string
  motivoFim: string | null
  registradoPor: string
}

export interface DadosDia {
  nome: string
  tipo: TipoDia
  dia: number | null
  mes: number | null
  diasDaPascoa: number | null
  data: string | null
  inicio: string | null
  motivo: string
}

const CHAVE = ['dias-nao-uteis']

export function useDiasSemExpediente() {
  return useQuery({
    queryKey: CHAVE,
    queryFn: () => getJson<{ podeAlterar: boolean; dias: DiaSemExpediente[] }>('/dias-nao-uteis'),
  })
}

function useMudanca<T>(acao: (dados: T) => Promise<unknown>) {
  const cliente = useQueryClient()
  return useMutation({ mutationFn: acao, onSuccess: () => cliente.invalidateQueries({ queryKey: CHAVE }) })
}

export const useIncluirDia = () => useMudanca((d: DadosDia) => postJson('/dias-nao-uteis', d))
export const useEncerrarDia = () =>
  useMudanca((d: { id: number; aPartirDe: string; motivo: string }) =>
    postJson(`/dias-nao-uteis/${d.id}/fim`, { aPartirDe: d.aPartirDe, motivo: d.motivo }))
export const useExcluirDia = () => useMudanca((id: number) => deleteJson(`/dias-nao-uteis/${id}`))

/** Ex.: "7 de setembro", "47 dias antes da Páscoa", "24/12/2027". */
export function quandoCai(d: DiaSemExpediente): string {
  if (d.tipo === 'TODO_ANO') return `${d.dia} de ${MESES[d.mes! - 1]!.toLowerCase()}, todo ano`
  if (d.tipo === 'DATA_UNICA') return `${formatarData(d.inicio)}, só neste dia`
  const n = d.diasDaPascoa!
  return n === 0 ? 'Domingo de Páscoa' : `${Math.abs(n)} dias ${n < 0 ? 'antes' : 'depois'} da Páscoa`
}
