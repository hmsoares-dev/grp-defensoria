import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, type MaybeRefOrGetter, toValue } from 'vue'
import { deleteJson, getJson, postForm, postJson, putJson } from '../../api/cliente'
import { hojeIso } from '../receita/formato'
import { useNumeroRegra } from '../tabelas/regras'

// ---------- Tabelas de apoio ----------

export type TipoItemApoio =
  | 'CLASSIFICACAO'
  | 'MODALIDADE'
  | 'FUNDAMENTACAO'
  | 'DISPOSITIVO_LEGAL'
  | 'CENTRO_CUSTO'
  | 'MODALIDADE_GARANTIA'
  | 'INDICE_REAJUSTE'
  | 'TIPO_ANEXO'
  | 'TIPO_ADITIVO'
  | 'UNIDADE_FORNECIMENTO'

/** Nome e rota de cada tabela de apoio do contrato. */
export const TIPOS_APOIO: Record<TipoItemApoio, { titulo: string; singular: string; rota: string; icone: string }> = {
  CENTRO_CUSTO: { titulo: 'Centros de custo', singular: 'centro de custo', rota: '/tabelas/centros-custo', icone: 'sym_r_apartment' },
  CLASSIFICACAO: { titulo: 'Classificações da despesa', singular: 'classificação', rota: '/tabelas/classificacoes', icone: 'sym_r_category' },
  MODALIDADE: { titulo: 'Modalidades de licitação', singular: 'modalidade', rota: '/tabelas/modalidades', icone: 'sym_r_gavel' },
  FUNDAMENTACAO: { titulo: 'Fundamentações', singular: 'fundamentação', rota: '/tabelas/fundamentacoes', icone: 'sym_r_menu_book' },
  DISPOSITIVO_LEGAL: { titulo: 'Dispositivos legais', singular: 'dispositivo legal', rota: '/tabelas/dispositivos-legais', icone: 'sym_r_balance' },
  MODALIDADE_GARANTIA: { titulo: 'Modalidades de garantia', singular: 'modalidade de garantia', rota: '/tabelas/garantias', icone: 'sym_r_verified_user' },
  INDICE_REAJUSTE: { titulo: 'Índices de reajuste', singular: 'índice', rota: '/tabelas/indices', icone: 'sym_r_trending_up' },
  TIPO_ANEXO: { titulo: 'Tipos de anexo', singular: 'tipo de anexo', rota: '/tabelas/tipos-anexo', icone: 'sym_r_attach_file' },
  TIPO_ADITIVO: { titulo: 'Tipos de aditivo', singular: 'tipo de aditivo', rota: '/tabelas/tipos-aditivo', icone: 'sym_r_post_add' },
  UNIDADE_FORNECIMENTO: {
    titulo: 'Unidades de fornecimento',
    singular: 'unidade de fornecimento',
    rota: '/tabelas/unidades-fornecimento',
    icone: 'sym_r_inventory_2',
  },
}

export interface ItemApoio {
  id: number
  tipo: TipoItemApoio
  descricao: string
  ativo: boolean
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export interface RefApoio {
  id: number
  descricao: string
}

export function useItensApoio(tipo: MaybeRefOrGetter<TipoItemApoio>) {
  return useQuery({
    queryKey: ['apoio-contratos', tipo],
    queryFn: () => getJson<ItemApoio[]>(`/apoio-contratos?tipo=${toValue(tipo)}`),
  })
}

/** Opções de um select: só os itens ativos, mais o que já está escolhido (mesmo se foi desativado depois). */
export function opcoesApoio(itens: ItemApoio[] | undefined, escolhidos: (number | null | undefined)[] = []) {
  return (itens ?? [])
    .filter((i) => i.ativo || escolhidos.includes(i.id))
    .map((i) => ({ value: i.id, label: i.descricao }))
}

export function useIncluirItemApoio() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (novo: { tipo: TipoItemApoio; descricao: string }) => postJson<ItemApoio>('/apoio-contratos', novo),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['apoio-contratos'] }),
  })
}

