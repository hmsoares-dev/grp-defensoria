import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, type MaybeRefOrGetter, toValue } from 'vue'
import { deleteJson, getJson, postJson, putJson } from '../../api/cliente'
import { cores } from '../../tema/temas'

/**
 * Módulo de Gestão de Imóveis, Locações e Utilidades: as Unidades físicas da Defensoria (próprias, cedidas
 * e alugadas) por regional, com contratos e obras ligados, vistorias, AVCB/alvarás, contas de consumo e
 * faturas, gastos de implantação e o custo de cada Unidade.
 */

export type Ocupacao = 'PROPRIO' | 'CEDIDO' | 'ALUGADO'
export type TipoApoio =
  | 'TIPO_IMOVEL'
  | 'CARACTERISTICA'
  | 'CATEGORIA_GASTO'
  | 'TIPO_DOCUMENTO'
  | 'TIPO_SERVICO'
  | 'TIPO_CONTRATO'
export type TipoResposta = 'SIM_NAO' | 'NUMERO' | 'TEXTO'
export type Grupo = 'LOCACAO' | 'CONTRATOS' | 'CONTAS' | 'GASTOS' | 'OBRAS'

/** Como cada tipo de imóvel funciona (decide campos e avisos); o nome do tipo vem da tabela Tipos de imóvel. */
export const OCUPACOES: Record<Ocupacao, { rotulo: string; icone: string; explicacao: string }> = {
  PROPRIO: { rotulo: 'Próprio', icone: 'sym_r_home', explicacao: 'Pede valor do imóvel; sem locador.' },
  CEDIDO: { rotulo: 'Cedido', icone: 'sym_r_handshake', explicacao: 'Pede órgão cedente, termo e fim da cessão (com aviso).' },
  ALUGADO: { rotulo: 'Alugado', icone: 'sym_r_key', explicacao: 'Pede locador e avisa se não houver contrato de locação ligado.' },
}

/** A cor acompanha o tema: ler dentro do computed ou do template, sem copiar o objeto. */
export const GRUPOS: Record<Grupo, { rotulo: string; readonly cor: string; custeio: boolean }> = {
  LOCACAO: { rotulo: 'Locação', get cor() { return cores.primario }, custeio: true },
  CONTRATOS: { rotulo: 'Outros contratos', get cor() { return cores.azul }, custeio: true },
  CONTAS: { rotulo: 'Contas de consumo', get cor() { return cores.ocre }, custeio: true },
  GASTOS: { rotulo: 'Implantação e adaptação', get cor() { return cores.roxo }, custeio: false },
  OBRAS: { rotulo: 'Obras', get cor() { return cores.vinho }, custeio: false },
}

export const TIPOS_APOIO: Record<TipoApoio, { titulo: string; singular: string; rota: string; icone: string; ajuda: string }> = {
  TIPO_IMOVEL: {
    titulo: 'Tipos de imóvel',
    singular: 'tipo de imóvel',
    rota: '/tabelas/imoveis/tipos-imovel',
    icone: 'sym_r_home_work',
    ajuda: 'Próprio, cedido, alugado e outros (comodato, permissão de uso...). Cada tipo funciona como próprio, cedido ou alugado.',
  },
  CARACTERISTICA: {
    titulo: 'Características do imóvel',
    singular: 'característica',
    rota: '/tabelas/imoveis/caracteristicas',
    icone: 'sym_r_checklist',
    ajuda: 'Outras características que aparecem no cadastro de todo imóvel (sim/não, número ou texto).',
  },
  CATEGORIA_GASTO: {
    titulo: 'Categorias de gasto',
    singular: 'categoria de gasto',
    rota: '/tabelas/imoveis/categorias-gasto',
    icone: 'sym_r_category',
    ajuda: 'Como se agrupam os gastos de implantação e adaptação das Unidades.',
  },
  TIPO_DOCUMENTO: {
    titulo: 'Tipos de documento do imóvel',
    singular: 'tipo de documento',
    rota: '/tabelas/imoveis/tipos-documento',
    icone: 'sym_r_verified',
    ajuda: 'AVCB, alvarás, habite-se, laudos e outros documentos com validade.',
  },
  TIPO_SERVICO: {
    titulo: 'Tipos de conta de consumo',
    singular: 'tipo de conta',
    rota: '/tabelas/imoveis/tipos-conta',
    icone: 'sym_r_bolt',
    ajuda: 'Água, energia, condomínio, telecom... A unidade de consumo (kWh, m³) aparece nas faturas.',
  },
  TIPO_CONTRATO: {
    titulo: 'Tipos de contrato do imóvel',
    singular: 'tipo de contrato',
    rota: '/tabelas/imoveis/tipos-contrato',
    icone: 'sym_r_description',
    ajuda: 'Como o contrato se liga à Unidade. “Locação do imóvel” é usado pelo sistema.',
  },
}

