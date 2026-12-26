import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, type MaybeRefOrGetter, toValue } from 'vue'
import { cabecalhos, deleteJson, ErroApi, getJson, postForm, postJson, putJson, VERSAO_NOVA } from '../../api/cliente'
import { hojeIso } from '../receita/formato'
import { valeEm } from '../tabelas/listas'

/**
 * Módulo de Obras: cadastro da obra (ligada a um contrato), situações e arquivos JSON do Audesp (TCE-SP):
 * Ajuste, Dados Adicionais de Obras, Empenho e Atualização Semestral.
 */

export interface ItemDominio {
  codigo: number
  descricao: string
}

/** Um período de um item das listas do TCE-SP (Tabelas, Listas do sistema). */
export interface PeriodoDominio extends ItemDominio {
  inicio: string
  fim: string | null
}

export interface Dominios {
  categoria: PeriodoDominio[]
  tipoObjeto: PeriodoDominio[]
  tipoContrato: PeriodoDominio[]
  regimeExecucao: PeriodoDominio[]
  areaAtuacao: PeriodoDominio[]
  tipoObraServico: PeriodoDominio[]
  situacaoObra: PeriodoDominio[]
  fonteRecurso: PeriodoDominio[]
}

export type GrupoSituacao = 'SEM_SITUACAO' | 'EM_EXECUCAO' | 'ATRASADA' | 'PARALISADA' | 'ENCERRADA'

export const GRUPOS_SITUACAO: Record<GrupoSituacao, { rotulo: string; cor: string; icone: string }> = {
  SEM_SITUACAO: { rotulo: 'Sem situação', cor: 'grey-7', icone: 'sym_r_help' },
  EM_EXECUCAO: { rotulo: 'Em execução', cor: 'primary', icone: 'sym_r_construction' },
  ATRASADA: { rotulo: 'Atrasada', cor: 'warning', icone: 'sym_r_schedule' },
  PARALISADA: { rotulo: 'Paralisada', cor: 'negative', icone: 'sym_r_pause_circle' },
  ENCERRADA: { rotulo: 'Encerrada', cor: 'grey-8', icone: 'sym_r_task_alt' },
}

export type DocumentoAudesp = 'AJUSTE' | 'DADOS_ADICIONAIS' | 'ATUALIZACAO_SEMESTRAL' | 'EMPENHO' | 'TERMO_ADITIVO' | 'FARO'

export interface Pessoa {
  tipoPessoa: 'JURIDICA' | 'FISICA'
  documento: string
  nome: string
}

export interface ContratoObra {
  id: number
  unidadeGestoraId: number
  unidadeGestoraCodigo: string
  unidadeGestoraNome: string
  ugComCodigosAudesp: boolean
  numeroAno: string
  processo: string | null
  situacao: string
  objeto: string
  formaContratacao: string | null
  numeroLicitacao: string | null
  valorOriginal: number
  valorAtual: number
  dataAssinatura: string | null
  dataInicioVigencia: string | null
  dataFinal: string | null
  dataFinalAtual: string | null
  fornecedores: Pessoa[]
}

export interface Situacao {
  id: number
  codigo: number
  descricao: string
  grupo: GrupoSituacao
  dataSituacao: string
  dataParalisacao: string | null
  motivo: string | null
  criadoEm: string
  criadoPor: string
}

export interface ObraResumo {
  id: number
  nome: string
  categoria: ItemDominio
  tipoObraServico: ItemDominio | null
  contrato: ContratoObra
  situacaoAtual: Situacao | null
  grupo: GrupoSituacao
  local: string | null
}

export interface Endereco {
  municipioAudesp: number | null
  municipioNome: string | null
  descricao: string
  latitude: number | null
  longitude: number | null
}

export interface Licenca {
  tipo: string
  numero: string
  dataEmissao: string | null
  dataValidade: string | null
}