export function useAlterarItemApoio() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ id, versao, descricao, ativo }: { id: number; versao: string; descricao: string; ativo: boolean }) =>
      putJson<ItemApoio>(`/apoio-contratos/${id}`, { descricao, ativo }, versao),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['apoio-contratos'] }),
  })
}

export function useExcluirItemApoio() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => deleteJson(`/apoio-contratos/${id}`),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['apoio-contratos'] }),
  })
}

// ---------- Fornecedores ----------

export type TipoPessoa = 'JURIDICA' | 'FISICA'

export interface DadosFornecedor {
  tipoPessoa: TipoPessoa
  documento: string
  nome: string
  nomeFantasia: string | null
  inscricaoEstadual: string | null
  inscricaoMunicipal: string | null
  email: string | null
  telefone: string | null
  cep: string | null
  logradouro: string | null
  numero: string | null
  complemento: string | null
  bairro: string | null
  municipio: string | null
  uf: string | null
  ativo: boolean
}

export interface Fornecedor extends DadosFornecedor {
  id: number
  alteradoEm: string
  alteradoPor: string
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

/** Processo administrativo: ano com 4 dígitos, barra e número com 7 dígitos (2026/0014587). */
export const PADRAO_PROCESSO = /^\d{4}\/\d{7}$/
export const MASCARA_PROCESSO = '####/#######'

/** 11222333000181 → 11.222.333/0001-81; 12ABC34501DE35 → 12.ABC.345/01DE-35; 52998224725 → 529.982.247-25. */
export function formatarDocumento(doc: string): string {
  if (doc.length === 14) return doc.replace(/^(\w{2})(\w{3})(\w{3})(\w{4})(\d{2})$/, '$1.$2.$3/$4-$5')
  if (doc.length === 11) return doc.replace(/^(\d{3})(\d{3})(\d{3})(\d{2})$/, '$1.$2.$3-$4')
  return doc
}

function digitos(s: string): number[] {
  return s.replace(/\D/g, '').split('').map(Number)
}

export function cpfValido(cpf: string): boolean {
  const d = digitos(cpf)
  if (d.length !== 11 || new Set(d).size === 1) return false
  const dv = (n: number) => {
    const soma = d.slice(0, n).reduce((s, x, i) => s + x * (n + 1 - i), 0)
    const r = (soma * 10) % 11
    return r === 10 ? 0 : r
  }
  return dv(9) === d[9] && dv(10) === d[10]
}

/**
 * CNPJ numérico ou alfanumérico (Receita Federal): 12 posições com letras ou números e 2 dígitos verificadores.
 * Cada posição vale o código ASCII menos 48 (A = 17, B = 18...), com os mesmos pesos do CNPJ numérico.
 */
export function cnpjValido(cnpj: string): boolean {
  const s = cnpj.toUpperCase().replace(/[^A-Z0-9]/g, '')
  if (!/^[A-Z0-9]{12}\d{2}$/.test(s) || new Set(s).size === 1) return false
  const d = s.split('').map((c) => c.charCodeAt(0) - 48)
  const dv = (n: number) => {
    const pesos = n === 12 ? [5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2] : [6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2]
    const r = d.slice(0, n).reduce((s, x, i) => s + x * pesos[i]!, 0) % 11
    return r < 2 ? 0 : 11 - r
  }
  return dv(12) === d[12] && dv(13) === d[13]
}

export function useFornecedores(termo: MaybeRefOrGetter<string>, somenteAtivos = false) {
  return useQuery({
    queryKey: ['fornecedores', termo, somenteAtivos],
    queryFn: () =>
      getJson<Fornecedor[]>(
        `/fornecedores?termo=${encodeURIComponent(toValue(termo).trim())}&somenteAtivos=${somenteAtivos}`,
      ),
  })
}

export function useSalvarFornecedor() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ id, versao, dados }: { id: number | null; dados: DadosFornecedor; versao: string | null }) =>
      id ? putJson<Fornecedor>(`/fornecedores/${id}`, dados, versao) : postJson<Fornecedor>('/fornecedores', dados),
    onSuccess: () => {
      cliente.invalidateQueries({ queryKey: ['fornecedores'] })
      cliente.invalidateQueries({ queryKey: ['contratos'] })
    },
  })
}

