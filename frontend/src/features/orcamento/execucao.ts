import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, type MaybeRefOrGetter, toValue } from 'vue'
import { deleteJson, getJson, postJson, putJson } from '../../api/cliente'
import type { Ref } from '../receita/arrecadacao'

/** Execução orçamentária: saldo das dotações, créditos adicionais e remanejamentos. */

export type TipoAlteracao = 'SUPLEMENTAR' | 'ESPECIAL' | 'EXTRAORDINARIO' | 'REMANEJAMENTO'
export type RecursoAlteracao = 'SUPERAVIT_FINANCEIRO' | 'EXCESSO_ARRECADACAO' | 'ANULACAO_DOTACOES' | 'OPERACAO_CREDITO'
export type SituacaoAlteracao = 'RASCUNHO' | 'EFETIVADA'
export type OperacaoAlteracao = 'ACRESCIMO' | 'REDUCAO'

export const TIPOS_ALTERACAO: Record<TipoAlteracao, { nome: string; ajuda: string }> = {
  SUPLEMENTAR: {
    nome: 'Crédito suplementar',
    ajuda: 'Reforça dotações que já existem na LOA. Precisa indicar o recurso que cobre o crédito.',
  },
  ESPECIAL: {
    nome: 'Crédito especial',
    ajuda: 'Cria dotação nova, para despesa sem dotação na LOA. Precisa de autorização em lei e do recurso.',
  },
  EXTRAORDINARIO: {
    nome: 'Crédito extraordinário',
    ajuda: 'Despesa urgente e imprevisível (calamidade, por exemplo). Pode reforçar ou criar dotação.',
  },
  REMANEJAMENTO: {
    nome: 'Remanejamento',
    ajuda: 'Tira valor de dotações e põe em outras (remanejamento, transposição ou transferência). Reduções = acréscimos.',
  },
}

export const RECURSOS: Record<RecursoAlteracao, string> = {
  SUPERAVIT_FINANCEIRO: 'Superávit financeiro do exercício anterior',
  EXCESSO_ARRECADACAO: 'Excesso de arrecadação',
  ANULACAO_DOTACOES: 'Anulação de dotações',
  OPERACAO_CREDITO: 'Operação de crédito',
}

export const SITUACOES_ALTERACAO: Record<SituacaoAlteracao, string> = {
  RASCUNHO: 'Rascunho',
  EFETIVADA: 'Efetivada',
}

export const TIPOS_ATO = ['Decreto', 'Resolução', 'Ato Normativo', 'Portaria', 'Lei']

/** Valores de uma dotação. Atualizada = inicial + suplementado − reduzido; disponível = atualizada − empenhado. */
export interface Valores {
  inicial: number
  suplementado: number
  reduzido: number
  atualizada: number
  empenhado: number
  liquidado: number
  pago: number
  disponivel: number
}

export interface DotacaoResumo {
  id: number | null
  unidadeGestora: Ref
  programaTrabalho: string
  funcao: Ref
  subfuncao: Ref
  programa: Ref
  acao: Ref
  natureza: Ref
  fonte: Ref
  /** Número da alteração (crédito especial) que criou a dotação; null se veio da LOA. */
  criadaPorAlteracao: number | null
}

export interface SaldoDotacao {
  dotacao: DotacaoResumo
  valores: Valores
}

export interface Movimento {
  alteracaoId: number
  numero: number
  tipo: TipoAlteracao
  ato: string | null
  dataAto: string | null
  operacao: OperacaoAlteracao
  valor: number
  efetivadaEm: string
}

export interface EmpenhoDaDotacao {
  id: number
  numero: string
  dataEmissao: string
  origem: 'CONTRATO' | 'ATA' | 'DESPESA'
  origemId: number
  descricaoOrigem: string
  fornecedor: string
  valor: number
  liquidado: number
  pago: number
}

export interface DetalheDotacao {
  saldo: SaldoDotacao
  movimentos: Movimento[]
  empenhos: EmpenhoDaDotacao[]
}

export interface ItemAlteracao {
  id: number
  operacao: OperacaoAlteracao
  dotacaoNova: boolean
  dotacao: DotacaoResumo
  valor: number
  /** Valores atuais da dotação (só em rascunho e para dotação existente). */
  saldoAtual: Valores | null
}

export interface DadosAlteracao {
  tipo: TipoAlteracao
  recurso: RecursoAlteracao | null
  tipoAto: string | null
  numeroAto: string | null
  dataAto: string | null
  dataPublicacao: string | null
  justificativa: string | null
}

