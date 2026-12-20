import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, type MaybeRefOrGetter, toValue } from 'vue'
import { deleteJson, ErroApi, getJson, postForm, postJson, putJson } from '../../api/cliente'

/**
 * Módulo de Obras: cadastro da obra (ligada a um contrato), situações e arquivos JSON do Audesp (TCE-SP):
 * Ajuste, Dados Adicionais de Obras, Empenho e Atualização Semestral.
 */

export interface ItemDominio {
  codigo: number
  descricao: string
}

export interface Dominios {
  categoria: ItemDominio[]
  tipoObjeto: ItemDominio[]
  tipoContrato: ItemDominio[]
  regimeExecucao: ItemDominio[]
  areaAtuacao: ItemDominio[]
  tipoObraServico: ItemDominio[]
  situacaoObra: ItemDominio[]
  fonteRecurso: ItemDominio[]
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
  return useQuery({ queryKey: ['obras', 'dominios'], queryFn: () => getJson<Dominios>('/obras/dominios'), staleTime: Infinity })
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
    mutationFn: ({ id, contratoId, dados }: { id: number | null; contratoId: number | null; dados: DadosObra }) =>
      id == null ? postJson<Obra>('/obras', { contratoId, ...dados }) : putJson<Obra>(`/obras/${id}`, dados),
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
  const resposta = await fetch(`/api/v1${caminho}`)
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

export function opcoesDominio(itens: ItemDominio[] | undefined, comCodigo = true) {
  return (itens ?? []).map((i) => ({ value: i.codigo, label: comCodigo ? `${i.codigo} - ${i.descricao}` : i.descricao }))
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
  /** Contrato acima de R$ 2 milhões: o TCE-SP exige a planilha no FARO. */
  exigeFaro: boolean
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
    mutationFn: ({ aditivoId, dados }: { aditivoId: number; dados: DadosTermo }) =>
      putJson<Termo>(`/obras/${toValue(obraId)}/termos/${aditivoId}`, dados),
    onSuccess: () => invalidarObras(cliente),
  })
}