// ---------- Contratos ----------

export type SituacaoContrato =
  | 'AGUARDANDO_ORDEM_SERVICO'
  | 'EM_EXECUCAO'
  | 'ENCERRADO'
  | 'ENCERRADO_COM_SANCIONATORIO'
  | 'RESCINDIDO'

export const SITUACOES_CONTRATO: Record<SituacaoContrato, string> = {
  AGUARDANDO_ORDEM_SERVICO: 'Aguardando ordem de serviço',
  EM_EXECUCAO: 'Em execução',
  ENCERRADO: 'Encerrado',
  ENCERRADO_COM_SANCIONATORIO: 'Encerrado com sancionatório',
  RESCINDIDO: 'Rescindido',
}

export type FormaContratacao = 'LICITACAO' | 'DISPENSA' | 'INEXIGIBILIDADE'

export const FORMAS_CONTRATACAO: Record<FormaContratacao, string> = {
  LICITACAO: 'Licitação',
  DISPENSA: 'Dispensa',
  INEXIGIBILIDADE: 'Inexigibilidade',
}

export type UnidadePrazo = 'DIAS' | 'MESES'

export type AlertaVencimento = 'VENCIDO' | 'FAIXA_1' | 'FAIXA_2' | 'FAIXA_3' | 'FAIXA_4'

/** Dias de cada faixa do aviso de vencimento que valem hoje (regras do sistema); null enquanto carrega. */
export function useFaixasVencimento(tipo: 'CONTRATO' | 'GARANTIA' | 'ATA') {
  const hoje = hojeIso()
  const dias = [1, 2, 3, 4].map((n) => useNumeroRegra(`${tipo}_AVISO_VENCIMENTO_${n}`, hoje))
  return computed(() => {
    const valores = dias.map((d) => d.value)
    return valores.every((v) => v !== null) ? (valores as number[]) : null
  })
}

/** Legenda do aviso de vencimento. Faixa com o mesmo número da anterior não é usada e não aparece. */
export function legendaVencimento(faixas: number[] | null): [AlertaVencimento, string][] {
  if (!faixas) return []
  const legenda: [AlertaVencimento, string][] = [['VENCIDO', 'Vencido']]
  faixas.forEach((ate, i) => {
    const de = i === 0 ? 0 : faixas[i - 1] + 1
    if (de > ate) return
    const texto = i === 0 ? `Vence em até ${ate} dias` : de === ate ? `Vence em ${ate} dias` : `Vence de ${de} a ${ate} dias`
    legenda.push([`FAIXA_${i + 1}` as AlertaVencimento, texto])
  })
  return legenda
}

/** Quantos estão a vencer, sem os já vencidos. */
export const totalAVencer = (porFaixa: Record<AlertaVencimento, number>) =>
  porFaixa.FAIXA_1 + porFaixa.FAIXA_2 + porFaixa.FAIXA_3 + porFaixa.FAIXA_4

export function textoVencimento(dias: number): string {
  if (dias < 0) return dias === -1 ? 'Venceu ontem' : `Venceu há ${-dias} dias`
  if (dias === 0) return 'Vence hoje'
  return dias === 1 ? 'Vence amanhã' : `Vence em ${dias} dias`
}

export interface FornecedorRef {
  id: number
  documento: string
  nome: string
}

/** Garantia que o contrato tem hoje (a do contrato e as dos aditivos, sem as devolvidas). */
export interface GarantiaVigente {
  /** null: sem data informada, e por isso sem aviso. */
  validade: string | null
  diasParaVencimento: number | null
  alerta: AlertaVencimento | null
  terminaAntesDoContrato: boolean
}

