import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, type MaybeRefOrGetter, toValue } from 'vue'
import { deleteJson, getJson, postJson, putJson } from '../../api/cliente'
import type { Ref } from '../receita/arrecadacao'

export type TipoClassificacaoDespesa = 'FUNCAO' | 'SUBFUNCAO' | 'PROGRAMA' | 'ACAO' | 'NATUREZA'

/** Nome, formato do código e rota de cada tabela de classificação da despesa. */
export const TIPOS_DESPESA: Record<
  TipoClassificacaoDespesa,
  { titulo: string; singular: string; formato: RegExp; exemplo: string; rota: string }
> = {
  FUNCAO: { titulo: 'Funções', singular: 'função', formato: /^\d{2}$/, exemplo: '00', rota: '/tabelas/funcoes' },
  SUBFUNCAO: { titulo: 'Subfunções', singular: 'subfunção', formato: /^\d{3}$/, exemplo: '000', rota: '/tabelas/subfuncoes' },
  PROGRAMA: { titulo: 'Programas', singular: 'programa', formato: /^\d{4}$/, exemplo: '0000', rota: '/tabelas/programas' },
  ACAO: { titulo: 'Ações', singular: 'ação', formato: /^\d{4}$/, exemplo: '0000', rota: '/tabelas/acoes' },
  NATUREZA: {
    titulo: 'Naturezas de despesa',
    singular: 'natureza de despesa',
    formato: /^\d\.\d\.\d{2}\.\d{2}$/,
    exemplo: '0.0.00.00',
    rota: '/tabelas/naturezas-despesa',
  },
}

export interface ClassificacaoDespesa {
  id: number
  tipo: TipoClassificacaoDespesa
  codigo: string
  descricao: string
  ativa: boolean
}

export type SituacaoLoa = 'EM_ELABORACAO' | 'PUBLICADA'

export const SITUACOES_LOA: Record<SituacaoLoa, string> = {
  EM_ELABORACAO: 'Em elaboração',
  PUBLICADA: 'Publicada',
}

export interface Loa {
  id: number
  exercicio: number
  numeroLei: string | null
  dataLei: string | null
  dataPublicacao: string | null
  observacao: string | null
  situacao: SituacaoLoa
  publicadaEm: string | null
  publicadaPor: string | null
  quantidadeDotacoes: number
  despesaFixada: number
  criadoEm: string
  criadoPor: string
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export interface DadosLei {
  numeroLei: string | null
  dataLei: string | null
  dataPublicacao: string | null
  observacao: string | null
}

export interface Dotacao {
  id: number
  unidadeGestora: Ref
  programaTrabalho: string
  funcao: Ref
  subfuncao: Ref
  programa: Ref
  acao: Ref
  natureza: Ref
  fonte: Ref
  valor: number
  criadoEm: string
  criadoPor: string
  alteradoEm: string | null
  alteradoPor: string | null
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export interface NovaDotacao {
  unidadeGestoraId: number
  funcaoId: number
  subfuncaoId: number
  programaId: number
  acaoId: number
  naturezaId: number
  fonteId: number
  valor: number
}

export interface LinhaResumo {
  codigo: string
  descricao: string
  receitaEstimada: number
  despesaFixada: number
  diferenca: number
}

export interface ReceitaEstimada {
  unidadeGestora: { id: number; codigo: string; nome: string }
  naturezaCodigo: string
  naturezaDescricao: string
  fonte: Ref
  valor: number
}

export interface Resumo {
  exercicio: number
  receitaEstimada: number
  despesaFixada: number
  diferenca: number
  porUnidade: LinhaResumo[]
  porFonte: LinhaResumo[]
  receitas: ReceitaEstimada[]
}

export function useClassificacoesDespesa(tipo: MaybeRefOrGetter<TipoClassificacaoDespesa>) {
  return useQuery({
    queryKey: ['classificacoes-despesa', tipo],
    queryFn: () => getJson<ClassificacaoDespesa[]>(`/classificacoes-despesa?tipo=${toValue(tipo)}`),
  })
}

export function useIncluirClassificacaoDespesa() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (nova: { tipo: TipoClassificacaoDespesa; codigo: string; descricao: string }) =>
      postJson<ClassificacaoDespesa>('/classificacoes-despesa', nova),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['classificacoes-despesa'] }),
  })
}

export function useLoas() {
  return useQuery({ queryKey: ['loas'], queryFn: () => getJson<Loa[]>('/loas') })
}

export function useLoa(exercicio: MaybeRefOrGetter<number>) {
  return useQuery({ queryKey: ['loas', exercicio], queryFn: () => getJson<Loa>(`/loas/${toValue(exercicio)}`) })
}

export function useResumoLoa(exercicio: MaybeRefOrGetter<number>) {
  return useQuery({
    queryKey: ['loas', exercicio, 'resumo'],
    queryFn: () => getJson<Resumo>(`/loas/${toValue(exercicio)}/resumo`),
  })
}

export function useDotacoes(exercicio: MaybeRefOrGetter<number>, unidadeGestoraId: MaybeRefOrGetter<number | null>) {
  const params = computed(() => {
    const ug = toValue(unidadeGestoraId)
    return ug ? `?unidadeGestoraId=${ug}` : ''
  })
  return useQuery({
    queryKey: ['loas', exercicio, 'dotacoes', params],
    queryFn: () => getJson<{ itens: Dotacao[]; total: number }>(`/loas/${toValue(exercicio)}/dotacoes${params.value}`),
  })
}

function useMutacaoLoa<A, R>(fn: (a: A) => Promise<R>) {
  const cliente = useQueryClient()
  return useMutation({ mutationFn: fn, onSuccess: () => cliente.invalidateQueries({ queryKey: ['loas'] }) })
}

export const useCriarLoa = () => useMutacaoLoa((d: DadosLei & { exercicio: number }) => postJson<Loa>('/loas', d))
export const useAlterarLoa = () =>
  useMutacaoLoa(({ exercicio, versao, dados }: { exercicio: number; versao: string; dados: DadosLei }) =>
    putJson<Loa>(`/loas/${exercicio}`, dados, versao))
export const usePublicarLoa = () => useMutacaoLoa((exercicio: number) => postJson<Loa>(`/loas/${exercicio}/publicacao`, {}))
export const useIncluirDotacao = () =>
  useMutacaoLoa(({ exercicio, nova }: { exercicio: number; nova: NovaDotacao }) =>
    postJson<Dotacao>(`/loas/${exercicio}/dotacoes`, nova),
  )
export const useAlterarValorDotacao = () =>
  useMutacaoLoa(({ id, versao, valor }: { id: number; versao: string; valor: number }) =>
    putJson<Dotacao>(`/dotacoes/${id}`, { valor }, versao))
export const useExcluirDotacao = () => useMutacaoLoa((id: number) => deleteJson(`/dotacoes/${id}`))
