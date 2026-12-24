import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, type MaybeRefOrGetter, toValue } from 'vue'
import { getJson, postJson, putJson } from '../../api/cliente'
import type { FornecedorRef, RefApoio } from '../contratos/contratos'
import type { OrigemExecucao } from '../contratos/execucao'

/** Módulo Despesa sem contrato: mesma estrutura da tela do sistema atual (/despesa/despesaSemContrato). */

export type SituacaoDespesa = 'EM_EXECUCAO' | 'ENCERRADA'

export const SITUACOES_DESPESA: Record<SituacaoDespesa, string> = {
  EM_EXECUCAO: 'Em execução',
  ENCERRADA: 'Encerrada',
}

export interface DespesaResumo {
  id: number
  unidadeGestora: { id: number; codigo: string; nome: string }
  processoAdministrativo: string
  processoPagamento: string | null
  fornecedores: FornecedorRef[]
  classificacao: RefApoio | null
  situacao: SituacaoDespesa
  objeto: string
  empenhado: number
  centrosCusto: RefApoio[]
  alteradoEm: string
  alteradoPor: string
}

export interface Despesa {
  id: number
  unidadeGestora: { id: number; codigo: string; nome: string }
  processoAdministrativo: string
  processoPagamento: string | null
  situacao: SituacaoDespesa
  objeto: string
  justificativa: string | null
  classificacao: RefApoio | null
  fornecedores: FornecedorRef[]
  centrosCusto: RefApoio[]
  empenhado: number
  criadoEm: string
  criadoPor: string
  alteradoEm: string
  alteradoPor: string
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export interface DadosDespesa {
  unidadeGestoraId: number | null
  processoAdministrativo: string
  processoPagamento: string | null
  situacao: SituacaoDespesa
  objeto: string
  justificativa: string | null
  classificacaoId: number | null
  fornecedorIds: number[]
  centroCustoIds: number[]
}

export function dadosDaDespesa(d: Despesa): DadosDespesa {
  return {
    unidadeGestoraId: d.unidadeGestora.id,
    processoAdministrativo: d.processoAdministrativo,
    processoPagamento: d.processoPagamento,
    situacao: d.situacao,
    objeto: d.objeto,
    justificativa: d.justificativa,
    classificacaoId: d.classificacao?.id ?? null,
    fornecedorIds: d.fornecedores.map((f) => f.id),
    centroCustoIds: d.centrosCusto.map((c) => c.id),
  }
}

export function origemDaDespesa(d: Despesa): OrigemExecucao {
  return {
    base: `/despesas-sem-contrato/${d.id}`,
    tipo: 'despesa',
    unidadeGestora: d.unidadeGestora,
    fornecedores: d.fornecedores,
    processoAdministrativo: d.processoAdministrativo,
    aberto: d.situacao === 'EM_EXECUCAO',
  }
}

export interface FiltrosDespesa {
  unidadeGestoraId: number | null
  fornecedor: string | null
  processo: string | null
  situacao: SituacaoDespesa[]
  classificacaoId: number | null
  centroCustoId: number | null
}

export function filtrosVazios(): FiltrosDespesa {
  return {
    unidadeGestoraId: null,
    fornecedor: null,
    processo: null,
    situacao: ['EM_EXECUCAO'],
    classificacaoId: null,
    centroCustoId: null,
  }
}

export function parametros(f: FiltrosDespesa): string {
  const p = new URLSearchParams()
  if (f.unidadeGestoraId) p.set('unidadeGestoraId', String(f.unidadeGestoraId))
  if (f.fornecedor?.trim()) p.set('fornecedor', f.fornecedor.trim())
  if (f.processo?.trim()) p.set('processo', f.processo.trim())
  f.situacao.forEach((s) => p.append('situacao', s))
  if (f.classificacaoId) p.set('classificacaoId', String(f.classificacaoId))
  if (f.centroCustoId) p.set('centroCustoId', String(f.centroCustoId))
  const s = p.toString()
  return s ? `?${s}` : ''
}

export function useDespesas(filtros: MaybeRefOrGetter<FiltrosDespesa>) {
  const qs = computed(() => parametros(toValue(filtros)))
  return useQuery({
    queryKey: ['despesas', 'pesquisa', qs],
    queryFn: () => getJson<DespesaResumo[]>(`/despesas-sem-contrato${qs.value}`),
  })
}

export function useDespesa(id: MaybeRefOrGetter<number | null>) {
  return useQuery({
    queryKey: ['despesas', id],
    queryFn: () => getJson<Despesa>(`/despesas-sem-contrato/${toValue(id)}`),
    enabled: () => !!toValue(id),
  })
}

export function useSalvarDespesa() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ id, versao, dados }: { id: number | null; dados: DadosDespesa; versao: string | null }) =>
      id ? putJson<Despesa>(`/despesas-sem-contrato/${id}`, dados, versao) : postJson<Despesa>('/despesas-sem-contrato', dados),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['despesas'] }),
  })
}