export interface ContratoResumo {
  id: number
  unidadeGestora: { id: number; codigo: string; nome: string }
  numeroFormatado: string
  numero: number
  ano: number
  processoAdministrativo: string
  fornecedores: FornecedorRef[]
  classificacao: RefApoio | null
  situacao: SituacaoContrato
  objeto: string
  valorOriginal: number
  valorAtual: number
  dataInicioVigencia: string
  dataFinal: string
  dataFinalAtual: string
  diasParaVencimento: number
  alerta: AlertaVencimento | null
  garantia: GarantiaVigente | null
  centrosCusto: RefApoio[]
  alteradoEm: string
  alteradoPor: string
}

export interface DadosContrato {
  unidadeGestoraId: number | null
  numero: number | null
  ano: number | null
  processoAdministrativo: string
  situacao: SituacaoContrato
  objeto: string
  justificativa: string | null
  naturezaDespesaId: number | null
  classificacaoId: number | null
  rateioCentrosCusto: boolean
  formaContratacao: FormaContratacao
  modalidadeId: number | null
  numeroLicitacao: string | null
  fundamentacaoId: number | null
  dispositivoLegalId: number | null
  valorOriginal: number | null
  assinadoPor: string | null
  dataAssinatura: string | null
  dataPublicacao: string | null
  dataInicioVigencia: string | null
  dataOrdemServico: string | null
  prazoVigencia: number | null
  unidadePrazo: UnidadePrazo
  comReajuste: boolean
  indiceReajusteId: number | null
  mesReajuste: number | null
  dataReajuste: string | null
  /** Reforma de edifício ou equipamento: outro limite de acréscimo (art. 125). */
  reforma: boolean
  comGarantia: boolean
  garantiaPercentual: number | null
  garantiaModalidadeId: number | null
  garantiaDataRecebimento: string | null
  garantiaDataValidade: string | null
  /** Nem toda garantia é devolvida; sem isso, não há data de devolução. */
  garantiaComDevolucao: boolean
  garantiaDataDevolucao: string | null
  fornecedorIds: number[]
  centroCustoIds: number[]
}