export const TIPOS_RESPOSTA: { value: TipoResposta; label: string }[] = [
  { value: 'SIM_NAO', label: 'Sim ou não' },
  { value: 'NUMERO', label: 'Número' },
  { value: 'TEXTO', label: 'Texto' },
]

export const TIPOS_VISTORIA = [
  { value: 'ENTRADA', label: 'Entrada (início da ocupação)' },
  { value: 'PERIODICA', label: 'Periódica' },
  { value: 'EXTRAORDINARIA', label: 'Extraordinária' },
  { value: 'SAIDA', label: 'Saída (devolução)' },
] as const

export const SITUACOES_DOCUMENTO: Record<string, { rotulo: string; cor: string; icone: string }> = {
  VIGENTE: { rotulo: 'Vigente', cor: 'primary', icone: 'sym_r_check_circle' },
  VENCE_EM_BREVE: { rotulo: 'Vence em breve', cor: 'orange-9', icone: 'sym_r_schedule' },
  VENCIDO: { rotulo: 'Vencido', cor: 'negative', icone: 'sym_r_error' },
  SEM_VALIDADE: { rotulo: 'Sem validade', cor: 'grey-8', icone: 'sym_r_all_inclusive' },
}

export const MESES_CURTOS = ['jan', 'fev', 'mar', 'abr', 'mai', 'jun', 'jul', 'ago', 'set', 'out', 'nov', 'dez']

// ---------- Tipos ----------