/** Campos que o usuário edita (igual ao corpo do POST/PUT, sem o contrato). */
export interface DadosObra {
  nome: string
  categoria: number | null
  tipoObjeto: number
  tipoContrato: number
  codigoContratoAudesp: string | null
  codigoEditalAudesp: string | null
  itensLicitacao: string | null
  numeroParcelas: number | null
  valorParcela: number | null
  /** PJ, PF ou PE (pessoa estrangeira), como no Audesp. */
  subcontratadaTipoPessoa: 'PJ' | 'PF' | 'PE' | null
  subcontratadaDocumento: string | null
  subcontratadaNome: string | null
  fonteRecursoAudesp: number | null
  areaAtuacao: number | null
  tipoObraServico: number | null
  regimeExecucao: number | null
  remanescente: boolean
  codigoEditalRemanescente: string | null
  licencaAmbiental: boolean
  dataInicioObra: string | null
  prazoExecucaoDias: number | null
  responsavelTecnico: string | null
  artRrt: string | null
  observacao: string | null
  enderecos: Endereco[]
  licencas: Licenca[]
}

export interface Obra extends Omit<DadosObra, 'categoria' | 'tipoObraServico' | 'regimeExecucao'> {
  id: number
  contrato: ContratoObra
  situacaoAtual: Situacao | null
  grupo: GrupoSituacao
  categoria: number
  tipoObraServico: number
  regimeExecucao: number
  dataPrevistaTermino: string | null
  criadoEm: string
  criadoPor: string
  alteradoEm: string
  alteradoPor: string
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export function obraVazia(): DadosObra {
  return {
    nome: '',
    categoria: 7,
    tipoObjeto: 19,
    tipoContrato: 1,
    codigoContratoAudesp: null,
    codigoEditalAudesp: null,
    itensLicitacao: null,
    numeroParcelas: null,
    valorParcela: null,
    subcontratadaTipoPessoa: null,
    subcontratadaDocumento: null,
    subcontratadaNome: null,
    fonteRecursoAudesp: 1,
    areaAtuacao: null,
    tipoObraServico: null,
    regimeExecucao: null,
    remanescente: false,
    codigoEditalRemanescente: null,
    licencaAmbiental: false,
    dataInicioObra: null,
    prazoExecucaoDias: null,
    responsavelTecnico: null,
    artRrt: null,
    observacao: null,
    enderecos: [enderecoVazio()],
    licencas: [],
  }
}

export function enderecoVazio(): Endereco {
  return { municipioAudesp: null, municipioNome: null, descricao: '', latitude: null, longitude: null }
}

export function dadosDaObra(o: Obra): DadosObra {
  return {
    nome: o.nome,
    categoria: o.categoria,
    tipoObjeto: o.tipoObjeto,
    tipoContrato: o.tipoContrato,
    codigoContratoAudesp: o.codigoContratoAudesp,
    codigoEditalAudesp: o.codigoEditalAudesp,
    itensLicitacao: o.itensLicitacao,
    numeroParcelas: o.numeroParcelas,
    valorParcela: o.valorParcela,
    subcontratadaTipoPessoa: o.subcontratadaTipoPessoa,
    subcontratadaDocumento: o.subcontratadaDocumento,
    subcontratadaNome: o.subcontratadaNome,
    fonteRecursoAudesp: o.fonteRecursoAudesp,
    areaAtuacao: o.areaAtuacao,
    tipoObraServico: o.tipoObraServico,
    regimeExecucao: o.regimeExecucao,
    remanescente: o.remanescente,
    codigoEditalRemanescente: o.codigoEditalRemanescente,
    licencaAmbiental: o.licencaAmbiental,
    dataInicioObra: o.dataInicioObra,
    prazoExecucaoDias: o.prazoExecucaoDias,
    responsavelTecnico: o.responsavelTecnico,
    artRrt: o.artRrt,
    observacao: o.observacao,
    enderecos: o.enderecos.length ? o.enderecos.map((e) => ({ ...e })) : [enderecoVazio()],
    licencas: o.licencas.map((l) => ({ ...l })),
  }
}

/** Paralisada: códigos 30 a 49 (pede a data da paralisação); 49 pede o motivo; 90+ encerra a obra. */
export function situacaoParalisada(codigo: number | null): boolean {
  return codigo != null && codigo >= 30 && codigo <= 49
}

export function situacaoEncerrada(codigo: number | null): boolean {
  return codigo != null && codigo >= 90
}

export interface Envio {
  id: number
  documento: DocumentoAudesp
  referencia: string
  retificacao: boolean
  protocolo: string | null
  dataEnvio: string
  registradoEm: string
  registradoPor: string
}

export interface DocumentoConferencia {
  documento: DocumentoAudesp
  referencia: string
  titulo: string
  pendencias: string[]
  /** Avisos que não impedem gerar (prazo do FARO, contas da planilha etc.). */
  avisos: string[]
  ultimoEnvio: Envio | null
}

export interface LinhaSemestral {
  obra: ObraResumo
  situacao: Situacao | null
  dataSituacao: string | null
  pendencias: string[]
  envio: Envio | null
}

// ---------- Consultas ----------

export function useDominiosObras() {
  return useQuery({ queryKey: ['obras', 'dominios'], queryFn: () => getJson<Dominios>('/obras/dominios') })
}

export interface FiltrosObra {
  texto: string | null
  situacao: GrupoSituacao | null
  unidadeGestoraId: number | null
}

export function parametrosObra(f: FiltrosObra): string {
  const p = new URLSearchParams()
  if (f.texto?.trim()) p.set('texto', f.texto.trim())
  if (f.situacao) p.set('situacao', f.situacao)
  if (f.unidadeGestoraId) p.set('unidadeGestoraId', String(f.unidadeGestoraId))
  const s = p.toString()
  return s ? `?${s}` : ''
}

export function useObras(filtros: MaybeRefOrGetter<FiltrosObra>) {
  const qs = computed(() => parametrosObra(toValue(filtros)))
  return useQuery({ queryKey: ['obras', 'lista', qs], queryFn: () => getJson<ObraResumo[]>(`/obras${qs.value}`) })
}

export function useObra(id: MaybeRefOrGetter<number | null>) {
  return useQuery({
    queryKey: ['obras', 'obra', computed(() => toValue(id))],
    queryFn: () => getJson<Obra>(`/obras/${toValue(id)}`),
    enabled: computed(() => toValue(id) != null),
  })
}

export function useContratosDisponiveis(texto: MaybeRefOrGetter<string>) {
  const t = computed(() => toValue(texto).trim())
  return useQuery({
    queryKey: ['obras', 'contratos-disponiveis', t],
    queryFn: () =>
      getJson<ContratoObra[]>(`/obras/contratos-disponiveis${t.value ? `?texto=${encodeURIComponent(t.value)}` : ''}`),
  })
}

export function useSituacoes(obraId: MaybeRefOrGetter<number>) {
  return useQuery({
    queryKey: ['obras', 'situacoes', computed(() => toValue(obraId))],
    queryFn: () => getJson<Situacao[]>(`/obras/${toValue(obraId)}/situacoes`),
  })
}

export function useConferenciaAudesp(obraId: MaybeRefOrGetter<number>) {
  return useQuery({
    queryKey: ['obras', 'audesp', computed(() => toValue(obraId))],
    queryFn: () => getJson<DocumentoConferencia[]>(`/obras/${toValue(obraId)}/audesp`),
  })
}

export function useEnvios(obraId: MaybeRefOrGetter<number>) {
  return useQuery({
    queryKey: ['obras', 'envios', computed(() => toValue(obraId))],
    queryFn: () => getJson<Envio[]>(`/obras/${toValue(obraId)}/envios`),
  })
}

export function useAtualizacaoSemestral(filtro: MaybeRefOrGetter<{ ano: number; mes: number; unidadeGestoraId: number | null }>) {
  const qs = computed(() => parametrosSemestre(toValue(filtro)))
  return useQuery({
    queryKey: ['obras', 'semestral', qs],
    queryFn: () => getJson<LinhaSemestral[]>(`/obras/atualizacao-semestral${qs.value}`),
  })
}

export function parametrosSemestre(f: { ano: number; mes: number; unidadeGestoraId: number | null }): string {
  const p = new URLSearchParams({ ano: String(f.ano), mes: String(f.mes) })
  if (f.unidadeGestoraId) p.set('unidadeGestoraId', String(f.unidadeGestoraId))
  return `?${p.toString()}`
}

// ---------- Alterações ----------

function invalidarObras(cliente: ReturnType<typeof useQueryClient>) {
  return cliente.invalidateQueries({ queryKey: ['obras'] })
}

export function useSalvarObra() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ id, versao, contratoId, dados }: { id: number | null; contratoId: number | null; dados: DadosObra; versao: string | null }) =>
      id == null ? postJson<Obra>('/obras', { contratoId, ...dados }) : putJson<Obra>(`/obras/${id}`, dados, versao),
    onSuccess: () => invalidarObras(cliente),
  })
}