export interface Contrato {
  id: number
  unidadeGestora: { id: number; codigo: string; nome: string }
  numeroFormatado: string
  numero: number
  ano: number
  processoAdministrativo: string
  situacao: SituacaoContrato
  objeto: string
  justificativa: string | null
  naturezaDespesa: { id: number; codigo: string; descricao: string } | null
  classificacao: RefApoio | null
  rateioCentrosCusto: boolean
  formaContratacao: FormaContratacao
  modalidade: RefApoio | null
  numeroLicitacao: string | null
  fundamentacao: RefApoio | null
  dispositivoLegal: RefApoio | null
  valorOriginal: number
  valorAtual: number
  assinadoPor: string | null
  dataAssinatura: string | null
  dataPublicacao: string | null
  dataInicioVigencia: string
  dataOrdemServico: string | null
  prazoVigencia: number
  unidadePrazo: UnidadePrazo
  dataFinal: string
  dataFinalAtual: string
  diasParaVencimento: number
  alerta: AlertaVencimento | null
  comReajuste: boolean
  indiceReajuste: RefApoio | null
  mesReajuste: number | null
  dataReajuste: string | null
  reforma: boolean
  comGarantia: boolean
  garantiaPercentual: number | null
  garantiaModalidade: RefApoio | null
  garantiaDataRecebimento: string | null
  garantiaDataValidade: string | null
  /** Nem toda garantia é devolvida; sem isso, não há data de devolução. */
  garantiaComDevolucao: boolean
  garantiaDataDevolucao: string | null
  garantia: GarantiaVigente | null
  fornecedores: FornecedorRef[]
  centrosCusto: RefApoio[]
  criadoEm: string
  criadoPor: string
  alteradoEm: string | null
  alteradoPor: string | null
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

/** Converte o contrato da API para os dados do formulário. */
export function dadosDoContrato(c: Contrato): DadosContrato {
  return {
    unidadeGestoraId: c.unidadeGestora.id,
    numero: c.numero,
    ano: c.ano,
    processoAdministrativo: c.processoAdministrativo,
    situacao: c.situacao,
    objeto: c.objeto,
    justificativa: c.justificativa,
    naturezaDespesaId: c.naturezaDespesa?.id ?? null,
    classificacaoId: c.classificacao?.id ?? null,
    rateioCentrosCusto: c.rateioCentrosCusto,
    formaContratacao: c.formaContratacao,
    modalidadeId: c.modalidade?.id ?? null,
    numeroLicitacao: c.numeroLicitacao,
    fundamentacaoId: c.fundamentacao?.id ?? null,
    dispositivoLegalId: c.dispositivoLegal?.id ?? null,
    valorOriginal: c.valorOriginal,
    assinadoPor: c.assinadoPor,
    dataAssinatura: c.dataAssinatura,
    dataPublicacao: c.dataPublicacao,
    dataInicioVigencia: c.dataInicioVigencia,
    dataOrdemServico: c.dataOrdemServico,
    prazoVigencia: c.prazoVigencia,
    unidadePrazo: c.unidadePrazo,
    comReajuste: c.comReajuste,
    indiceReajusteId: c.indiceReajuste?.id ?? null,
    mesReajuste: c.mesReajuste,
    dataReajuste: c.dataReajuste,
    reforma: c.reforma ?? false,
    comGarantia: c.comGarantia,
    garantiaPercentual: c.garantiaPercentual,
    garantiaModalidadeId: c.garantiaModalidade?.id ?? null,
    garantiaDataRecebimento: c.garantiaDataRecebimento,
    garantiaDataValidade: c.garantiaDataValidade,
    garantiaComDevolucao: c.garantiaComDevolucao,
    garantiaDataDevolucao: c.garantiaDataDevolucao,
    fornecedorIds: c.fornecedores.map((f) => f.id),
    centroCustoIds: c.centrosCusto.map((x) => x.id),
  }
}

/** Último dia de vigência (mesma conta do servidor): 12 meses a partir de 01/07 terminam em 30/06. */
export function calcularDataFinal(inicio: string | null, prazo: number | null, unidade: UnidadePrazo): string | null {
  if (!inicio || !prazo || prazo < 1) return null
  const [a, m, d] = inicio.split('-').map(Number) as [number, number, number]
  let data: Date
  if (unidade === 'DIAS') {
    data = new Date(Date.UTC(a, m - 1, d + prazo - 1))
  } else {
    // como o Java: soma meses e, se o dia não existir no mês final, usa o último dia do mês
    const mesFinal = m - 1 + prazo
    const ultimoDia = new Date(Date.UTC(a, mesFinal + 1, 0)).getUTCDate()
    data = new Date(Date.UTC(a, mesFinal, Math.min(d, ultimoDia)))
    data.setUTCDate(data.getUTCDate() - 1)
  }
  return data.toISOString().slice(0, 10)
}

export interface FiltrosContrato {
  unidadeGestoraId: number | null
  fornecedor: string
  numero: string
  ano: string
  processo: string
  situacao: SituacaoContrato[]
  classificacaoId: number | null
  modalidadeId: number | null
  centroCustoId: number | null
  mesReajuste: number | null
  vencimento: '' | 'vencidos' | '15' | '30' | '60' | '90' | '120' | '150' | '180' | '360'
  garantia: '' | 'VENCIDA' | 'SEM_VALIDADE' | 'TERMINA_ANTES_DO_CONTRATO' | '30' | '60' | '90' | '120' | '150'
}

export function filtrosVazios(): FiltrosContrato {
  return {
    unidadeGestoraId: null,
    fornecedor: '',
    numero: '',
    ano: '',
    processo: '',
    situacao: ['AGUARDANDO_ORDEM_SERVICO', 'EM_EXECUCAO'],
    classificacaoId: null,
    modalidadeId: null,
    centroCustoId: null,
    mesReajuste: null,
    vencimento: '',
    garantia: '',
  }
}

export function parametros(f: FiltrosContrato): string {
  const p = new URLSearchParams()
  if (f.unidadeGestoraId) p.set('unidadeGestoraId', String(f.unidadeGestoraId))
  if (f.fornecedor.trim()) p.set('fornecedor', f.fornecedor.trim())
  if (f.numero.trim()) p.set('numero', f.numero.trim())
  if (f.ano.trim()) p.set('ano', f.ano.trim())
  if (f.processo.trim()) p.set('processo', f.processo.trim())
  f.situacao.forEach((s) => p.append('situacao', s))
  if (f.classificacaoId) p.set('classificacaoId', String(f.classificacaoId))
  if (f.modalidadeId) p.set('modalidadeId', String(f.modalidadeId))
  if (f.centroCustoId) p.set('centroCustoId', String(f.centroCustoId))
  if (f.mesReajuste) p.set('mesReajuste', String(f.mesReajuste))
  if (f.vencimento === 'vencidos') p.set('vencidos', 'true')
  else if (f.vencimento) p.set('vencendoEmDias', f.vencimento)
  if (/^\d+$/.test(f.garantia)) p.set('garantiaVencendoEmDias', f.garantia)
  else if (f.garantia) p.set('garantia', f.garantia)
  const s = p.toString()
  return s ? `?${s}` : ''
}

export function useContratos(filtros: MaybeRefOrGetter<FiltrosContrato>) {
  const qs = computed(() => parametros(toValue(filtros)))
  return useQuery({
    queryKey: ['contratos', 'pesquisa', qs],
    queryFn: () => getJson<ContratoResumo[]>(`/contratos${qs.value}`),
  })
}

export function useContrato(id: MaybeRefOrGetter<number | null>) {
  return useQuery({
    queryKey: ['contratos', id],
    queryFn: () => getJson<Contrato>(`/contratos/${toValue(id)}`),
    enabled: () => !!toValue(id),
  })
}

export interface Vencimentos {
  porFaixa: Record<AlertaVencimento, number>
  proximos: ContratoResumo[]
}

export function useVencimentos() {
  return useQuery({ queryKey: ['contratos', 'vencimentos'], queryFn: () => getJson<Vencimentos>('/contratos/vencimentos') })
}

export interface VencimentosGarantia extends Vencimentos {
  /** Contratos com garantia, mas sem data de validade informada. */
  semValidade: number
}

export function useVencimentosGarantia() {
  return useQuery({
    queryKey: ['contratos', 'vencimentos-garantia'],
    queryFn: () => getJson<VencimentosGarantia>('/contratos/vencimentos-garantia'),
  })
}

export function useSalvarContrato() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ id, versao, dados }: { id: number | null; dados: DadosContrato; versao: string | null }) =>
      id ? putJson<Contrato>(`/contratos/${id}`, dados, versao) : postJson<Contrato>('/contratos', dados),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['contratos'] }),
  })
}

