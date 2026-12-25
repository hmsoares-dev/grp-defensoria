import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, type MaybeRefOrGetter, toValue } from 'vue'
import { getJson, postJson, putJson } from '../../api/cliente'

export interface Ref {
  id: number
  codigo: string
  descricao: string
}

export interface UnidadeGestora {
  id: number
  codigo: string
  nome: string
  sigla?: string | null
}

/** Módulo que vai usar a lista: só vêm as UGs liberadas para ele no módulo Tabelas. */
export type UsoUnidadeGestora = 'receita' | 'orcamento' | 'contratos'


export type TipoDocumento = 'GUIA' | 'DEPOSITO' | 'TED' | 'PIX' | 'GARE' | 'OUTRO'
export type Situacao = 'REGISTRADA' | 'CONFERIDA' | 'ESTORNADA' | 'EXCLUIDA'

export const TIPOS_DOCUMENTO: Record<TipoDocumento, string> = {
  DEPOSITO: 'Depósito',
  TED: 'TED',
  PIX: 'PIX',
  GUIA: 'Guia',
  GARE: 'GARE',
  OUTRO: 'Outro',
}

export const SITUACOES: Record<Situacao, string> = {
  REGISTRADA: 'Registrada',
  CONFERIDA: 'Conferida',
  ESTORNADA: 'Estornada',
  EXCLUIDA: 'Excluída',
}

export interface Arrecadacao {
  id: number
  unidadeGestora: Ref
  exercicio: number
  competencia: number
  dataCredito: string
  natureza: Ref
  fonte: Ref
  valor: number
  tipoDocumento: TipoDocumento
  numeroDocumento: string | null
  historico: string | null
  origem: string
  situacao: Situacao
  estornadoEm: string | null
  estornadoPor: string | null
  motivoEstorno: string | null
  criadoEm: string
  criadoPor: string
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export interface Pagina {
  itens: Arrecadacao[]
  total: number
  pagina: number
  tamanho: number
  totalValor: number
}

/** Item do histórico de exclusões: o lançamento como estava e quem o excluiu. */
export interface Exclusao {
  lancamento: Arrecadacao
  situacaoAnterior: Situacao
  excluidoEm: string
  excluidoPor: string
  motivo: string
}

export interface PaginaExclusoes {
  itens: Exclusao[]
  total: number
  pagina: number
  tamanho: number
}

export interface Filtro {
  unidadeGestoraId?: number | null
  inicio?: string | null
  fim?: string | null
  naturezaId?: number | null
  fonteId?: number | null
  situacao?: Situacao | null
  pagina: number
}

export interface NovaArrecadacao {
  unidadeGestoraId: number
  dataCredito: string
  competencia: number
  naturezaId: number
  fonteId: number
  valor: number
  tipoDocumento: TipoDocumento
  numeroDocumento: string
  historico: string
  /** A pessoa já viu o aviso de receita parecida e quer gravar assim mesmo. */
  confirmarRepetida?: boolean
}

/**
 * UGs ativas. Sem "modulo": todas (filtros de pesquisa). Com "modulo": só as liberadas para ele
 * (telas de inclusão), conforme o cadastro do módulo Tabelas.
 */
export function useUnidadesGestoras(modulo?: UsoUnidadeGestora) {
  const caminho = modulo ? `/unidades-gestoras?modulo=${modulo}` : '/unidades-gestoras'
  return useQuery({ queryKey: ['unidades-gestoras', modulo ?? 'todas'], queryFn: () => getJson<UnidadeGestora[]>(caminho) })
}

export function useNaturezas() {
  return useQuery({ queryKey: ['/naturezas-receita'], queryFn: () => getJson<Ref[]>('/naturezas-receita') })
}

export interface Fonte extends Ref {
  ativa?: boolean
}

export function useFontes() {
  return useQuery({ queryKey: ['/fontes-recurso'], queryFn: () => getJson<Fonte[]>('/fontes-recurso') })
}

/** Fontes para escolher em registros novos: as desativadas em Tabelas ficam de fora. */
export function fontesAtivas(fontes: Fonte[] | undefined) {
  return fontes?.filter((f) => f.ativa !== false)
}

export function parametrosPesquisa(filtro: Filtro): string {
  const params = new URLSearchParams()
  Object.entries(filtro).forEach(([chave, valor]) => {
    if (valor !== undefined && valor !== null && valor !== '') params.set(chave, String(valor))
  })
  params.set('tamanho', '20')
  return params.toString()
}

export function usePesquisaArrecadacoes(filtro: MaybeRefOrGetter<Filtro>) {
  const params = computed(() => parametrosPesquisa(toValue(filtro)))
  return useQuery({
    queryKey: ['arrecadacoes', params],
    queryFn: () => getJson<Pagina>(`/arrecadacoes?${params.value}`),
  })
}

export function useRegistrarArrecadacao() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (nova: NovaArrecadacao) => postJson<Arrecadacao>('/arrecadacoes', nova),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['arrecadacoes'] }),
  })
}

/** Correção de receita já lançada: a API só aceita do Administrador Geral, com justificativa. */
export function useAlterarArrecadacao() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ id, versao, dados }: { id: number; versao: string; dados: NovaArrecadacao }) =>
      putJson<Arrecadacao>(`/arrecadacoes/${id}`, dados, versao),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['arrecadacoes'] }),
  })
}

export function useEstornarArrecadacao() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ id, motivo }: { id: number; motivo: string }) =>
      postJson<Arrecadacao>(`/arrecadacoes/${id}/estorno`, { motivo }),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['arrecadacoes'] }),
  })
}

export function useExcluirArrecadacao() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ id, motivo }: { id: number; motivo: string }) =>
      postJson<void>(`/arrecadacoes/${id}/exclusao`, { motivo }),
    onSuccess: () => {
      cliente.invalidateQueries({ queryKey: ['arrecadacoes'] })
      cliente.invalidateQueries({ queryKey: ['exclusoes'] })
    },
  })
}

export function useExclusoes(pagina: MaybeRefOrGetter<number>) {
  return useQuery({
    queryKey: ['exclusoes', pagina],
    queryFn: () => getJson<PaginaExclusoes>(`/arrecadacoes/exclusoes?pagina=${toValue(pagina)}&tamanho=20`),
  })
}

/** Opção de q-select a partir de um registro de classificação. */
export function opcoes<T extends { id: number; codigo: string }>(itens: T[] | undefined, texto: (i: T) => string) {
  return (itens ?? []).map((i) => ({ value: i.id, label: `${i.codigo} - ${texto(i)}` }))
}