export function useExcluirObra() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => deleteJson(`/obras/${id}`),
    onSuccess: () => invalidarObras(cliente),
  })
}

export interface NovaSituacao {
  codigo: number | null
  dataSituacao: string | null
  dataParalisacao: string | null
  motivo: string | null
}

export function useIncluirSituacao(obraId: MaybeRefOrGetter<number>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (s: NovaSituacao) => postJson<Situacao>(`/obras/${toValue(obraId)}/situacoes`, s),
    onSuccess: () => invalidarObras(cliente),
  })
}

export function useExcluirSituacao(obraId: MaybeRefOrGetter<number>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (situacaoId: number) => deleteJson(`/obras/${toValue(obraId)}/situacoes/${situacaoId}`),
    onSuccess: () => invalidarObras(cliente),
  })
}

export interface NovoEnvio {
  documento: DocumentoAudesp
  referencia: string
  protocolo: string | null
  dataEnvio: string | null
}

export function useRegistrarEnvio(obraId: MaybeRefOrGetter<number>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (e: NovoEnvio) => postJson<Envio>(`/obras/${toValue(obraId)}/envios`, e),
    onSuccess: () => invalidarObras(cliente),
  })
}

export function useExcluirEnvio(obraId: MaybeRefOrGetter<number>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (envioId: number) => deleteJson(`/obras/${toValue(obraId)}/envios/${envioId}`),
    onSuccess: () => invalidarObras(cliente),
  })
}