// ---------- Aditivos e reajustes ----------

export type EspecieAditivo = 'ADITIVO' | 'REAJUSTE'

export interface DadosAditivo {
  especie: EspecieAditivo
  nome: string
  tipoAditivoId: number | null
  indiceReajusteId: number | null
  percentualIndice: number | null
  valor: number | null
  dataAssinatura: string | null
  dataPublicacao: string | null
  dataInicioVigencia: string | null
  prazoVigencia: number | null
  unidadePrazo: UnidadePrazo | null
  comGarantia: boolean
  garantiaPercentual: number | null
  garantiaValor: number | null
  garantiaModalidadeId: number | null
  garantiaDataRecebimento: string | null
  garantiaDataValidade: string | null
  /** Nem toda garantia é devolvida; sem isso, não há data de devolução. */
  garantiaComDevolucao: boolean
  garantiaDataDevolucao: string | null
  observacao: string | null
}

export interface Aditivo {
  id: number
  especie: EspecieAditivo
  nome: string
  tipoAditivo: RefApoio | null
  indiceReajuste: RefApoio | null
  percentualIndice: number | null
  valor: number
  percentualSobreOriginal: number | null
  dataAssinatura: string | null
  dataPublicacao: string | null
  dataInicioVigencia: string | null
  prazoVigencia: number | null
  unidadePrazo: UnidadePrazo | null
  dataFinal: string | null
  comGarantia: boolean
  garantiaPercentual: number | null
  garantiaValor: number | null
  garantiaModalidade: RefApoio | null
  garantiaDataRecebimento: string | null
  garantiaDataValidade: string | null
  /** Nem toda garantia é devolvida; sem isso, não há data de devolução. */
  garantiaComDevolucao: boolean
  garantiaDataDevolucao: string | null
  observacao: string | null
  alteradoEm: string
  alteradoPor: string
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export interface Aditivos {
  valorOriginal: number
  acrescimos: number
  supressoes: number
  reajustes: number
  valorAtual: number
  percentualAcrescimos: number | null
  percentualSupressoes: number | null
  /** Limite de acréscimos da Lei 14.133/2021, art. 125, em %, pela regra do contrato (Tabelas). */
  limiteAcrescimo: number
  acimaDoLimite: boolean
  dataFinal: string
  dataFinalAtual: string
  itens: Aditivo[]
}

export function useAditivos(contratoId: MaybeRefOrGetter<number>) {
  return useQuery({
    queryKey: computed(() => ['contratos', toValue(contratoId), 'aditivos']),
    queryFn: () => getJson<Aditivos>(`/contratos/${toValue(contratoId)}/aditivos`),
  })
}

/** Aditivo muda vigência e valor do contrato: recarrega o contrato, a pesquisa e os avisos de vencimento. */
export function useSalvarAditivo(contratoId: MaybeRefOrGetter<number>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ id, versao, dados }: { id: number | null; dados: DadosAditivo; versao: string | null }) =>
      id
        ? putJson<Aditivo>(`/aditivos/${id}`, dados, versao)
        : postJson<Aditivo>(`/contratos/${toValue(contratoId)}/aditivos`, dados),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['contratos'] }),
  })
}

