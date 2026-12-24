import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, type MaybeRefOrGetter, toValue } from 'vue'
import { deleteJson, getJson, postJson, putJson } from '../../api/cliente'
import type {
  AlertaVencimento,
  FormaContratacao,
  FornecedorRef,
  RefApoio,
  SituacaoContrato,
  UnidadePrazo,
} from '../contratos/contratos'

// ---------- Ata de Registro de Preço ----------

export type TipoAta = 'FORNECIMENTO' | 'SERVICO'
export const TIPOS_ATA: Record<TipoAta, string> = { FORNECIMENTO: 'Fornecimento', SERVICO: 'Serviço' }

export type SituacaoAta = 'EM_EXECUCAO' | 'ENCERRADA'
export const SITUACOES_ATA: Record<SituacaoAta, string> = { EM_EXECUCAO: 'Em execução', ENCERRADA: 'Encerrada' }

export interface AtaResumo {
  id: number
  unidadeGestora: { id: number; codigo: string; nome: string }
  numeroFormatado: string
  numero: number
  ano: number
  processoAdministrativo: string
  fornecedores: FornecedorRef[]
  tipo: TipoAta
  situacao: SituacaoAta
  objeto: string
  modalidade: RefApoio | null
  quantidadeItens: number
  valorRegistrado: number
  valorPedido: number
  dataInicioVigencia: string
  dataFinal: string
  diasParaVencimento: number
  alerta: AlertaVencimento | null
  alteradoEm: string
  alteradoPor: string
}

export interface DadosAta {
  unidadeGestoraId: number | null
  numero: number | null
  ano: number | null
  processoAdministrativo: string
  tipo: TipoAta
  situacao: SituacaoAta
  estruturaGestora: string | null
  objeto: string
  justificativa: string | null
  fundamentacaoId: number | null
  formaContratacao: FormaContratacao
  modalidadeId: number | null
  numeroLicitacao: string | null
  dispositivoLegalId: number | null
  dataAssinatura: string | null
  dataPublicacao: string | null
  dataInicioVigencia: string | null
  prazoVigencia: number | null
  unidadePrazo: UnidadePrazo
  fornecedorIds: number[]
}

