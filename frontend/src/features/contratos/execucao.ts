import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, type MaybeRefOrGetter, toValue } from 'vue'
import { deleteJson, getJson, postJson, putJson } from '../../api/cliente'
import type { Contrato } from './contratos'

/**
 * Execução financeira de um contrato ou de uma despesa sem contrato:
 * empenho, ateste da fatura, nota de lançamento (liquidação), programação de desembolso e pagamento, com os impostos retidos.
 */

/** De onde vem a execução: o que as telas de empenho precisam saber do contrato ou da despesa. */
export interface OrigemExecucao {
  /** Caminho na API, ex.: "/contratos/7" ou "/despesas-sem-contrato/3". */
  base: string
  tipo: 'contrato' | 'despesa'
  unidadeGestora: { id: number; codigo: string; nome: string }
  fornecedores: { id: number; nome: string }[]
  processoAdministrativo: string
  /** Aceita novos empenhos (contrato vigente / despesa em execução). */
  aberto: boolean
}

export function origemDoContrato(c: Contrato): OrigemExecucao {
  return {
    base: `/contratos/${c.id}`,
    tipo: 'contrato',
    unidadeGestora: c.unidadeGestora,
    fornecedores: c.fornecedores,
    processoAdministrativo: c.processoAdministrativo,
    aberto: c.situacao === 'AGUARDANDO_ORDEM_SERVICO' || c.situacao === 'EM_EXECUCAO',
  }
}

export interface DotacaoEmpenho {
  id: number
  programaTrabalho: string
  acao: string
  natureza: string
  naturezaDescricao: string
  fonte: string
  fonteDescricao: string
  valor: number
  empenhado: number
  saldo: number
}

/** Reforço, anulação, estorno ou cancelamento: muda o valor vigente e fica no histórico do documento. */
export type TipoMovimento = 'REFORCO' | 'ANULACAO' | 'ESTORNO' | 'CANCELAMENTO'

export interface MovimentoExecucao {
  id: number
  tipo: TipoMovimento
  data: string
  numero: string | null
  valor: number
  /** Meses atingidos (só no empenho). */
  meses: Record<string, number>
  motivo: string
  registradoPor: string
  registradoEm: string
}

/** Valor do documento antes dos movimentos. */
export function valorOriginal(valorVigente: number, movimentos: MovimentoExecucao[]): number {
  const saldo = movimentos.reduce((s, m) => s + (m.tipo === 'REFORCO' ? m.valor : -m.valor), 0)
  return Math.round((valorVigente - saldo) * 100) / 100
}

export interface Empenho {
  id: number
  unidadeGestora: { id: number; codigo: string; nome: string }
  ano: number
  numero: string
  numeroFormatado: string
  dataEmissao: string
  dotacao: DotacaoEmpenho | null
  dotacaoExcedida: boolean
  fornecedorId: number
  fornecedor: string
  processo: string | null
  notaReserva: string | null
  valor: number
  meses: Record<string, number>
  liquidadoPorMes: Record<string, number>
  liquidado: number
  pago: number
  observacao: string | null
  alteradoEm: string
  alteradoPor: string
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
  movimentos: MovimentoExecucao[]
}

export interface NotaLancamento {
  id: number
  /** Fatura atestada que a nota liquida. */
  atesteId: number | null
  fatura: string | null
  /** A regra pedia o ateste antes e a nota não tem fatura atestada. */
  semAteste: boolean
  empenhoId: number
  empenho: string
  ano: number
  numero: string
  numeroFormatado: string
  data: string
  mesReferencia: number
  valor: number
  programado: number
  observacao: string | null
  alteradoEm: string
  alteradoPor: string
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
  movimentos: MovimentoExecucao[]
}

export interface ProgramacaoDesembolso {
  id: number
  /** Fatura da nota de lançamento: é a que se paga. */
  atesteId: number | null
  notaLancamentoId: number
  notaLancamento: string
  empenho: string
  ano: number
  numero: string
  numeroFormatado: string
  data: string
  valor: number
  pago: number
  observacao: string | null
  alteradoEm: string
  alteradoPor: string
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
  movimentos: MovimentoExecucao[]
}