export function useRegistrarEnviosSemestre() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (r: { ano: number; mes: number; obraIds: number[]; dataEnvio: string | null; protocolo: string | null }) =>
      postJson<Envio[]>('/obras/atualizacao-semestral/envios', r),
    onSuccess: () => invalidarObras(cliente),
  })
}

// ---------- Arquivos ----------

export function urlArquivoAudesp(obraId: number, documento: DocumentoAudesp, referencia: string): string {
  const p = new URLSearchParams({ documento })
  if (referencia) p.set('referencia', referencia)
  return `/obras/${obraId}/audesp/arquivo?${p.toString()}`
}

/**
 * Baixa um arquivo da API. Se a API recusar (por exemplo, dado faltando para o TCE-SP),
 * lança ErroApi com a mensagem para mostrar ao usuário, em vez de abrir uma página de erro.
 */
export async function baixarArquivo(caminho: string, nomePadrao: string): Promise<void> {
  const resposta = await fetch(`/api/v1${caminho}`, { headers: cabecalhos() })
  if (!resposta.ok) {
    let mensagem = `Não foi possível gerar o arquivo (erro ${resposta.status}).`
    try {
      const corpo = await resposta.json()
      if (corpo?.detail) mensagem = corpo.detail
    } catch {
      // sem corpo JSON
    }
    throw new ErroApi(resposta.status, mensagem)
  }
  const nome = nomeDoArquivo(resposta.headers.get('Content-Disposition')) ?? nomePadrao
  const blob = await resposta.blob()
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = nome
  document.body.appendChild(a)
  a.click()
  a.remove()
  URL.revokeObjectURL(url)
}

/** Lê o nome do arquivo do cabeçalho Content-Disposition (filename* em UTF-8 ou filename). */
export function nomeDoArquivo(cabecalho: string | null): string | null {
  if (!cabecalho) return null
  const utf8 = /filename\*=UTF-8''([^;]+)/i.exec(cabecalho)
  if (utf8?.[1]) return decodeURIComponent(utf8[1])
  const simples = /filename="?([^";]+)"?/i.exec(cabecalho)
  return simples?.[1] ?? null
}

// ---------- Formatação ----------

/** "2026-12" -> "2º semestre de 2026"; "2026-06" -> "1º semestre de 2026". Vazio: "". */
export function rotuloReferencia(referencia: string): string {
  const m = /^(\d{4})-(\d{2})$/.exec(referencia)
  if (!m) return referencia
  return `${m[2] === '06' ? '1º' : '2º'} semestre de ${m[1]}`
}

