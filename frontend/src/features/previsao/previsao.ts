import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, type MaybeRefOrGetter, toValue } from 'vue'
import { deleteJson, getJson, postJson, putJson } from '../../api/cliente'
import type { Ref } from '../receita/arrecadacao'

export interface Previsao {
  id: number
  unidadeGestora: Ref
  exercicio: number
  natureza: Ref
  fonte: Ref
  valorInicial: number
  atoLoa: string | null
  valorAtual: number
  quantidadeRevisoes: number
  mesesIniciais: number[]
  mesesAtuais: number[]
  criadoEm: string
  criadoPor: string
}

export interface Revisao {
  id: number
  numero: number
  dataRevisao: string
  valorAnterior: number
  valorRevisado: number
  diferenca: number
  meses: number[]
  ato: string | null
  justificativa: string
  criadoEm: string
  criadoPor: string
}

export interface PrevisaoDetalhe {
  previsao: Previsao
  revisoes: Revisao[]
}

export interface ListaPrevisoes {
  itens: Previsao[]
  totalInicial: number
  totalAtual: number
}

export interface LinhaComparativo {
  unidadeGestora: Ref
  natureza: Ref
  fonte: Ref
  previstoInicial: number
  previstoAtualizado: number
  realizado: number
  diferenca: number
  percentualRealizado: number | null
}

export interface Comparativo {
  exercicio: number
  ate: string
  linhas: LinhaComparativo[]
  totalPrevistoInicial: number
  totalPrevistoAtualizado: number
  totalRealizado: number
  totalDiferenca: number
  percentualRealizado: number | null
  /** Arrecadação já sem os estornos. Menos restituições e deduções, dá o realizado. */
  totalBruto: number
  totalRestituicoes: number
  totalDeducoes: number
  /** Repasses do Tesouro: não são receita e ficam fora do realizado. */
  totalTransferencias: number
}

export interface SituacaoMes {
  mes: number
  fechado: boolean
  alteradoPor: string | null
  alteradoEm: string | null
  /** Motivo da última reabertura (nulo com o mês fechado ou nunca reaberto). */
  motivoReabertura?: string | null
}

export interface LinhaMensal {
  mes: number
  fechado: boolean
  previstoInicial: number
  previstoAtualizado: number
  realizado: number
  diferenca: number
  previstoAcumulado: number
  realizadoAcumulado: number
  percentualAcumulado: number | null
}

export interface ComparativoMensal {
  exercicio: number
  ate: string
  meses: LinhaMensal[]
}

export interface FiltroPrevisao {
  exercicio: number
  unidadeGestoraId?: number | null
  ate?: string | null
}

export interface NovaPrevisao {
  unidadeGestoraId: number
  exercicio: number
  naturezaId: number
  fonteId: number
  valoresMensais: number[]
  atoLoa: string | null
}

export interface NovaRevisao {
  dataRevisao: string
  valoresMensais: number[]
  ato: string | null
  justificativa: string
}

function parametros(filtro: FiltroPrevisao): string {
  const p = new URLSearchParams({ exercicio: String(filtro.exercicio) })
  if (filtro.unidadeGestoraId) p.set('unidadeGestoraId', String(filtro.unidadeGestoraId))
  if (filtro.ate) p.set('ate', filtro.ate)
  return p.toString()
}

export function usePrevisoes(filtro: MaybeRefOrGetter<FiltroPrevisao>, ativo: MaybeRefOrGetter<boolean> = true) {
  const params = computed(() => parametros({ ...toValue(filtro), ate: null }))
  return useQuery({
    queryKey: ['previsoes', params],
    queryFn: () => getJson<ListaPrevisoes>(`/previsoes-receita?${params.value}`),
    enabled: () => toValue(ativo),
  })
}

export function usePrevisao(id: MaybeRefOrGetter<number | null>) {
  return useQuery({
    queryKey: ['previsoes', 'detalhe', id],
    queryFn: () => getJson<PrevisaoDetalhe>(`/previsoes-receita/${toValue(id)}`),
    enabled: () => toValue(id) !== null,
  })
}

export function useComparativo(filtro: MaybeRefOrGetter<FiltroPrevisao>) {
  const params = computed(() => parametros(toValue(filtro)))
  return useQuery({
    queryKey: ['previsoes', 'comparativo', params],
    queryFn: () => getJson<Comparativo>(`/previsoes-receita/comparativo?${params.value}`),
  })
}

export function useIncluirPrevisao() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (nova: NovaPrevisao) => postJson<Previsao>('/previsoes-receita', nova),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['previsoes'] }),
  })
}

/** Exclui a previsão com as revisões dela: a API só aceita do Administrador Geral, com justificativa. */
export function useExcluirPrevisao() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => deleteJson(`/previsoes-receita/${id}`),
    onSuccess: (_, id) => {
      cliente.removeQueries({ queryKey: ['previsoes', 'detalhe', id] })
      return cliente.invalidateQueries({ queryKey: ['previsoes'] })
    },
  })
}

export function useRevisarPrevisao() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ id, revisao }: { id: number; revisao: NovaRevisao }) =>
      postJson<PrevisaoDetalhe>(`/previsoes-receita/${id}/revisoes`, revisao),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['previsoes'] }),
  })
}

export function useComparativoMensal(filtro: MaybeRefOrGetter<FiltroPrevisao>) {
  const params = computed(() => parametros(toValue(filtro)))
  return useQuery({
    queryKey: ['previsoes', 'comparativo-mensal', params],
    queryFn: () => getJson<ComparativoMensal>(`/previsoes-receita/comparativo-mensal?${params.value}`),
  })
}

export function useMeses(exercicio: MaybeRefOrGetter<number | null>) {
  return useQuery({
    queryKey: ['meses-receita', exercicio],
    queryFn: () => getJson<SituacaoMes[]>(`/meses-receita?exercicio=${toValue(exercicio)}`),
    enabled: () => !!toValue(exercicio),
  })
}

export function useDefinirMes() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ exercicio, mes, fechado, motivo }: { exercicio: number; mes: number; fechado: boolean; motivo?: string }) =>
      putJson<SituacaoMes[]>(`/meses-receita/${exercicio}/${mes}`, motivo ? { fechado, motivo } : { fechado }, null),
    onSuccess: () => {
      cliente.invalidateQueries({ queryKey: ['meses-receita'] })
      cliente.invalidateQueries({ queryKey: ['previsoes'] })
    },
  })
}

/** Divide um total em 12 meses iguais; os centavos que sobram vão para dezembro. */
export function distribuir(total: number, fechados: number[] = []): number[] {
  const abertos = Array.from({ length: 12 }, (_, i) => i + 1).filter((m) => !fechados.includes(m))
  const valores = Array<number>(12).fill(0)
  if (abertos.length === 0) return valores
  const centavos = Math.round(total * 100)
  const parte = Math.floor(centavos / abertos.length)
  abertos.forEach((m) => (valores[m - 1] = parte / 100))
  const ultimo = abertos[abertos.length - 1]!
  valores[ultimo - 1] = (centavos - parte * (abertos.length - 1)) / 100
  return valores
}

/** Lista de exercícios para os filtros: do ano seguinte até 2012. */
export function exercicios(): number[] {
  const atual = new Date().getFullYear()
  return Array.from({ length: atual + 2 - 2012 }, (_, i) => atual + 1 - i)
}

export function formatarPercentual(p: number | null): string {
  return p === null ? '—' : `${p.toLocaleString('pt-BR', { minimumFractionDigits: 1, maximumFractionDigits: 1 })}%`
}
