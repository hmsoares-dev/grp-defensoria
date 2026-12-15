import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, type MaybeRefOrGetter, toValue } from 'vue'
import { getJson, postJson } from '../../api/cliente'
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
  valorInicial: number
  atoLoa: string | null
}

export interface NovaRevisao {
  dataRevisao: string
  valorRevisado: number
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

export function useRevisarPrevisao() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ id, revisao }: { id: number; revisao: NovaRevisao }) =>
      postJson<PrevisaoDetalhe>(`/previsoes-receita/${id}/revisoes`, revisao),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['previsoes'] }),
  })
}

/** Lista de exercícios para os filtros: do ano seguinte até 2012. */
export function exercicios(): number[] {
  const atual = new Date().getFullYear()
  return Array.from({ length: atual + 2 - 2012 }, (_, i) => atual + 1 - i)
}

export function formatarPercentual(p: number | null): string {
  return p === null ? '—' : `${p.toLocaleString('pt-BR', { minimumFractionDigits: 1, maximumFractionDigits: 1 })}%`
}
