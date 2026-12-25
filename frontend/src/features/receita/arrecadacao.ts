import { type QueryClient, useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, type MaybeRefOrGetter, toValue } from 'vue'
import { getJson, postJson, putJson } from '../../api/cliente'
import { MESES } from './formato'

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

export type TipoLancamento = 'RECEITA' | 'TRANSFERENCIA_TESOURO'

export const TIPOS_LANCAMENTO: Record<TipoLancamento, string> = {
  RECEITA: 'Receita arrecadada',
  TRANSFERENCIA_TESOURO: 'Transferência do Tesouro',
}

/** Lançamento que diminui uma receita ou transferência, com data e competência próprias. */
export type TipoMovimento = 'ESTORNO' | 'RESTITUICAO' | 'DEDUCAO'

export function nomeMovimento(tipo: TipoMovimento, lancamento: TipoLancamento) {
  if (tipo === 'RESTITUICAO') return lancamento === 'TRANSFERENCIA_TESOURO' ? 'Devolução ao Tesouro' : 'Restituição'
  return tipo === 'ESTORNO' ? 'Estorno' : 'Dedução'
}

export interface Movimento {
  id: number
  tipo: TipoMovimento
  data: string
  exercicio: number
  competencia: number
  /** Falso quando a regra do sistema mandou só registrar, sem mexer nos totais. */
  diminuiReceita: boolean
  valor: number
  numeroDocumento: string | null
  motivo: string
  registradoPor: string
  registradoEm: string
}

export interface NovoMovimento {
  tipo: TipoMovimento
  data: string
  competencia: number
  valor: number
  numeroDocumento: string | null
  motivo: string
}

export interface PaginaMovimentos {
  itens: { movimento: Movimento; lancamento: Arrecadacao }[]
  total: number
  pagina: number
  tamanho: number
}

export interface Arrecadacao {
  id: number
  tipo: TipoLancamento
  unidadeGestora: Ref
  exercicio: number
  competencia: number
  dataCredito: string
  /** Nula na transferência do Tesouro. */
  natureza: Ref | null
  fonte: Ref
  /** Valor recebido; nunca muda. */
  valor: number
  valorDevolvido: number
  valorLiquido: number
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
  /** Receita líquida: recebido menos devolvido. */
  totalValor: number
  totalRecebido: number
  totalDevolvido: number
  /** Transferências do Tesouro, já sem estornos e devoluções. Não fazem parte da receita. */
  totalTransferencias: number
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
  tipo?: TipoLancamento | null
  unidadeGestoraId?: number | null
  inicio?: string | null
  fim?: string | null
  naturezaId?: number | null
  fonteId?: number | null
  situacao?: Situacao | null
  pagina: number
}

export interface NovaArrecadacao {
  tipo: TipoLancamento
  unidadeGestoraId: number
  dataCredito: string
  competencia: number
  naturezaId: number | null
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

/** Estornos, restituições e deduções pela data deles, com o mesmo filtro da pesquisa. */
export function usePesquisaMovimentos(filtro: MaybeRefOrGetter<Filtro>, ativo: MaybeRefOrGetter<boolean>) {
  const params = computed(() => parametrosPesquisa(toValue(filtro)))
  return useQuery({
    queryKey: ['arrecadacoes', 'movimentos', params],
    queryFn: () => getJson<PaginaMovimentos>(`/arrecadacoes/movimentos?${params.value}`),
    enabled: () => toValue(ativo),
  })
}

export function useMovimentosDe(id: MaybeRefOrGetter<number | null>) {
  return useQuery({
    queryKey: ['arrecadacoes', 'movimentos-de', id],
    queryFn: () => getJson<Movimento[]>(`/arrecadacoes/${toValue(id)}/movimentos`),
    enabled: () => toValue(id) !== null,
  })
}

export function usePesquisaArrecadacoes(filtro: MaybeRefOrGetter<Filtro>) {
  const params = computed(() => parametrosPesquisa(toValue(filtro)))
  return useQuery({
    queryKey: ['arrecadacoes', params],
    queryFn: () => getJson<Pagina>(`/arrecadacoes?${params.value}`),
  })
}

/** O Previsto x realizado também muda quando a receita muda. */
function atualizarReceitas(cliente: QueryClient) {
  cliente.invalidateQueries({ queryKey: ['arrecadacoes'] })
  cliente.invalidateQueries({ queryKey: ['previsoes'] })
}

export function useRegistrarArrecadacao() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (nova: NovaArrecadacao) => postJson<Arrecadacao>('/arrecadacoes', nova),
    onSuccess: () => atualizarReceitas(cliente),
  })
}

/** Correção de receita já lançada: a API só aceita do Administrador Geral, com justificativa. */
export function useAlterarArrecadacao() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ id, versao, dados }: { id: number; versao: string; dados: NovaArrecadacao }) =>
      putJson<Arrecadacao>(`/arrecadacoes/${id}`, dados, versao),
    onSuccess: () => atualizarReceitas(cliente),
  })
}

export function useMovimentarArrecadacao() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ id, dados }: { id: number; dados: NovoMovimento }) =>
      postJson<Arrecadacao>(`/arrecadacoes/${id}/movimentos`, dados),
    onSuccess: () => atualizarReceitas(cliente),
  })
}

export function useExcluirArrecadacao() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ id, motivo }: { id: number; motivo: string }) =>
      postJson<void>(`/arrecadacoes/${id}/exclusao`, { motivo }),
    onSuccess: () => {
      atualizarReceitas(cliente)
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

/** Código da natureza ou, na transferência do Tesouro, o nome dela. */
export function textoNatureza(a: Arrecadacao) {
  return a.natureza?.codigo ?? 'Transferência do Tesouro'
}

/** Mês em que conta nos totais; com o ano, quando não é o da data. */
export function competenciaMovimento(m: Movimento) {
  if (!m.diminuiReceita) return 'Não conta'
  const mes = MESES[m.competencia - 1]?.slice(0, 3) ?? ''
  return Number(m.data.slice(0, 4)) === m.exercicio ? mes : `${mes}/${m.exercicio}`
}

/** Opção de q-select a partir de um registro de classificação. */
export function opcoes<T extends { id: number; codigo: string }>(itens: T[] | undefined, texto: (i: T) => string) {
  return (itens ?? []).map((i) => ({ value: i.id, label: `${i.codigo} - ${texto(i)}` }))
}