export interface Ata {
  id: number
  unidadeGestora: { id: number; codigo: string; nome: string }
  numeroFormatado: string
  numero: number
  ano: number
  processoAdministrativo: string
  tipo: TipoAta
  situacao: SituacaoAta
  estruturaGestora: string | null
  objeto: string
  justificativa: string | null
  fundamentacao: RefApoio | null
  formaContratacao: FormaContratacao
  modalidade: RefApoio | null
  numeroLicitacao: string | null
  dispositivoLegal: RefApoio | null
  dataAssinatura: string | null
  dataPublicacao: string | null
  dataInicioVigencia: string
  prazoVigencia: number
  unidadePrazo: UnidadePrazo
  dataFinal: string
  diasParaVencimento: number
  alerta: AlertaVencimento | null
  vigenteHoje: boolean
  fornecedores: FornecedorRef[]
  valorRegistrado: number
  valorPedido: number
  criadoEm: string
  criadoPor: string
  alteradoEm: string | null
  alteradoPor: string | null
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export function dadosDaAta(a: Ata): DadosAta {
  return {
    unidadeGestoraId: a.unidadeGestora.id,
    numero: a.numero,
    ano: a.ano,
    processoAdministrativo: a.processoAdministrativo,
    tipo: a.tipo,
    situacao: a.situacao,
    estruturaGestora: a.estruturaGestora,
    objeto: a.objeto,
    justificativa: a.justificativa,
    fundamentacaoId: a.fundamentacao?.id ?? null,
    formaContratacao: a.formaContratacao,
    modalidadeId: a.modalidade?.id ?? null,
    numeroLicitacao: a.numeroLicitacao,
    dispositivoLegalId: a.dispositivoLegal?.id ?? null,
    dataAssinatura: a.dataAssinatura,
    dataPublicacao: a.dataPublicacao,
    dataInicioVigencia: a.dataInicioVigencia,
    prazoVigencia: a.prazoVigencia,
    unidadePrazo: a.unidadePrazo,
    fornecedorIds: a.fornecedores.map((f) => f.id),
  }
}

export interface FiltrosAta {
  unidadeGestoraId: number | null
  fornecedor: string
  numero: string
  ano: string
  processo: string
  tipo: TipoAta | null
  situacao: SituacaoAta[]
  modalidadeId: number | null
  vencimento: '' | 'vencidos' | 'vigentes' | '30' | '120' | '150'
}

export function filtrosVazios(): FiltrosAta {
  return {
    unidadeGestoraId: null,
    fornecedor: '',
    numero: '',
    ano: '',
    processo: '',
    tipo: null,
    situacao: ['EM_EXECUCAO'],
    modalidadeId: null,
    vencimento: '',
  }
}

export function parametros(f: FiltrosAta): string {
  const p = new URLSearchParams()
  if (f.unidadeGestoraId) p.set('unidadeGestoraId', String(f.unidadeGestoraId))
  if (f.fornecedor.trim()) p.set('fornecedor', f.fornecedor.trim())
  if (f.numero.trim()) p.set('numero', f.numero.trim())
  if (f.ano.trim()) p.set('ano', f.ano.trim())
  if (f.processo.trim()) p.set('processo', f.processo.trim())
  if (f.tipo) p.set('tipo', f.tipo)
  f.situacao.forEach((s) => p.append('situacao', s))
  if (f.modalidadeId) p.set('modalidadeId', String(f.modalidadeId))
  if (f.vencimento === 'vencidos') p.set('vencidos', 'true')
  else if (f.vencimento === 'vigentes') p.set('vigentes', 'true')
  else if (f.vencimento) p.set('vencendoEmDias', f.vencimento)
  const s = p.toString()
  return s ? `?${s}` : ''
}

export function useAtas(filtros: MaybeRefOrGetter<FiltrosAta>) {
  const qs = computed(() => parametros(toValue(filtros)))
  return useQuery({ queryKey: ['atas', 'pesquisa', qs], queryFn: () => getJson<AtaResumo[]>(`/atas${qs.value}`) })
}

export function useAta(id: MaybeRefOrGetter<number | null>) {
  return useQuery({
    queryKey: computed(() => ['atas', toValue(id)]),
    queryFn: () => getJson<Ata>(`/atas/${toValue(id)}`),
    enabled: () => !!toValue(id),
  })
}

export function useVencimentosAtas() {
  return useQuery({
    queryKey: ['atas', 'vencimentos'],
    queryFn: () => getJson<{ porFaixa: Record<AlertaVencimento, number> }>('/atas/vencimentos'),
  })
}

export function useSalvarAta() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ id, versao, dados }: { id: number | null; dados: DadosAta; versao: string | null }) =>
      id ? putJson<Ata>(`/atas/${id}`, dados, versao) : postJson<Ata>('/atas', dados),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['atas'] }),
  })
}

export function useExcluirAta() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => deleteJson(`/atas/${id}`),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['atas'] }),
  })
}

// ---------- Itens ----------

export interface DadosItemAta {
  fornecedorId: number | null
  codigoSiafisico: string
  descricao: string
  especificacao: string
  unidadeFornecimentoId: number | null
  marca: string | null
  quantidade: number | null
  valorUnitario: number | null
}

export interface ItemAta {
  id: number
  fornecedor: FornecedorRef
  codigoSiafisico: string
  descricao: string
  especificacao: string
  unidadeFornecimento: RefApoio
  marca: string | null
  quantidade: number
  valorUnitario: number
  valorTotal: number
  quantidadePedida: number
  saldo: number
  alteradoEm: string
  alteradoPor: string
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export function useItensAta(ataId: MaybeRefOrGetter<number>) {
  return useQuery({
    queryKey: computed(() => ['atas', toValue(ataId), 'itens']),
    queryFn: () => getJson<ItemAta[]>(`/atas/${toValue(ataId)}/itens`),
  })
}

/** Itens, pedidos e totais mudam juntos: recarrega tudo da ARP e a pesquisa. */
export function useSalvarItemAta(ataId: MaybeRefOrGetter<number>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ id, versao, dados }: { id: number | null; dados: DadosItemAta; versao: string | null }) =>
      id ? putJson<ItemAta>(`/itens-ata/${id}`, dados, versao) : postJson<ItemAta>(`/atas/${toValue(ataId)}/itens`, dados),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['atas'] }),
  })
}