export interface ItemApoio {
  id: number
  tipo: TipoApoio
  codigo: string | null
  descricao: string
  tipoResposta: TipoResposta | null
  unidadeMedida: string | null
  natureza: Ocupacao | null
  ativo: boolean
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export interface DadosItemApoio {
  descricao: string
  tipoResposta: TipoResposta | null
  unidadeMedida: string | null
  natureza: Ocupacao | null
  ativo: boolean
}

export interface DadosImovel {
  nome: string
  sigla: string | null
  /** Vale quando as Unidades do imóvel não dizem qual é a Regional. */
  regionalId: number | null
  /** Unidades da Defensoria que ficam no imóvel. */
  unidades: number[]
  tipoImovelId: number | null
  ativo: boolean
  cep: string | null
  logradouro: string | null
  numero: string | null
  complemento: string | null
  bairro: string | null
  municipio: string
  uf: string
  matricula: string | null
  cartorio: string | null
  inscricaoIptu: string | null
  proprietario: string | null
  instrumentoCessao: string | null
  cessaoFim: string | null
  dataOcupacao: string | null
  dataDesocupacao: string | null
  valorImovel: number | null
  areaTerreno: number | null
  areaConstruida: number | null
  pisos: number | null
  elevadores: number | null
  vagasServidores: number | null
  vagasVisitantes: number | null
  vagasPcd: number | null
  acessosEntrada: number | null
  observacao: string | null
  /** id da característica → resposta ("SIM"/"NAO", número ou texto). */
  caracteristicas: Record<string, string>
}

export interface UnidadeRef {
  id: number
  nome: string
}

export interface Imovel extends Omit<DadosImovel, 'unidades'> {
  id: number
  unidades: UnidadeRef[]
  regional: string | null
  tipoImovel: string
  ocupacao: Ocupacao
  criadoPor: string
  criadoEm: string
  alteradoPor: string | null
  alteradoEm: string | null
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export interface ImovelResumo {
  id: number
  nome: string
  sigla: string | null
  regionalId: number | null
  regional: string | null
  unidades: UnidadeRef[]
  tipoImovelId: number
  tipoImovel: string
  ocupacao: Ocupacao
  endereco: string
  municipio: string
  areaConstruida: number | null
  ativo: boolean
}

export interface ContratoResumo {
  id: number
  numero: number
  ano: number
  numeroAno: string
  processo: string
  situacao: string
  objeto: string
  valorAtual: number
  dataInicioVigencia: string
  dataFinal: string | null
  fornecedores: string[]
}

export interface Alteracao {
  id: number
  especie: 'ADITIVO' | 'REAJUSTE'
  nome: string
  tipo: string | null
  indice: string | null
  percentual: number | null
  valor: number
  dataAssinatura: string | null
  dataInicioVigencia: string | null
  dataFinal: string | null
}

export interface VinculoContrato {
  id: number
  tipoContratoId: number
  tipoContrato: string
  locacao: boolean
  percentualRateio: number
  observacao: string | null
  contrato: ContratoResumo
  comReajuste: boolean
  indiceReajuste: string | null
  dataBaseReajuste: string | null
  proximoReajuste: string | null
  alteracoes: Alteracao[]
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export interface ObraDoImovel {
  vinculoId: number
  obraId: number
  nome: string
  observacao: string | null
  situacaoCodigo: number | null
  situacaoDescricao: string | null
  dataInicio: string | null
  recebimentoDefinitivo: string | null
  contrato: ContratoResumo | null
}

export interface ObraOpcao {
  id: number
  nome: string
  contrato: string | null
  situacao: string | null
}

export interface DadosVistoria {
  dataVistoria: string | null
  tipo: string | null
  responsavel: string
  resultado: 'SEM_PENDENCIAS' | 'COM_PENDENCIAS'
  descricao: string | null
  pendencias: string | null
  proximaVistoria: string | null
}

export interface Vistoria extends DadosVistoria {
  id: number
  criadoPor: string
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export interface DadosDocumento {
  tipoDocumentoId: number | null
  numero: string | null
  orgaoEmissor: string | null
  dataEmissao: string | null
  dataValidade: string | null
  observacao: string | null
}

export interface DocumentoImovel extends DadosDocumento {
  id: number
  tipoDocumento: string
  situacao: 'VIGENTE' | 'VENCE_EM_BREVE' | 'VENCIDO' | 'SEM_VALIDADE'
  substituido: boolean
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export interface DadosFatura {
  ano: number
  mes: number
  vencimento: string | null
  valor: number | null
  consumo: number | null
  numeroDocumento: string | null
  dataPagamento: string | null
  observacao: string | null
}

export interface Fatura extends DadosFatura {
  id: number
  valor: number
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export interface DadosConta {
  tipoServicoId: number | null
  fornecedor: string
  identificador: string | null
  contratoId: number | null
  diaVencimento: number | null
  ativo: boolean
  observacao: string | null
}

export interface Conta extends DadosConta {
  id: number
  tipoServico: string
  unidadeConsumo: string | null
  contrato: string | null
  faturas: Fatura[]
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export interface DadosGasto {
  categoriaId: number | null
  dataGasto: string | null
  descricao: string
  valor: number | null
  fornecedor: string | null
  documento: string | null
  processo: string | null
  contratoId: number | null
  observacao: string | null
}

export interface GastoImovel extends DadosGasto {
  id: number
  categoria: string
  valor: number
  contrato: string | null
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export interface Alerta {
  imovelId: number
  imovel: string
  gravidade: 'VENCIDO' | 'ATENCAO'
  mensagem: string
  data: string | null
  aba: string
}

export interface AnoCusto {
  ano: number
  porGrupo: Record<Grupo, number>
  custeio: number
  investimento: number
  total: number
}

export interface Custo {
  anos: AnoCusto[]
  detalhes: { grupo: Grupo; descricao: string; valor: number }[]
  totalCusteio: number
  totalInvestimento: number
  total: number
  custeio12Meses: number
  mediaMensal: number
  custoM2Ano: number | null
  periodo12Meses: string
}

export interface LinhaPainel {
  imovelId: number
  nome: string
  sigla: string | null
  regionalId: number | null
  tipoImovelId: number
  ocupacao: Ocupacao
  municipio: string
  areaConstruida: number | null
  custeio: number
  investimento: number
  total: number
  custoM2: number | null
  investimentoAcumulado: number
  porGrupo: Record<Grupo, number>
  avisos: number
  vencidos: number
}

export interface Painel {
  ano: number
  unidades: LinhaPainel[]
  avisos: Alerta[]
}

// ---------- Consultas ----------

export function useApoioImoveis(tipo: MaybeRefOrGetter<TipoApoio>) {
  return useQuery({
    queryKey: ['imoveis', 'apoio', computed(() => toValue(tipo))],
    queryFn: () => getJson<ItemApoio[]>(`/apoio-imoveis/${toValue(tipo)}`),
    staleTime: 60_000,
  })
}

/** Opções ativas de uma tabela de apoio (mais a já escolhida, mesmo inativa). */
export function opcoesApoio(itens: ItemApoio[] | undefined, atual?: number | null) {
  return (itens ?? []).filter((i) => i.ativo || i.id === atual).map((i) => ({ value: i.id, label: i.descricao }))
}

export function useImoveis() {
  return useQuery({ queryKey: ['imoveis', 'lista'], queryFn: () => getJson<ImovelResumo[]>('/imoveis') })
}

export function useImovel(id: MaybeRefOrGetter<number | null>) {
  const i = computed(() => toValue(id))
  return useQuery({
    queryKey: ['imoveis', 'imovel', i],
    queryFn: () => getJson<Imovel>(`/imoveis/${i.value}`),
    enabled: computed(() => i.value != null),
  })
}

function porImovel<T>(chave: string, id: MaybeRefOrGetter<number>) {
  const i = computed(() => toValue(id))
  return useQuery({
    queryKey: ['imoveis', chave, i],
    queryFn: () => getJson<T>(`/imoveis/${i.value}/${chave}`),
    enabled: computed(() => !!i.value),
  })
}

export const useContratosDoImovel = (id: MaybeRefOrGetter<number>) => porImovel<VinculoContrato[]>('contratos', id)
export const useObrasDoImovel = (id: MaybeRefOrGetter<number>) => porImovel<ObraDoImovel[]>('obras', id)
export const useVistorias = (id: MaybeRefOrGetter<number>) => porImovel<Vistoria[]>('vistorias', id)
export const useDocumentos = (id: MaybeRefOrGetter<number>) => porImovel<DocumentoImovel[]>('documentos', id)
export const useContas = (id: MaybeRefOrGetter<number>) => porImovel<Conta[]>('contas', id)
export const useGastos = (id: MaybeRefOrGetter<number>) => porImovel<GastoImovel[]>('gastos', id)
export const useCusto = (id: MaybeRefOrGetter<number>) => porImovel<{ custo: Custo; avisos: Alerta[] }>('custo', id)

export function useContratosDisponiveis(texto: MaybeRefOrGetter<string>) {
  const t = computed(() => toValue(texto).trim())
  return useQuery({
    queryKey: ['imoveis', 'contratos-disponiveis', t],
    queryFn: () => getJson<ContratoResumo[]>(`/imoveis/contratos-disponiveis?texto=${encodeURIComponent(t.value)}`),
  })
}

export function useObrasDisponiveis(texto: MaybeRefOrGetter<string>) {
  const t = computed(() => toValue(texto).trim())
  return useQuery({
    queryKey: ['imoveis', 'obras-disponiveis', t],
    queryFn: () => getJson<ObraOpcao[]>(`/imoveis/obras-disponiveis?texto=${encodeURIComponent(t.value)}`),
  })
}

export function usePainelImoveis(filtro: MaybeRefOrGetter<{ ano: number; regionalId: number | null }>) {
  const qs = computed(() => {
    const f = toValue(filtro)
    return `?ano=${f.ano}${f.regionalId ? `&regionalId=${f.regionalId}` : ''}`
  })
  return useQuery({ queryKey: ['imoveis', 'painel', qs], queryFn: () => getJson<Painel>(`/imoveis/painel${qs.value}`) })
}

// ---------- Alterações ----------

function useAlteracao<V>(fn: (v: V) => Promise<unknown>) {
  const cliente = useQueryClient()
  return useMutation({ mutationFn: fn, onSuccess: () => cliente.invalidateQueries({ queryKey: ['imoveis'] }) })
}

export function useSalvarImovel() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ id, versao, dados }: { id: number | null; dados: DadosImovel; versao: string | null }) =>
      id == null ? postJson<Imovel>('/imoveis', dados) : putJson<Imovel>(`/imoveis/${id}`, dados, versao),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['imoveis'] }),
  })
}

export const useExcluirImovel = () => useAlteracao((id: number) => deleteJson(`/imoveis/${id}`))

/** Inclui (sem id) ou altera um registro do imóvel; base = "contratos", "vistorias", "contas/12/faturas"... */
export function useSalvarRegistro(imovelId: MaybeRefOrGetter<number>) {
  return useAlteracao(({ base, id, versao, dados }: { base: string; id: number | null; dados: unknown; versao: string | null }) => {
    const url = `/imoveis/${toValue(imovelId)}/${base}`
    return id == null ? postJson(url, dados) : putJson(`${url}/${id}`, dados, versao)
  })
}

export function useExcluirRegistro(imovelId: MaybeRefOrGetter<number>) {
  return useAlteracao(({ base, id }: { base: string; id: number }) => deleteJson(`/imoveis/${toValue(imovelId)}/${base}/${id}`))
}

export function useSalvarApoio() {
  return useAlteracao(({ tipo, id, versao, dados }: { tipo: TipoApoio; id: number | null; dados: DadosItemApoio; versao: string | null }) =>
    id == null ? postJson(`/apoio-imoveis/${tipo}`, dados) : putJson(`/apoio-imoveis/${tipo}/${id}`, dados, versao),
  )
}

export const useExcluirApoio = () =>
  useAlteracao(({ tipo, id }: { tipo: TipoApoio; id: number }) => deleteJson(`/apoio-imoveis/${tipo}/${id}`))

// ---------- Auxiliares ----------

export function imovelVazio(): DadosImovel {
  return {
    nome: '',
    sigla: null,
    regionalId: null,
    unidades: [],
    tipoImovelId: null,
    ativo: true,
    cep: null,
    logradouro: null,
    numero: null,
    complemento: null,
    bairro: null,
    municipio: '',
    uf: 'SP',
    matricula: null,
    cartorio: null,
    inscricaoIptu: null,
    proprietario: null,
    instrumentoCessao: null,
    cessaoFim: null,
    dataOcupacao: null,
    dataDesocupacao: null,
    valorImovel: null,
    areaTerreno: null,
    areaConstruida: null,
    pisos: null,
    elevadores: null,
    vagasServidores: null,
    vagasVisitantes: null,
    vagasPcd: null,
    acessosEntrada: null,
    observacao: null,
    caracteristicas: {},
  }
}

export function dadosDoImovel(i: Imovel): DadosImovel {
  const d = imovelVazio()
  for (const k of Object.keys(d) as (keyof DadosImovel)[]) {
    ;(d as unknown as Record<string, unknown>)[k] = i[k]
  }
  d.unidades = i.unidades.map((u) => u.id)
  d.caracteristicas = { ...(i.caracteristicas ?? {}) }
  return d
}

/** Resposta de característica para mostrar: SIM/NAO viram Sim/Não. */
export function respostaLegivel(valor: string | undefined, item: ItemApoio): string {
  if (valor == null || valor === '') return '—'
  if (item.tipoResposta === 'SIM_NAO') return valor === 'SIM' ? 'Sim' : 'Não'
  if (item.tipoResposta === 'NUMERO') return `${valor.replace('.', ',')}${item.unidadeMedida ? ` ${item.unidadeMedida}` : ''}`
  return valor
}

export function competenciaCurta(ano: number, mes: number) {
  return `${MESES_CURTOS[mes - 1]}/${ano}`
}

const numero = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 2 })
export function formatarNumero(v: number | null | undefined, sufixo = ''): string {
  return v == null ? '—' : `${numero.format(v)}${sufixo}`
}