export type TipoDocumentoPagamento = 'NOTA_FISCAL' | 'FATURA' | 'OUTROS'
export const TIPOS_DOCUMENTO_PAGAMENTO: Record<TipoDocumentoPagamento, string> = {
  NOTA_FISCAL: 'Nota fiscal',
  FATURA: 'Fatura',
  OUTROS: 'Outros',
}

/** Fatura para pagamento: atestada (com o saldo liberado) ou ainda aguardando ateste. */
export interface FaturaParaPagar {
  atesteId: number
  atestada: boolean
  competencia: string
  tipoDocumento: TipoDocumentoPagamento
  numeroDocumento: string
  dataEmissao: string | null
  dataAteste: string | null
  valorDocumento: number
  valorAtestado: number
  liquidado: number
  saldoALiquidar: number
  valorAPagar: number
  pago: number
  saldo: number
}

export interface RetencaoPagamento {
  tributoId: number
  nome: string
  aliquota: number
  base: number
  /** Já sem a parte devolvida por estorno. */
  valor: number
}

export interface Pagamento {
  id: number
  /** Nulo nos pagamentos anteriores à exigência do ateste e nos liberados pelo Administrador Geral. */
  atesteId: number | null
  programacaoDesembolsoId: number
  programacaoDesembolso: string
  empenho: string
  tipoDocumento: TipoDocumentoPagamento
  numeroDocumento: string
  dataEmissao: string | null
  dataVencimento: string | null
  dataPagamento: string
  parcela: number | null
  totalParcelas: number | null
  valorDocumento: number
  desconto: number
  valorPago: number
  retencoes: RetencaoPagamento[]
  valorRetido: number
  /** O que o fornecedor recebe. */
  valorLiquido: number
  recolhePrevidencia: boolean
  ordemBancaria: string | null
  observacao: string | null
  alteradoEm: string
  alteradoPor: string
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
  movimentos: MovimentoExecucao[]
}

export interface ResumoExecucao {
  /** Valor atualizado do contrato; null na despesa sem contrato (não há teto). */
  valorAtual: number | null
  empenhado: number
  liquidado: number
  programado: number
  pago: number
  /** Impostos retidos nos pagamentos. */
  retido: number
  saldoAEmpenhar: number | null
  aLiquidar: number
  aPagar: number
}

export interface Execucao {
  resumo: ResumoExecucao
  empenhos: Empenho[]
  notas: NotaLancamento[]
  programacoes: ProgramacaoDesembolso[]
  pagamentos: Pagamento[]
  faturas: FaturaParaPagar[]
}

export interface DadosEmpenho {
  unidadeGestoraId: number | null
  ano: number | null
  numero: string
  dataEmissao: string | null
  dotacaoId: number | null
  fornecedorId: number | null
  processo: string | null
  notaReserva: string | null
  meses: Record<string, number>
  observacao: string | null
}

export interface DadosNota {
  ano: number | null
  numero: string
  data: string | null
  mesReferencia: number | null
  valor: number | null
  observacao: string | null
  atesteId: number | null
}

export interface DadosProgramacao {
  ano: number | null
  numero: string
  data: string | null
  valor: number | null
  observacao: string | null
}

export interface DadosPagamento {
  atesteId: number | null
  tipoDocumento: TipoDocumentoPagamento
  numeroDocumento: string
  dataEmissao: string | null
  dataVencimento: string | null
  dataPagamento: string | null
  parcela: number | null
  totalParcelas: number | null
  valorDocumento: number | null
  desconto: number | null
  recolhePrevidencia: boolean
  ordemBancaria: string | null
  observacao: string | null
  retencoes: { tributoId: number; aliquota: number; base: number }[]
}

/** Mesma conta do servidor: base x alíquota, arredondado para centavos. */
export function valorRetencao(base: number, aliquota: number): number {
  return Math.round(Number((base * aliquota).toFixed(6))) / 100
}

export function useExecucao(base: MaybeRefOrGetter<string>) {
  return useQuery({
    queryKey: computed(() => ['execucao', toValue(base)]),
    queryFn: () => getJson<Execucao>(`${toValue(base)}/execucao`),
  })
}