export const ROTULOS_DOCUMENTO: Record<DocumentoAudesp, string> = {
  AJUSTE: 'Ajuste (contrato)',
  DADOS_ADICIONAIS: 'Dados Adicionais de Obras',
  ATUALIZACAO_SEMESTRAL: 'Atualização Semestral de Obras',
  EMPENHO: 'Empenho',
  TERMO_ADITIVO: 'Termo aditivo',
  FARO: 'Planilha orçamentária (FARO)',
}

/**
 * Itens em uso hoje ou na data do fato, mais o que o registro já tem. Cada item vem uma vez, com o nome da data do fato.
 */
export function opcoesDominio(itens: PeriodoDominio[] | undefined, { comCodigo = true, atual = null as number | null, data = null as string | null } = {}) {
  const hoje = hojeIso()
  const todos = itens ?? []
  return [...new Set(todos.map((i) => i.codigo))].flatMap((codigo) => {
    const periodos = todos.filter((i) => i.codigo === codigo)
    const i = (data && periodos.find((p) => valeEm(p, data))) || periodos.find((p) => valeEm(p, hoje)) || (codigo === atual ? periodos[0] : null)
    return i ? [{ value: codigo, label: comCodigo ? `${codigo} - ${i.descricao}` : i.descricao }] : []
  })
}

// ---------- Planilha orçamentária (FARO) ----------

export interface ItemPlanilha {
  fonte: string
  dataBase: string
  etapa: string
  subetapa: string
  codigo: string
  descricao: string
  unidade: string
  quantidade: number
  custoUnitario: number
  custoTotal: number
  bdi: number
  precoUnitario: number
  precoTotal: number
}

export interface Planilha {
  itens: ItemPlanilha[]
  custoTotal: number
  precoTotal: number
  avisos: string[]
  /** Contrato acima do limite (Tabelas, Regras do sistema): o TCE-SP exige a planilha no FARO. */
  exigeFaro: boolean
  limiteFaro: number
  arquivo: string | null
  importadaEm: string | null
  importadaPor: string | null
}

export function usePlanilha(obraId: MaybeRefOrGetter<number>) {
  return useQuery({
    queryKey: ['obras', 'planilha', computed(() => toValue(obraId))],
    queryFn: () => getJson<Planilha>(`/obras/${toValue(obraId)}/planilha`),
  })
}

export function useImportarPlanilha(obraId: MaybeRefOrGetter<number>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (arquivo: File) => {
      const f = new FormData()
      f.append('arquivo', arquivo)
      return postForm<Planilha>(`/obras/${toValue(obraId)}/planilha`, f)
    },
    onSuccess: () => invalidarObras(cliente),
  })
}

export function useExcluirPlanilha(obraId: MaybeRefOrGetter<number>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: () => deleteJson(`/obras/${toValue(obraId)}/planilha`),
    onSuccess: () => invalidarObras(cliente),
  })
}

/** Itens agrupados por etapa, na ordem da planilha, com o subtotal de cada etapa. */
export function agruparPorEtapa(itens: ItemPlanilha[]) {
  const grupos: { etapa: string; itens: ItemPlanilha[]; custoTotal: number; precoTotal: number }[] = []
  for (const i of itens) {
    let g = grupos.find((x) => x.etapa === i.etapa)
    if (!g) {
      g = { etapa: i.etapa, itens: [], custoTotal: 0, precoTotal: 0 }
      grupos.push(g)
    }
    g.itens.push(i)
    g.custoTotal = Math.round((g.custoTotal + i.custoTotal) * 100) / 100
    g.precoTotal = Math.round((g.precoTotal + i.precoTotal) * 100) / 100
  }
  return grupos
}

export const URL_MODELO_PLANILHA_FARO = '/api/v1/obras/planilha-modelo'

// ---------- Termos aditivos ----------

export interface Termo {
  aditivoId: number
  sequencia: number
  nome: string
  tipo: string | null
  valor: number
  dataAssinatura: string | null
  dataFinal: string | null
  codigoTermoAudesp: string | null
  numeroTermo: string | null
  alteraFornecedor: boolean
  alteraValorUnitario: boolean
  fundamentoLegal: string | null
  /** Nula enquanto não há registro gravado. */
  versao: string | null
}