export function useExcluirAditivo() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => deleteJson(`/aditivos/${id}`),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['contratos'] }),
  })
}

/** Valor do reajuste: percentual do índice sobre a base (valor atual sem o próprio reajuste), em centavos. */
export function valorReajuste(base: number, percentual: number): number {
  return Math.round(base * percentual) / 100
}

/** Dia seguinte (para sugerir o início da prorrogação logo após o fim da vigência atual). */
export function diaSeguinte(iso: string): string {
  const d = new Date(`${iso}T12:00:00Z`)
  d.setUTCDate(d.getUTCDate() + 1)
  return d.toISOString().slice(0, 10)
}

// ---------- Gestores e fiscais ----------

export type PapelResponsavel = 'GESTOR' | 'FISCAL_TECNICO' | 'FISCAL_ADMINISTRATIVO' | 'FISCAL_SETORIAL'

export const PAPEIS: Record<PapelResponsavel, string> = {
  GESTOR: 'Gestor',
  FISCAL_TECNICO: 'Fiscal técnico',
  FISCAL_ADMINISTRATIVO: 'Fiscal administrativo',
  FISCAL_SETORIAL: 'Fiscal setorial',
}

/** O que cada papel faz (Lei 14.133/2021, art. 117; Decreto 11.246/2022), para ajudar quem cadastra. */
export const PAPEIS_AJUDA: Record<PapelResponsavel, string> = {
  GESTOR: 'Coordena a fiscalização, os aditivos, as sanções e o recebimento.',
  FISCAL_TECNICO: 'Acompanha se o objeto é executado como contratado (qualidade, prazos, IMR).',
  FISCAL_ADMINISTRATIVO: 'Confere obrigações trabalhistas, previdenciárias e fiscais da contratada.',
  FISCAL_SETORIAL: 'Acompanha a execução numa Unidade ou local específico (pode haver vários).',
}