export function useExcluirItemAta() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => deleteJson(`/itens-ata/${id}`),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['atas'] }),
  })
}

// ---------- Pedidos (consumo) ----------

export interface LinhaPedido {
  itemId: number
  codigoSiafisico: string
  descricao: string
  marca: string | null
  unidade: string
  quantidade: number
  valorUnitario: number
  valorTotal: number
}

export interface PedidoAta {
  id: number
  dataPedido: string
  notaEmpenho: string | null
  observacao: string | null
  fornecedor: FornecedorRef
  itens: LinhaPedido[]
  valorTotal: number
  criadoEm: string
  criadoPor: string
}

export interface NovoPedido {
  dataPedido: string
  notaEmpenho: string | null
  observacao: string | null
  itens: { itemId: number; quantidade: number }[]
}

export function usePedidosAta(ataId: MaybeRefOrGetter<number>) {
  return useQuery({
    queryKey: computed(() => ['atas', toValue(ataId), 'pedidos']),
    queryFn: () => getJson<PedidoAta[]>(`/atas/${toValue(ataId)}/pedidos`),
  })
}

export function useIncluirPedido(ataId: MaybeRefOrGetter<number>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (p: NovoPedido) => postJson<PedidoAta>(`/atas/${toValue(ataId)}/pedidos`, p),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['atas'] }),
  })
}

export function useExcluirPedido() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => deleteJson(`/pedidos-ata/${id}`),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['atas'] }),
  })
}

// ---------- Contratos da ARP ----------

export interface ContratoDaAta {
  id: number
  numeroFormatado: string
  processoAdministrativo: string
  situacao: SituacaoContrato
  fornecedores: FornecedorRef[]
  valorAtual: number
  dataInicioVigencia: string
  dataFinalAtual: string
}

export function useContratosDaAta(ataId: MaybeRefOrGetter<number>) {
  return useQuery({
    queryKey: computed(() => ['atas', toValue(ataId), 'contratos']),
    queryFn: () => getJson<ContratoDaAta[]>(`/atas/${toValue(ataId)}/contratos`),
  })
}

export function useVincularContrato(ataId: MaybeRefOrGetter<number>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (contratoId: number) =>
      postJson<ContratoDaAta[]>(`/atas/${toValue(ataId)}/contratos`, { contratoId }),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['atas', toValue(ataId), 'contratos'] }),
  })
}

export function useDesvincularContrato(ataId: MaybeRefOrGetter<number>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (contratoId: number) => deleteJson(`/atas/${toValue(ataId)}/contratos/${contratoId}`),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['atas', toValue(ataId), 'contratos'] }),
  })
}

/** Quantidade com até 3 casas, sem zeros sobrando: 300 → "300"; 2,5 → "2,5". */
export function formatarQuantidade(q: number): string {
  return q.toLocaleString('pt-BR', { maximumFractionDigits: 3 })
}

/** Preço unitário registrado (até 4 casas). */
export function formatarPrecoUnitario(v: number): string {
  return v.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL', minimumFractionDigits: 2, maximumFractionDigits: 4 })
}

/** Como lerValor, mas aceita até `casas` casas decimais ("1.234,5678" → 1234.5678). NaN se inválido. */
export function lerNumero(texto: string, casas: number): number {
  const limpo = texto.trim().replace(/\s|R\$/g, '')
  if (!limpo) return NaN
  const normalizado = limpo.includes(',') ? limpo.replace(/\./g, '').replace(',', '.') : limpo
  return new RegExp(`^\\d+(\\.\\d{1,${casas}})?$`).test(normalizado) ? Number(normalizado) : NaN
}

/** 1234.5 → "1.234,5" (para preencher um campo de texto numérico). */
export function numeroParaTexto(n: number | null | undefined, casas: number): string {
  return n == null ? '' : n.toLocaleString('pt-BR', { maximumFractionDigits: casas })
}