export interface DadosTermo {
  codigoTermoAudesp: string | null
  numeroTermo: string | null
  alteraFornecedor: boolean
  alteraValorUnitario: boolean
  fundamentoLegal: string | null
}

export function useTermos(obraId: MaybeRefOrGetter<number>) {
  return useQuery({
    queryKey: ['obras', 'termos', computed(() => toValue(obraId))],
    queryFn: () => getJson<Termo[]>(`/obras/${toValue(obraId)}/termos`),
  })
}

export function useSalvarTermo(obraId: MaybeRefOrGetter<number>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ aditivoId, versao, dados }: { aditivoId: number; versao: string | null; dados: DadosTermo }) =>
      putJson<Termo>(`/obras/${toValue(obraId)}/termos/${aditivoId}`, dados, versao ?? VERSAO_NOVA),
    onSuccess: () => invalidarObras(cliente),
  })
}

// ---------- Cronograma físico-financeiro (gestão interna) ----------

export interface ParcelaCronograma {
  etapa: string
  /** "AAAA-MM" */
  mes: string
  valor: number
}

export interface EtapaCronograma {
  etapa: string
  valorPlanilha: number
  previsto: number
  realizado: number
  percentualRealizado: number
}

export interface MesCronograma {
  mes: string
  previsto: number
  previstoAcumulado: number
  percentualPrevistoAcumulado: number
  realizado: number
  realizadoAcumulado: number
  percentualRealizadoAcumulado: number
}

export interface Cronograma {
  valorTotal: number
  etapas: EtapaCronograma[]
  parcelas: ParcelaCronograma[]
  realizados: ParcelaCronograma[]
  meses: MesCronograma[]
  avisos: string[]
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export function useCronograma(obraId: MaybeRefOrGetter<number>) {
  return useQuery({
    queryKey: ['obras', 'cronograma', computed(() => toValue(obraId))],
    queryFn: () => getJson<Cronograma>(`/obras/${toValue(obraId)}/cronograma`),
  })
}

export function useSalvarCronograma(obraId: MaybeRefOrGetter<number>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ parcelas, versao }: { parcelas: ParcelaCronograma[]; versao: string }) =>
      putJson<Cronograma>(`/obras/${toValue(obraId)}/cronograma`, { parcelas }, versao),
    onSuccess: () => invalidarObras(cliente),
  })
}

const MESES_CURTOS = ['jan', 'fev', 'mar', 'abr', 'mai', 'jun', 'jul', 'ago', 'set', 'out', 'nov', 'dez']

/** "2026-10" → "out/2026" */
export function rotuloMes(mes: string): string {
  const [ano, m] = mes.split('-')
  return `${MESES_CURTOS[Number(m) - 1]}/${ano}`
}

/** "2026-11" + 3 → "2027-02" */
export function somarMeses(mes: string, n: number): string {
  const [ano, m] = mes.split('-').map(Number)
  const total = ano * 12 + (m - 1) + n
  return `${Math.floor(total / 12)}-${String((total % 12) + 1).padStart(2, '0')}`
}

/** Quantos meses de "inicio" a "fim", contando os dois ("2026-10" a "2026-12" → 3). */
export function mesesEntre(inicio: string, fim: string): number {
  const [a1, m1] = inicio.split('-').map(Number)
  const [a2, m2] = fim.split('-').map(Number)
  return (a2 * 12 + m2) - (a1 * 12 + m1) + 1
}

// ---------- Medições ----------

export type SituacaoMedicao = 'RASCUNHO' | 'APROVADA'