export function useDotacoesEmpenho(
  base: MaybeRefOrGetter<string>,
  ano: MaybeRefOrGetter<number | null>,
  unidadeGestoraId: MaybeRefOrGetter<number | null>,
) {
  return useQuery({
    queryKey: computed(() => ['execucao', toValue(base), 'dotacoes', toValue(ano), toValue(unidadeGestoraId)]),
    queryFn: () =>
      getJson<DotacaoEmpenho[]>(
        `${toValue(base)}/dotacoes?ano=${toValue(ano)}&unidadeGestoraId=${toValue(unidadeGestoraId)}`,
      ),
    enabled: computed(() => !!toValue(ano) && toValue(ano)! >= 2000 && !!toValue(unidadeGestoraId)),
  })
}

function invalidar(cliente: ReturnType<typeof useQueryClient>) {
  for (const chave of ['execucao', 'contratos', 'despesas']) cliente.invalidateQueries({ queryKey: [chave] })
}

/** Como cada item da cadeia é gravado: inclusão pelo "pai", alteração e exclusão pelo próprio id. */
const CAMINHOS = {
  empenho: { pai: (base: number | string) => `${base}/empenhos`, item: (id: number) => `/empenhos/${id}` },
  nota: { pai: (id: number | string) => `/empenhos/${id}/notas-lancamento`, item: (id: number) => `/notas-lancamento/${id}` },
  programacao: {
    pai: (id: number | string) => `/notas-lancamento/${id}/programacoes-desembolso`,
    item: (id: number) => `/programacoes-desembolso/${id}`,
  },
  pagamento: { pai: (id: number | string) => `/programacoes-desembolso/${id}/pagamentos`, item: (id: number) => `/pagamentos/${id}` },
} as const

export type ItemExecucao = keyof typeof CAMINHOS

/** Salva e recarrega a execução (e o contrato ou a despesa, que mostram os totais). */
export function useSalvarExecucao<D>(tipo: ItemExecucao) {
  const cliente = useQueryClient()
  return useMutation({
    /** paiId: id do item "pai"; no empenho, o caminho da origem (OrigemExecucao.base). */
    mutationFn: ({ id, versao, paiId, dados }: { id: number | null; paiId: number | string | null; dados: D; versao: string | null }) =>
      id ? putJson<{ id: number }>(CAMINHOS[tipo].item(id), dados, versao) : postJson<{ id: number }>(CAMINHOS[tipo].pai(paiId!), dados),
    onSuccess: () => invalidar(cliente),
  })
}

export function useExcluirExecucao(tipo: ItemExecucao) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => deleteJson(CAMINHOS[tipo].item(id)),
    onSuccess: () => invalidar(cliente),
  })
}

export interface DadosMovimento {
  numero: string | null
  data: string | null
  valor?: number | null
  meses?: Record<string, number>
  motivo: string
}

const ACAO_MOVIMENTO: Record<TipoMovimento, string> = {
  REFORCO: 'reforco',
  ANULACAO: 'anulacao',
  ESTORNO: 'estorno',
  CANCELAMENTO: 'cancelamento',
}

export function useMovimentarExecucao(item: ItemExecucao) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ id, tipo, dados }: { id: number; tipo: TipoMovimento; dados: DadosMovimento }) =>
      postJson<{ id: number }>(`${CAMINHOS[item].item(id)}/${ACAO_MOVIMENTO[tipo]}`, dados),
    onSuccess: () => invalidar(cliente),
  })
}

/** Lê número digitado com vírgula ("1.234,56"); NaN se inválido. Vazio vira null. */
export function lerNumeroOuNulo(texto: string): number | null {
  const limpo = texto.trim().replace(/\s|R\$/g, '')
  if (!limpo) return null
  const n = limpo.includes(',') ? limpo.replace(/\./g, '').replace(',', '.') : limpo
  return /^\d+(\.\d{1,2})?$/.test(n) ? Number(n) : NaN
}

export function textoValor(v: number | null | undefined): string {
  return v == null || v === 0 ? '' : v.toLocaleString('pt-BR', { minimumFractionDigits: 2 })
}

/** Soma dos 12 meses da programação. */
export function totalMeses(meses: Record<string, number | null>): number {
  return Math.round(Object.values(meses).reduce<number>((s, v) => s + (v ?? 0), 0) * 100) / 100
}