export interface Alteracao extends DadosAlteracao {
  /** Por que foi efetivada trocando a fonte de recurso (nula quando as fontes batem). */
  justificativaFontes: string | null
  id: number
  exercicio: number
  numero: number
  situacao: SituacaoAlteracao
  efetivadaEm: string | null
  efetivadaPor: string | null
  totalAcrescimos: number
  totalReducoes: number
  itens: ItemAlteracao[]
  criadoEm: string
  criadoPor: string
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export interface NovoItem {
  operacao: OperacaoAlteracao
  dotacaoId?: number
  unidadeGestoraId?: number
  funcaoId?: number
  subfuncaoId?: number
  programaId?: number
  acaoId?: number
  naturezaId?: number
  fonteId?: number
  valor: number
}

export interface FiltroSaldo {
  unidadeGestoraId: number | null
  naturezaId: number | null
  fonteId: number | null
}

export function useSaldos(exercicio: MaybeRefOrGetter<number | null>, filtro: MaybeRefOrGetter<FiltroSaldo>) {
  const params = computed(() => {
    const f = toValue(filtro)
    const p = new URLSearchParams()
    if (f.unidadeGestoraId) p.set('unidadeGestoraId', String(f.unidadeGestoraId))
    if (f.naturezaId) p.set('naturezaId', String(f.naturezaId))
    if (f.fonteId) p.set('fonteId', String(f.fonteId))
    const s = p.toString()
    return s ? `?${s}` : ''
  })
  return useQuery({
    queryKey: ['loas', exercicio, 'saldos', params],
    queryFn: () => getJson<{ itens: SaldoDotacao[]; totais: Valores }>(`/loas/${toValue(exercicio)}/saldos${params.value}`),
    enabled: computed(() => !!toValue(exercicio)),
  })
}

export function useDetalheDotacao(id: MaybeRefOrGetter<number | null>) {
  return useQuery({
    queryKey: ['dotacoes', id, 'saldo'],
    queryFn: () => getJson<DetalheDotacao>(`/dotacoes/${toValue(id)}/saldo`),
    enabled: computed(() => !!toValue(id)),
  })
}

export function useAlteracoes(exercicio: MaybeRefOrGetter<number | null>) {
  return useQuery({
    queryKey: ['loas', exercicio, 'alteracoes'],
    queryFn: () => getJson<Alteracao[]>(`/loas/${toValue(exercicio)}/alteracoes`),
    enabled: computed(() => !!toValue(exercicio)),
  })
}

export function useAlteracao(id: MaybeRefOrGetter<number | null>) {
  return useQuery({
    queryKey: ['alteracoes', id],
    queryFn: () => getJson<Alteracao>(`/alteracoes-orcamentarias/${toValue(id)}`),
    enabled: computed(() => !!toValue(id)),
  })
}

/** Toda mudança em alteração mexe em saldos e listas: invalida LOAs, dotações e alterações. */
function useMutacao<A, R>(fn: (a: A) => Promise<R>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: fn,
    onSuccess: (resultado) => {
      if (resultado && typeof resultado === 'object' && 'id' in resultado && 'itens' in resultado) {
        cliente.setQueryData(['alteracoes', (resultado as unknown as Alteracao).id], resultado)
      }
      cliente.invalidateQueries({ queryKey: ['loas'] })
      cliente.invalidateQueries({ queryKey: ['dotacoes'] })
      cliente.invalidateQueries({ queryKey: ['alteracoes'] })
    },
  })
}

export const useCriarAlteracao = () =>
  useMutacao(({ exercicio, dados }: { exercicio: number; dados: DadosAlteracao }) =>
    postJson<Alteracao>(`/loas/${exercicio}/alteracoes`, dados),
  )
export const useSalvarAlteracao = () =>
  useMutacao(({ id, versao, dados }: { id: number; dados: DadosAlteracao; versao: string | null }) => putJson<Alteracao>(`/alteracoes-orcamentarias/${id}`, dados, versao))
export const useExcluirAlteracao = () => useMutacao((id: number) => deleteJson(`/alteracoes-orcamentarias/${id}`))
export const useEfetivarAlteracao = () =>
  useMutacao(({ id, justificativaFontes = null }: { id: number; justificativaFontes?: string | null }) =>
    postJson<Alteracao>(`/alteracoes-orcamentarias/${id}/efetivacao`, { justificativaFontes }),
  )
/** Só o Administrador Geral: o crédito efetivado volta a rascunho e sai do saldo das dotações. */
export const useReabrirAlteracao = () => useMutacao((id: number) => postJson<Alteracao>(`/alteracoes-orcamentarias/${id}/reabertura`, {}))
export const useIncluirItem = () =>
  useMutacao(({ id, item }: { id: number; item: NovoItem }) => postJson<Alteracao>(`/alteracoes-orcamentarias/${id}/itens`, item))
export const useAlterarItem = () =>
  useMutacao(({ id, versao, itemId, valor }: { id: number; versao: string; itemId: number; valor: number }) =>
    putJson<Alteracao>(`/alteracoes-orcamentarias/${id}/itens/${itemId}`, { valor }, versao),
  )
export const useExcluirItem = () =>
  useMutacao(({ id, itemId }: { id: number; itemId: number }) => deleteJson(`/alteracoes-orcamentarias/${id}/itens/${itemId}`))

/** Descrição curta de uma dotação: "420101 · 04.122.4830.5830 · 3.3.90.30 · fonte 001.001.001". */
export function descricaoDotacao(d: DotacaoResumo): string {
  return `${d.unidadeGestora.codigo} · ${d.programaTrabalho} · ${d.natureza.codigo} · fonte ${d.fonte.codigo}`
}
