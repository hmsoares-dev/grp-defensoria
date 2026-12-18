import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, type MaybeRefOrGetter, toValue } from 'vue'
import { deleteJson, getJson, postJson, putJson } from '../../api/cliente'

/** Execução financeira do contrato: empenho → nota de lançamento → programação de desembolso → pagamento. */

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
}

export interface NotaLancamento {
  id: number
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
}

export interface ProgramacaoDesembolso {
  id: number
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
}

export type TipoDocumentoPagamento = 'NOTA_FISCAL' | 'FATURA' | 'OUTROS'
export const TIPOS_DOCUMENTO_PAGAMENTO: Record<TipoDocumentoPagamento, string> = {
  NOTA_FISCAL: 'Nota fiscal',
  FATURA: 'Fatura',
  OUTROS: 'Outros',
}

export interface Pagamento {
  id: number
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
  recolhePrevidencia: boolean
  ordemBancaria: string | null
  observacao: string | null
  alteradoEm: string
  alteradoPor: string
}

export interface ResumoExecucao {
  valorAtual: number
  empenhado: number
  liquidado: number
  programado: number
  pago: number
  saldoAEmpenhar: number
  aLiquidar: number
  aPagar: number
}

export interface Execucao {
  resumo: ResumoExecucao
  empenhos: Empenho[]
  notas: NotaLancamento[]
  programacoes: ProgramacaoDesembolso[]
  pagamentos: Pagamento[]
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
}

export interface DadosProgramacao {
  ano: number | null
  numero: string
  data: string | null
  valor: number | null
  observacao: string | null
}

export interface DadosPagamento {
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
}

export function useExecucao(contratoId: MaybeRefOrGetter<number>) {
  return useQuery({
    queryKey: computed(() => ['contratos', toValue(contratoId), 'execucao']),
    queryFn: () => getJson<Execucao>(`/contratos/${toValue(contratoId)}/execucao`),
  })
}

export function useDotacoesEmpenho(
  contratoId: MaybeRefOrGetter<number>,
  ano: MaybeRefOrGetter<number | null>,
  unidadeGestoraId: MaybeRefOrGetter<number | null>,
) {
  return useQuery({
    queryKey: computed(() => ['contratos', toValue(contratoId), 'dotacoes', toValue(ano), toValue(unidadeGestoraId)]),
    queryFn: () =>
      getJson<DotacaoEmpenho[]>(
        `/contratos/${toValue(contratoId)}/dotacoes?ano=${toValue(ano)}&unidadeGestoraId=${toValue(unidadeGestoraId)}`,
      ),
    enabled: computed(() => !!toValue(ano) && toValue(ano)! >= 2000 && !!toValue(unidadeGestoraId)),
  })
}

/** Como cada item da cadeia é gravado: inclusão pelo "pai", alteração e exclusão pelo próprio id. */
const CAMINHOS = {
  empenho: { pai: (id: number) => `/contratos/${id}/empenhos`, item: (id: number) => `/empenhos/${id}` },
  nota: { pai: (id: number) => `/empenhos/${id}/notas-lancamento`, item: (id: number) => `/notas-lancamento/${id}` },
  programacao: {
    pai: (id: number) => `/notas-lancamento/${id}/programacoes-desembolso`,
    item: (id: number) => `/programacoes-desembolso/${id}`,
  },
  pagamento: { pai: (id: number) => `/programacoes-desembolso/${id}/pagamentos`, item: (id: number) => `/pagamentos/${id}` },
} as const

export type ItemExecucao = keyof typeof CAMINHOS

/** Salva e recarrega a execução (e o contrato, que mostra os totais). */
export function useSalvarExecucao<D>(tipo: ItemExecucao) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ id, paiId, dados }: { id: number | null; paiId: number | null; dados: D }) =>
      id ? putJson<{ id: number }>(CAMINHOS[tipo].item(id), dados) : postJson<{ id: number }>(CAMINHOS[tipo].pai(paiId!), dados),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['contratos'] }),
  })
}

export function useExcluirExecucao(tipo: ItemExecucao) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => deleteJson(CAMINHOS[tipo].item(id)),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['contratos'] }),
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