export interface DadosResponsavel {
  papel: PapelResponsavel
  substituto: boolean
  nome: string
  identificacao: string | null
  centroCustoId: number | null
  atoDesignacao: string | null
  dataInicio: string | null
  dataPublicacao: string | null
  dataFim: string | null
}

export interface Responsavel {
  id: number
  papel: PapelResponsavel
  descricaoPapel: string
  substituto: boolean
  nome: string
  identificacao: string | null
  centroCusto: RefApoio | null
  atoDesignacao: string | null
  dataInicio: string | null
  dataPublicacao: string | null
  dataFim: string | null
  vigente: boolean
  alteradoEm: string
  alteradoPor: string
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export function useResponsaveis(contratoId: MaybeRefOrGetter<number>) {
  return useQuery({
    queryKey: ['contratos', contratoId, 'responsaveis'],
    queryFn: () => getJson<Responsavel[]>(`/contratos/${toValue(contratoId)}/responsaveis`),
  })
}

export function useSalvarResponsavel(contratoId: MaybeRefOrGetter<number>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ id, versao, dados }: { id: number | null; dados: DadosResponsavel; versao: string | null }) =>
      id
        ? putJson<Responsavel>(`/responsaveis/${id}`, dados, versao)
        : postJson<Responsavel>(`/contratos/${toValue(contratoId)}/responsaveis`, dados),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['contratos', toValue(contratoId)] }),
  })
}

export function useExcluirResponsavel(contratoId: MaybeRefOrGetter<number>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => deleteJson(`/responsaveis/${id}`),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['contratos', toValue(contratoId)] }),
  })
}

// ---------- Anexos ----------

export interface Anexo {
  id: number
  titulo: string
  tipoAnexo: RefApoio
  nomeArquivo: string
  tipoConteudo: string
  tamanho: number
  ativo: boolean
  criadoEm: string
  criadoPor: string
  desativadoEm: string | null
  desativadoPor: string | null
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export function formatarTamanho(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toLocaleString('pt-BR', { maximumFractionDigits: 0 })} KB`
  return `${(bytes / 1024 / 1024).toLocaleString('pt-BR', { maximumFractionDigits: 1 })} MB`
}

/** base: caminho do dono dos anexos na API, ex.: "/contratos/7" ou "/despesas-sem-contrato/3". */
export function useAnexos(base: MaybeRefOrGetter<string>) {
  return useQuery({
    queryKey: computed(() => ['anexos', toValue(base)]),
    queryFn: () => getJson<Anexo[]>(`${toValue(base)}/anexos`),
  })
}

export function useIncluirAnexo(base: MaybeRefOrGetter<string>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ titulo, tipoAnexoId, arquivo }: { titulo: string; tipoAnexoId: number; arquivo: File }) => {
      const corpo = new FormData()
      corpo.append('titulo', titulo)
      corpo.append('tipoAnexoId', String(tipoAnexoId))
      corpo.append('arquivo', arquivo)
      return postForm<Anexo>(`${toValue(base)}/anexos`, corpo)
    },
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['anexos', toValue(base)] }),
  })
}

export function useAlterarTituloAnexo(base: MaybeRefOrGetter<string>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ id, versao, titulo }: { id: number; versao: string; titulo: string }) => putJson<Anexo>(`/anexos/${id}`, { titulo }, versao),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['anexos', toValue(base)] }),
  })
}

export function useDesativarAnexo(base: MaybeRefOrGetter<string>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => postJson<Anexo>(`/anexos/${id}/desativacao`, {}),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['anexos', toValue(base)] }),
  })
}