export interface Medicao {
  id: number
  numero: number
  periodoInicio: string
  periodoFim: string
  observacao: string | null
  situacao: SituacaoMedicao
  valor: number
  valorAcumulado: number
  percentualAcumulado: number
  aprovadaEm: string | null
  aprovadaPor: string | null
  criadoEm: string
  criadoPor: string
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export interface LinhaMedicao {
  itemId: number
  etapa: string
  subetapa: string
  codigo: string
  descricao: string
  unidade: string
  quantidadeContratada: number
  precoUnitario: number
  anterior: number
  nesta: number
  acumulado: number
  saldo: number
  valorNesta: number
  valorAcumulado: number
}

export interface BoletimMedicao {
  medicao: Medicao
  linhas: LinhaMedicao[]
  valorContratado: number
}

export interface DadosMedicao {
  periodoInicio: string
  periodoFim: string
  observacao: string | null
  itens: { itemId: number; quantidade: number }[]
}

export function useMedicoes(obraId: MaybeRefOrGetter<number>) {
  return useQuery({
    queryKey: ['obras', 'medicoes', computed(() => toValue(obraId))],
    queryFn: () => getJson<Medicao[]>(`/obras/${toValue(obraId)}/medicoes`),
  })
}

/** Linhas para a medição aberta: a nova (id null) ou uma já lançada. */
export function useBoletim(obraId: MaybeRefOrGetter<number>, medicaoId: MaybeRefOrGetter<number | null>) {
  return useQuery({
    queryKey: ['obras', 'medicoes', computed(() => toValue(obraId)), computed(() => toValue(medicaoId) ?? 'nova')],
    queryFn: async (): Promise<BoletimMedicao | { medicao: null; linhas: LinhaMedicao[] }> => {
      const id = toValue(medicaoId)
      if (id == null) {
        return { medicao: null, linhas: await getJson<LinhaMedicao[]>(`/obras/${toValue(obraId)}/medicoes/nova`) }
      }
      return getJson<BoletimMedicao>(`/obras/${toValue(obraId)}/medicoes/${id}`)
    },
  })
}

export function useSalvarMedicao(obraId: MaybeRefOrGetter<number>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ id, versao, dados }: { id: number | null; dados: DadosMedicao; versao: string | null }) =>
      id == null
        ? postJson<BoletimMedicao>(`/obras/${toValue(obraId)}/medicoes`, dados)
        : putJson<BoletimMedicao>(`/obras/${toValue(obraId)}/medicoes/${id}`, dados, versao),
    onSuccess: () => invalidarObras(cliente),
  })
}

export function useAcaoMedicao(obraId: MaybeRefOrGetter<number>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: async ({ id, acao }: { id: number; acao: 'aprovacao' | 'reabertura' | 'exclusao' }): Promise<unknown> =>
      acao === 'exclusao'
        ? deleteJson(`/obras/${toValue(obraId)}/medicoes/${id}`)
        : postJson<BoletimMedicao>(`/obras/${toValue(obraId)}/medicoes/${id}/${acao}`, {}),
    onSuccess: () => invalidarObras(cliente),
  })
}

export function urlBoletimMedicao(obraId: number, medicaoId: number): string {
  return `/api/v1/obras/${obraId}/medicoes/${medicaoId}/boletim`
}

// ---------- Diário de obra ----------

export type Clima = 'BOM' | 'NUBLADO' | 'CHUVA' | 'IMPRATICAVEL'

export const CLIMAS: { value: Clima; label: string; icone: string }[] = [
  { value: 'BOM', label: 'Bom', icone: 'sym_r_sunny' },
  { value: 'NUBLADO', label: 'Nublado', icone: 'sym_r_cloud' },
  { value: 'CHUVA', label: 'Chuva', icone: 'sym_r_rainy' },
  { value: 'IMPRATICAVEL', label: 'Impraticável', icone: 'sym_r_thunderstorm' },
]

export interface DadosRegistroDiario {
  data: string
  climaManha: Clima
  climaTarde: Clima
  trabalhadores: number
  atividades: string
  ocorrencias: string | null
  responsavel: string | null
}

export interface RegistroDiario extends DadosRegistroDiario {
  id: number
  criadoEm: string
  criadoPor: string
  alteradoEm: string | null
  alteradoPor: string | null
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export function useDiario(obraId: MaybeRefOrGetter<number>) {
  return useQuery({
    queryKey: ['obras', 'diario', computed(() => toValue(obraId))],
    queryFn: () => getJson<RegistroDiario[]>(`/obras/${toValue(obraId)}/diario`),
  })
}

export function useSalvarRegistroDiario(obraId: MaybeRefOrGetter<number>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ id, versao, dados }: { id: number | null; dados: DadosRegistroDiario; versao: string | null }) =>
      id == null
        ? postJson<RegistroDiario>(`/obras/${toValue(obraId)}/diario`, dados)
        : putJson<RegistroDiario>(`/obras/${toValue(obraId)}/diario/${id}`, dados, versao),
    onSuccess: () => invalidarObras(cliente),
  })
}

