import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { type MaybeRefOrGetter, toValue } from 'vue'
import { deleteJson, getJson, postJson, putJson } from '../../api/cliente'
import { useAcesso } from '../inicio/usuario'

/** Incluir e alterar nas tabelas exige "Consulta, inclusão e alteração" no módulo Tabelas (a API confere de novo). */
export function usePodeAlterarTabelas() {
  return useAcesso('tabelas').editar
}

/** Excluir registros das tabelas exige acesso completo ao módulo (perfil padrão: Administrador). */
export function usePodeExcluirTabelas() {
  return useAcesso('tabelas').completo
}

// ---------- Tabelas simples (réplica do menu Cadastros do sistema atual) ----------

export type TipoTabela =
  | 'MODULO'
  | 'STATUS'
  | 'TIPO_CONTA'
  | 'TIPO_CENTRO_CUSTO'
  | 'TIPO_CERTIDAO_FORNECEDOR'
  | 'TIPO_ASSUNTO_CONTATO'
  | 'CATEGORIA_PARCERIA'
  | 'SETOR_PARCERIA'
  | 'EVENTO_PAGAMENTO'

export const TIPOS_TABELA: Record<
  TipoTabela,
  { titulo: string; singular: string; rota: string; icone: string; explicacao?: string }
> = {
  MODULO: {
    titulo: 'Módulos para status e vigência',
    singular: 'módulo',
    rota: '/tabelas/modulos',
    icone: 'sym_r_widgets',
    explicacao:
      'Opções do campo “Módulo” nas tabelas Status e Períodos de vigência. Não é a lista de módulos do GRP: incluir um item aqui não cria módulo nem dá acesso a ninguém.',
  },
  STATUS: {
    titulo: 'Status',
    singular: 'status',
    rota: '/tabelas/status',
    icone: 'sym_r_toggle_on',
    explicacao:
      'Lista trazida do sistema antigo, só para consulta. Contratos, Atas e Despesas usam as situações próprias do GRP, que não mudam por aqui.',
  },
  TIPO_CONTA: { titulo: 'Tipos de conta', singular: 'tipo de conta', rota: '/tabelas/tipos-conta', icone: 'sym_r_account_balance_wallet' },
  TIPO_CENTRO_CUSTO: {
    titulo: 'Tipos de centro de custo',
    singular: 'tipo de centro de custo',
    rota: '/tabelas/tipos-centro-custo',
    icone: 'sym_r_domain',
  },
  TIPO_CERTIDAO_FORNECEDOR: {
    titulo: 'Tipos de certidão de fornecedor',
    singular: 'tipo de certidão',
    rota: '/tabelas/tipos-certidao',
    icone: 'sym_r_verified',
  },
  TIPO_ASSUNTO_CONTATO: {
    titulo: 'Tipos de assunto de contato',
    singular: 'tipo de assunto',
    rota: '/tabelas/tipos-assunto-contato',
    icone: 'sym_r_contact_mail',
  },
  CATEGORIA_PARCERIA: {
    titulo: 'Categorias de parceria',
    singular: 'categoria de parceria',
    rota: '/tabelas/categorias-parceria',
    icone: 'sym_r_handshake',
  },
  SETOR_PARCERIA: { titulo: 'Setores de parceria', singular: 'setor de parceria', rota: '/tabelas/setores-parceria', icone: 'sym_r_hub' },
  EVENTO_PAGAMENTO: { titulo: 'Eventos de pagamento', singular: 'evento de pagamento', rota: '/tabelas/eventos-pagamento', icone: 'sym_r_event' },
}

export interface ItemTabela {
  id: number
  tipo: TipoTabela
  codigo: string | null
  descricao: string
  moduloId: number | null
  ativo: boolean
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export interface DadosItemTabela {
  codigo: string
  descricao: string
  moduloId: number | null
  ativo: boolean
}

export function useItensTabela(tipo: MaybeRefOrGetter<TipoTabela>) {
  return useQuery({
    queryKey: ['tabelas', 'itens', tipo],
    queryFn: () => getJson<ItemTabela[]>(`/tabelas/itens?tipo=${toValue(tipo)}`),
  })
}

export function useSalvarItemTabela() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ id, versao, tipo, dados }: { id: number | null; tipo: TipoTabela; dados: DadosItemTabela; versao: string | null }) =>
      id == null
        ? postJson<ItemTabela>('/tabelas/itens', { tipo, codigo: dados.codigo, descricao: dados.descricao, moduloId: dados.moduloId })
        : putJson<ItemTabela>(`/tabelas/itens/${id}`, dados, versao),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['tabelas', 'itens'] }),
  })
}