export function useExcluirRegistroDiario(obraId: MaybeRefOrGetter<number>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => deleteJson(`/obras/${toValue(obraId)}/diario/${id}`),
    onSuccess: () => invalidarObras(cliente),
  })
}

// ---------- Recebimento (Lei 14.133/2021, art. 140) ----------

export type TipoRecebimento = 'PROVISORIO' | 'DEFINITIVO'

export interface Recebimento {
  tipo: TipoRecebimento
  dataComunicacao: string | null
  dataRecebimento: string
  responsaveis: string
  observacao: string | null
  prazoDefinitivoDias: number | null
  prazoDefinitivo: string | null
  garantiaAnos: number | null
  garantiaAte: string | null
  criadoEm: string
  criadoPor: string
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export interface SituacaoRecebimento {
  provisorio: Recebimento | null
  definitivo: Recebimento | null
  avisos: string[]
}

export interface DadosRecebimento {
  dataComunicacao: string | null
  dataRecebimento: string
  responsaveis: string
  observacao: string | null
  prazoDefinitivoDias: number | null
  garantiaAnos: number | null
  registrarEncerramento: boolean
}

const caminhoTipo = (t: TipoRecebimento) => (t === 'PROVISORIO' ? 'provisorio' : 'definitivo')

export function useRecebimento(obraId: MaybeRefOrGetter<number>) {
  return useQuery({
    queryKey: ['obras', 'recebimento', computed(() => toValue(obraId))],
    queryFn: () => getJson<SituacaoRecebimento>(`/obras/${toValue(obraId)}/recebimento`),
  })
}

export function useSalvarRecebimento(obraId: MaybeRefOrGetter<number>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ tipo, versao, dados }: { tipo: TipoRecebimento; versao: string | null; dados: DadosRecebimento }) =>
      putJson<SituacaoRecebimento>(`/obras/${toValue(obraId)}/recebimento/${caminhoTipo(tipo)}`, dados, versao ?? VERSAO_NOVA),
    onSuccess: () => invalidarObras(cliente),
  })
}

export function useExcluirRecebimento(obraId: MaybeRefOrGetter<number>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (tipo: TipoRecebimento) => deleteJson(`/obras/${toValue(obraId)}/recebimento/${caminhoTipo(tipo)}`),
    onSuccess: () => invalidarObras(cliente),
  })
}

export function urlTermoRecebimento(obraId: number, tipo: TipoRecebimento): string {
  return `/api/v1/obras/${obraId}/recebimento/${caminhoTipo(tipo)}/termo`
}

// ---------- Painel de obras ----------

export interface LinhaPainel {
  id: number
  nome: string
  contrato: string
  unidadeGestoraCodigo: string
  contratada: string | null
  valorAtual: number
  grupo: GrupoSituacao
  situacao: string | null
  dataPrevistaTermino: string | null
  valorPlanilha: number
  percentualPrevisto: number | null
  percentualMedido: number | null
  valorMedido: number
  ultimaMedicao: string | null
  medicoesRascunho: number
  ultimoDiario: string | null
  recebimentoProvisorio: string | null
  recebimentoDefinitivo: string | null
  garantiaAte: string | null
  pendenciasTce: number
  alertas: string[]
}

export function usePainelObras(unidadeGestoraId: MaybeRefOrGetter<number | null>) {
  return useQuery({
    queryKey: ['obras', 'painel', computed(() => toValue(unidadeGestoraId))],
    queryFn: () => {
      const ug = toValue(unidadeGestoraId)
      return getJson<LinhaPainel[]>(`/obras/painel${ug ? `?unidadeGestoraId=${ug}` : ''}`)
    },
  })
}

/** Etapa da obra no painel: em andamento, aguardando o definitivo, recebida ou encerrada sem recebimento. */
export function etapaPainel(l: LinhaPainel): string {
  if (l.recebimentoDefinitivo) return 'Recebida'
  if (l.recebimentoProvisorio) return 'Aguardando o definitivo'
  if (l.grupo === 'ENCERRADA') return 'Encerrada'
  if (l.grupo === 'PARALISADA') return 'Paralisada'
  return 'Em andamento'
}