// ---------- Cadastros com mais campos ----------

/** Lista e grava um cadastro do módulo Tabelas (contas, períodos, assinantes...). */
function cadastro<T, D>(caminho: string) {
  const chave = ['tabelas', caminho]
  return {
    useLista: () => useQuery({ queryKey: chave, queryFn: () => getJson<T[]>(`/tabelas/${caminho}`) }),
    useSalvar: () => {
      const cliente = useQueryClient()
      return useMutation({
        mutationFn: ({ id, versao, dados }: { id: number | null; dados: D; versao: string | null }) =>
          id == null ? postJson<T>(`/tabelas/${caminho}`, dados) : putJson<T>(`/tabelas/${caminho}/${id}`, dados, versao),
        onSuccess: () => cliente.invalidateQueries({ queryKey: ['tabelas'] }),
      })
    },
  }
}

export interface Conta {
  id: number
  codigo: string
  descricao: string
  naturezaDespesaId: number | null
  naturezaDespesa: string | null
  tipoContaId: number
  tipoConta: string | null
  contaSubstituidaId: number | null
  contaSubstituida: string | null
  inicio: string
  ativa: boolean
  observacao: string | null
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export interface DadosConta {
  descricao: string
  naturezaDespesaId: number | null
  tipoContaId: number | null
  contaSubstituidaId: number | null
  inicio: string | null
  ativa: boolean
  observacao: string
}

const contas = cadastro<Conta, { codigo: string; dados: DadosConta } | DadosConta>('contas')
export const useContas = contas.useLista
export const useSalvarConta = contas.useSalvar

export interface PeriodoVigencia {
  id: number
  moduloId: number
  modulo: string | null
  diasDe: number
  diasAte: number
  emails: string[]
  ativo: boolean
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export interface DadosPeriodo {
  moduloId: number | null
  diasDe: number | null
  diasAte: number | null
  emails: string
  ativo: boolean
}

const periodos = cadastro<PeriodoVigencia, DadosPeriodo>('periodos-vigencia')
export const usePeriodosVigencia = periodos.useLista
export const useSalvarPeriodo = periodos.useSalvar

export interface AssinanteAr {
  id: number
  unidadeGestoraId: number
  unidadeGestora: string | null
  nome: string
  cargo: string
  inicio: string
  fim: string | null
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export interface DadosAssinante {
  unidadeGestoraId: number | null
  nome: string
  cargo: string
  inicio: string | null
  fim: string | null
}

const assinantes = cadastro<AssinanteAr, DadosAssinante>('assinantes-ar')
export const useAssinantesAr = assinantes.useLista
export const useSalvarAssinante = assinantes.useSalvar

export interface SubstituicaoAr {
  id: number
  assinanteId: number
  assinante: string | null
  unidadeGestora: string | null
  nome: string
  cargo: string
  inicio: string
  fim: string
  motivo: string | null
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export interface DadosSubstituicao {
  assinanteId: number | null
  nome: string
  cargo: string
  inicio: string | null
  fim: string | null
  motivo: string
}

const substituicoes = cadastro<SubstituicaoAr, DadosSubstituicao>('substituicoes-ar')
export const useSubstituicoesAr = substituicoes.useLista
export const useSalvarSubstituicao = substituicoes.useSalvar

export interface ParFiltro {
  fonteId: number
  fonteCodigo: string
  fonteDescricao: string
  naturezaId: number
  naturezaCodigo: string
  naturezaDescricao: string
}

export interface FiltroReceita {
  id: number
  nome: string
  ativo: boolean
  pares: ParFiltro[]
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export interface DadosFiltro {
  nome: string
  ativo: boolean
  pares: { fonteId: number; naturezaId: number }[]
}

const filtros = cadastro<FiltroReceita, DadosFiltro>('filtros-receita')
export const useFiltrosReceita = filtros.useLista
export const useSalvarFiltro = filtros.useSalvar

export function useExcluirFiltro() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => deleteJson(`/tabelas/filtros-receita/${id}`),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['tabelas', 'filtros-receita'] }),
  })
}

/** 2026-01-31 -> 31/01/2026 */
export function data(iso: string | null): string {
  return iso ? iso.split('-').reverse().join('/') : ''
}
