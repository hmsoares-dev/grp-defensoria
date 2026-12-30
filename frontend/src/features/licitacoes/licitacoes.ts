import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, type MaybeRefOrGetter, toValue } from 'vue'
import { deleteJson, getJson, postForm, postJson, putJson, VERSAO_NOVA } from '../../api/cliente'

// ---------- Listas fixas ----------

export type TipoItem = 'MATERIAL' | 'SERVICO'
export const TIPOS_ITEM: Record<TipoItem, string> = { MATERIAL: 'Material', SERVICO: 'Serviço' }

export type Prioridade = 'ALTA' | 'MEDIA' | 'BAIXA'
export const PRIORIDADES: Record<Prioridade, string> = { ALTA: 'Alta', MEDIA: 'Média', BAIXA: 'Baixa' }

export type SituacaoDemanda = 'RASCUNHO' | 'ENVIADA' | 'DEVOLVIDA' | 'INCLUIDA_PCA' | 'REJEITADA'
export const SITUACOES_DEMANDA: Record<SituacaoDemanda, string> = {
  RASCUNHO: 'Rascunho',
  ENVIADA: 'Enviada para análise',
  DEVOLVIDA: 'Devolvida para ajuste',
  INCLUIDA_PCA: 'Incluída no PCA',
  REJEITADA: 'Rejeitada',
}

export type SituacaoPca = 'ELABORACAO' | 'APROVADO' | 'PUBLICADO'
export const SITUACOES_PCA: Record<SituacaoPca, string> = {
  ELABORACAO: 'Em elaboração',
  APROVADO: 'Aprovado (fechado)',
  PUBLICADO: 'Publicado no PNCP (fechado)',
}

export type SituacaoPncpItem = 'NAO_ENVIADO' | 'ENVIADO' | 'ALTERADO' | 'EXCLUIDO'
export const SITUACOES_PNCP_ITEM: Record<SituacaoPncpItem, string> = {
  NAO_ENVIADO: 'Não enviado',
  ENVIADO: 'Publicado',
  ALTERADO: 'Alterado, falta reenviar',
  EXCLUIDO: 'Excluído no PNCP',
}

export type Execucao = 'NAO_INICIADO' | 'EM_CONTRATACAO' | 'CONTRATADO' | 'NAO_CONTRATADO'
export const EXECUCOES: Record<Execucao, string> = {
  NAO_INICIADO: 'Não iniciado',
  EM_CONTRATACAO: 'Em contratação',
  CONTRATADO: 'Contratado',
  NAO_CONTRATADO: 'Não contratado',
}

export type Forma = 'LICITACAO' | 'DISPENSA' | 'INEXIGIBILIDADE'
export const FORMAS: Record<Forma, string> = { LICITACAO: 'Licitação', DISPENSA: 'Dispensa', INEXIGIBILIDADE: 'Inexigibilidade' }

export type Fase = 'PREPARATORIA' | 'DIVULGACAO' | 'PROPOSTAS' | 'JULGAMENTO' | 'HABILITACAO' | 'RECURSAL' | 'HOMOLOGACAO' | 'ENCERRADA'

export type SituacaoProcesso = 'EM_ANDAMENTO' | 'SUSPENSA' | 'HOMOLOGADA' | 'DESERTA' | 'FRACASSADA' | 'REVOGADA' | 'ANULADA'
export const SITUACOES_PROCESSO: Record<SituacaoProcesso, string> = {
  EM_ANDAMENTO: 'Em andamento',
  SUSPENSA: 'Suspensa',
  HOMOLOGADA: 'Homologada',
  DESERTA: 'Deserta',
  FRACASSADA: 'Fracassada',
  REVOGADA: 'Revogada',
  ANULADA: 'Anulada',
}

export type SituacaoItem = 'EM_ANDAMENTO' | 'HOMOLOGADO' | 'CANCELADO' | 'DESERTO' | 'FRACASSADO'
export const SITUACOES_ITEM: Record<SituacaoItem, string> = {
  EM_ANDAMENTO: 'Em andamento',
  HOMOLOGADO: 'Homologado',
  CANCELADO: 'Cancelado',
  DESERTO: 'Deserto',
  FRACASSADO: 'Fracassado',
}

export type MetodoCalculo = 'MEDIA' | 'MEDIANA' | 'MENOR'
export const METODOS: Record<MetodoCalculo, string> = { MEDIA: 'Média', MEDIANA: 'Mediana', MENOR: 'Menor preço' }

export type FonteCotacao = 'PAINEL_PRECOS' | 'CONTRATACAO_SIMILAR' | 'MIDIA_ESPECIALIZADA' | 'FORNECEDOR' | 'NOTA_FISCAL'
/** Parâmetros da IN SEGES 65/2021, art. 5º. */
export const FONTES: Record<FonteCotacao, string> = {
  PAINEL_PRECOS: 'I - Painel de Preços / Compras.gov.br',
  CONTRATACAO_SIMILAR: 'II - Contratação similar de outro órgão',
  MIDIA_ESPECIALIZADA: 'III - Mídia especializada, sítio ou tabela',
  FORNECEDOR: 'IV - Orçamento de fornecedor',
  NOTA_FISCAL: 'V - Nota fiscal eletrônica',
}

export type TipoDocumento = 'ETP' | 'TR'
export const DOCUMENTOS: Record<TipoDocumento, string> = { ETP: 'Estudo Técnico Preliminar', TR: 'Termo de Referência' }

export type SituacaoDocumento = 'RASCUNHO' | 'CONCLUIDO' | 'DISPENSADO'
export const SITUACOES_DOCUMENTO: Record<SituacaoDocumento, string> = {
  RASCUNHO: 'Em elaboração',
  CONCLUIDO: 'Concluído',
  DISPENSADO: 'Dispensado',
}

export type ConclusaoParecer = 'FAVORAVEL' | 'FAVORAVEL_COM_RESSALVAS' | 'DESFAVORAVEL'
export const PARECERES: Record<ConclusaoParecer, string> = {
  FAVORAVEL: 'Favorável',
  FAVORAVEL_COM_RESSALVAS: 'Favorável com ressalvas',
  DESFAVORAVEL: 'Desfavorável',
}

export const PORTES: Record<number, string> = { 1: 'ME', 2: 'EPP', 3: 'Demais', 4: 'Não se aplica', 5: 'Não informado' }

export function rotulos<T extends string>(mapa: Record<T, string>) {
  return (Object.keys(mapa) as T[]).map((value) => ({ value, label: mapa[value] }))
}

// ---------- Domínios do PNCP ----------

export type TabelaPncp =
  | 'MODALIDADE'
  | 'INSTRUMENTO_CONVOCATORIO'
  | 'MODO_DISPUTA'
  | 'CRITERIO_JULGAMENTO'
  | 'AMPARO_LEGAL'
  | 'CATEGORIA_ITEM_PCA'
  | 'CATALOGO'
  | 'TIPO_DOCUMENTO'
  | 'TIPO_BENEFICIO'

export interface Codigo {
  codigo: number
  nome: string
  ativo: boolean
}

export interface SecaoDoc {
  chave: string
  tipo: TipoDocumento
  inciso: string
  titulo: string
  ajuda: string
}

export interface Dominios {
  tabelas: Record<TabelaPncp, Codigo[]>
  secoes: SecaoDoc[]
}

export function useDominios() {
  return useQuery({ queryKey: ['licitacoes', 'dominios'], queryFn: () => getJson<Dominios>('/licitacoes/dominios'), staleTime: 300_000 })
}

/** Opções de uma tabela do PNCP: só as ativas, mais a já escolhida (mesmo que inativa). */
export function opcoesPncp(d: Dominios | undefined, tabela: TabelaPncp, atual?: number | null) {
  return (d?.tabelas[tabela] ?? [])
    .filter((c) => c.ativo || c.codigo === atual)
    .map((c) => ({ value: c.codigo, label: `${c.codigo} - ${c.nome}` }))
}

// ---------- Classes de material e grupos de serviço (Compras.gov.br) ----------

export interface Classe {
  tipo: TipoItem
  codigo: string
  nome: string
}

export function useCatalogo() {
  return useQuery({ queryKey: ['licitacoes', 'catalogo'], queryFn: () => getJson<Classe[]>('/pca/catalogo'), staleTime: 300_000 })
}

export function useAtualizarCatalogo() {
  return useMudanca(() => postJson<Record<TipoItem, number>>('/pca/catalogo', {}))
}

/** PDM: Padrão Descritivo de Material do CATMAT. */
export interface Pdm {
  codigo: string
  nome: string
  classeCodigo: string
  classeNome: string
}

export interface SituacaoPdm {
  total: number
  atualizadoEm: string | null
}

export function useSituacaoPdm() {
  return useQuery({ queryKey: ['licitacoes', 'pdm'], queryFn: () => getJson<SituacaoPdm>('/pca/catalogo/pdm/situacao'), staleTime: 300_000 })
}

export function pesquisarPdm(busca: string, classe: string | null) {
  return getJson<Pdm[]>(`/pca/catalogo/pdm?${new URLSearchParams({ busca, classe: classe ?? '' })}`)
}

export function useAtualizarPdm() {
  return useMudanca(() => postJson<SituacaoPdm>('/pca/catalogo/pdm', {}))
}

// ---------- Demandas (DFD) ----------

/** Tamanho da descrição sucinta do objeto no DFD do Compras.gov.br. */
export const MAX_OBJETO = 200

export interface Responsavel {
  nome: string
  cargo: string | null
  email: string | null
}

export interface Relacionamento {
  id: number
  numeroAno: string
  objeto: string
}

export interface UgRef {
  id: number
  codigo: string
  nome: string
  sigla: string | null
}

export interface ItemDemanda {
  id?: number
  numero?: number
  tipo: TipoItem
  categoriaPca: number | null
  classificacaoSuperiorCodigo: string | null
  classificacaoSuperiorNome: string | null
  pdmCodigo: string | null
  pdmDescricao: string | null
  codigoCatalogo: string | null
  descricao: string | null
  unidadeFornecimento: string | null
  quantidade: number | null
  valorUnitario: number | null
  valorTotal?: number
}

export interface Demanda {
  id: number
  unidadeGestora: UgRef
  uasg: string | null
  ano: number
  anoDocumento: number
  numero: number
  numeroAno: string
  unidadeRequisitante: string
  responsaveis: Responsavel[]
  objeto: string
  justificativa: string
  categoria: string
  dataDesejada: string
  prioridade: Prioridade
  contratacaoVigente: string | null
  situacao: SituacaoDemanda
  enviadaEm: string | null
  analisadaEm: string | null
  analisadaPor: string | null
  parecerAnalise: string | null
  valorTotal: number
  itens: ItemDemanda[]
  acompanhamentos: { em: string; por: string; texto: string }[]
  relacionadas: Relacionamento[]
  relacionadaPor: Relacionamento[]
  criadoPor: string
  criadoEm: string
  editadoPor: string
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export interface DadosDemanda {
  unidadeGestoraId: number | null
  ano: number | null
  numeroDfd: string | null
  unidadeRequisitante: string
  responsaveis: Responsavel[]
  objeto: string
  justificativa: string
  dataDesejada: string | null
  prioridade: Prioridade
  contratacaoVigente: string | null
  relacionadas: number[]
  itens: ItemDemanda[]
}

export type Decisao = 'INCLUIR_NO_PCA' | 'DEVOLVER' | 'REJEITAR'

export function demandaVazia(ano: number): DadosDemanda {
  return {
    unidadeGestoraId: null,
    ano,
    numeroDfd: null,
    unidadeRequisitante: '',
    responsaveis: [],
    objeto: '',
    justificativa: '',
    dataDesejada: `${ano}-12-31`,
    prioridade: 'MEDIA',
    contratacaoVigente: null,
    relacionadas: [],
    itens: [itemVazio()],
  }
}

export function itemVazio(tipo: TipoItem = 'MATERIAL'): ItemDemanda {
  return {
    tipo,
    categoriaPca: tipo === 'MATERIAL' ? 1 : 2,
    classificacaoSuperiorCodigo: null,
    classificacaoSuperiorNome: null,
    pdmCodigo: null,
    pdmDescricao: null,
    codigoCatalogo: null,
    descricao: null,
    unidadeFornecimento: 'Unidade',
    quantidade: null,
    valorUnitario: null,
  }
}

export function dadosDaDemanda(d: Demanda): DadosDemanda {
  return {
    unidadeGestoraId: d.unidadeGestora.id,
    ano: d.ano,
    numeroDfd: d.numeroAno,
    unidadeRequisitante: d.unidadeRequisitante,
    responsaveis: d.responsaveis.map((r) => ({ ...r })),
    objeto: d.objeto,
    justificativa: d.justificativa,
    dataDesejada: d.dataDesejada,
    prioridade: d.prioridade,
    contratacaoVigente: d.contratacaoVigente,
    relacionadas: d.relacionadas.map((r) => r.id),
    itens: d.itens.map((i) => ({ ...i })),
  }
}

/** Soma dos itens como o servidor calcula (quantidade × valor unitário, centavos arredondados). */
export function totalItens(itens: { quantidade: number | null; valorUnitario: number | null }[]): number {
  return itens.reduce((s, i) => s + Math.round((i.quantidade ?? 0) * (i.valorUnitario ?? 0) * 100) / 100, 0)
}

export function useDemandas(ano: MaybeRefOrGetter<number | null>) {
  return useQuery({
    queryKey: computed(() => ['licitacoes', 'demandas', toValue(ano)]),
    queryFn: () => getJson<Demanda[]>(`/pca/demandas${toValue(ano) ? `?ano=${toValue(ano)}` : ''}`),
  })
}

export function useDemanda(id: MaybeRefOrGetter<number | null>) {
  return useQuery({
    queryKey: computed(() => ['licitacoes', 'demandas', 'id', toValue(id)]),
    queryFn: () => getJson<Demanda>(`/pca/demandas/${toValue(id)}`),
    enabled: () => !!toValue(id),
  })
}

function useMudanca<A, R>(fn: (a: A) => Promise<R>) {
  const cliente = useQueryClient()
  return useMutation({ mutationFn: fn, onSuccess: () => cliente.invalidateQueries({ queryKey: ['licitacoes'] }) })
}

export function useSalvarDemanda() {
  return useMudanca(({ id, versao, dados }: { id: number | null; dados: DadosDemanda; versao: string | null }) =>
    id ? putJson<Demanda>(`/pca/demandas/${id}`, dados, versao) : postJson<Demanda>('/pca/demandas', dados),
  )
}

export interface ResultadoImportacao {
  criadas: Demanda[]
  erros: string[]
}

/** Importa demandas da planilha modelo: tudo ou nada (com erro, nada é gravado e voltam as linhas a corrigir). */
export function useImportarDemandas() {
  return useMudanca((d: { unidadeGestoraId: number; ano: number; enviar: boolean; arquivo: File }) => {
    const f = new FormData()
    f.append('unidadeGestoraId', String(d.unidadeGestoraId))
    f.append('ano', String(d.ano))
    f.append('enviar', String(d.enviar))
    f.append('arquivo', d.arquivo)
    return postForm<ResultadoImportacao>('/pca/demandas/importacao', f)
  })
}

export const urlModeloDemandas = (ano: number) => `/pca/demandas/planilha-modelo?ano=${ano}`

/** Planilha das demandas com os mesmos filtros da tela. */
export function urlPlanilhaDemandas(f: { ano: number | null; situacao: SituacaoDemanda | null }): string {
  const p = new URLSearchParams()
  if (f.ano) p.set('ano', String(f.ano))
  if (f.situacao) p.set('situacao', f.situacao)
  const q = p.toString()
  return `/pca/demandas/planilha${q ? `?${q}` : ''}`
}

export function useAcaoDemanda() {
  return useMudanca(({ id, acao, corpo }: { id: number; acao: 'envio' | 'analise' | 'acompanhamentos' | 'excluir'; corpo?: unknown }) =>
    acao === 'excluir'
      ? deleteJson(`/pca/demandas/${id}`).then(() => null)
      : postJson<Demanda>(`/pca/demandas/${id}/${acao}`, corpo ?? {}),
  )
}

// ---------- PCA ----------

export interface ResumoPca {
  id: number
  unidadeGestora: UgRef
  ano: number
  situacao: SituacaoPca
  dataAprovacao: string | null
  atoAprovacao: string | null
  autoridadeAprovacao: string | null
  pncpSequencial: number | null
  pncpEnviadoEm: string | null
  itens: number
  valorTotal: number
  valorExercicio: number
  pncpPendente: boolean
}

export interface ItemPca {
  id: number
  numeroItem: number
  demandaId: number | null
  demanda: string | null
  categoriaPca: number
  categoria: string
  catalogo: number
  tipo: TipoItem
  /** A descrição ou, sem ela, o PDM ou a classe. */
  titulo: string
  classificacaoSuperiorCodigo: string | null
  classificacaoSuperiorNome: string | null
  pdmCodigo: string | null
  pdmDescricao: string | null
  codigoItem: string | null
  descricao: string | null
  unidadeFornecimento: string
  quantidade: number
  valorUnitario: number
  valorTotal: number
  valorOrcamentoExercicio: number
  dataDesejada: string
  unidadeRequisitante: string | null
  grupoContratacaoCodigo: string | null
  grupoContratacaoNome: string | null
  excluido: boolean
  justificativaAlteracao: string | null
  pncpSituacao: SituacaoPncpItem
  execucao: Execucao
  processos: string[]
  /** O que falta para o PNCP aceitar o item. */
  pendencias: string[]
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export interface Pca {
  resumo: ResumoPca
  observacao: string | null
  aprovadoPor: string | null
  motivoReabertura: string | null
  reabertoPor: string | null
  reabertoEm: string | null
  itens: ItemPca[]
  porCategoria: { categoria: number; nome: string; itens: number; valor: number }[]
  porExecucao: Record<Execucao, number>
  pendencias: string[]
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export interface DadosItemPca {
  categoriaPca: number | null
  catalogo: number | null
  tipo: TipoItem
  classificacaoSuperiorCodigo: string | null
  classificacaoSuperiorNome: string | null
  pdmCodigo: string | null
  pdmDescricao: string | null
  codigoItem: string | null
  descricao: string | null
  unidadeFornecimento: string
  quantidade: number | null
  valorUnitario: number | null
  valorOrcamentoExercicio: number | null
  dataDesejada: string | null
  unidadeRequisitante: string | null
  grupoContratacaoCodigo: string | null
  grupoContratacaoNome: string | null
  justificativa: string | null
}

export function dadosDoItemPca(i: ItemPca | null, ano: number): DadosItemPca {
  if (!i) {
    return {
      categoriaPca: null,
      catalogo: 1,
      tipo: 'MATERIAL',
      classificacaoSuperiorCodigo: null,
      classificacaoSuperiorNome: null,
      pdmCodigo: null,
      pdmDescricao: null,
      codigoItem: null,
      descricao: null,
      unidadeFornecimento: 'Unidade',
      quantidade: null,
      valorUnitario: null,
      valorOrcamentoExercicio: null,
      dataDesejada: `${ano}-12-31`,
      unidadeRequisitante: null,
      grupoContratacaoCodigo: null,
      grupoContratacaoNome: null,
      justificativa: null,
    }
  }
  return { ...i, justificativa: null }
}

export function usePcas() {
  return useQuery({ queryKey: ['licitacoes', 'pcas'], queryFn: () => getJson<ResumoPca[]>('/pca/planos') })
}

export function usePca(id: MaybeRefOrGetter<number>) {
  return useQuery({
    queryKey: computed(() => ['licitacoes', 'pcas', toValue(id)]),
    queryFn: () => getJson<Pca>(`/pca/planos/${toValue(id)}`),
  })
}

export function useCriarPca() {
  return useMudanca((d: { unidadeGestoraId: number | null; ano: number | null }) => postJson<Pca>('/pca/planos', d))
}

export function useAcaoPca(pcaId: MaybeRefOrGetter<number>) {
  const base = () => `/pca/planos/${toValue(pcaId)}`
  return useMudanca((a: { tipo: 'aprovacao' | 'reabertura' | 'reabertura-publicado'; corpo?: unknown } | { tipo: 'observacao'; versao: string; corpo: unknown }) =>
    a.tipo === 'observacao' ? putJson<Pca>(base(), a.corpo, a.versao) : postJson<Pca>(`${base()}/${a.tipo}`, a.corpo ?? {}),
  )
}

export function useSalvarItemPca(pcaId: MaybeRefOrGetter<number>) {
  return useMudanca(({ id, versao, dados }: { id: number | null; dados: DadosItemPca; versao: string | null }) =>
    id
      ? putJson<Pca>(`/pca/planos/${toValue(pcaId)}/itens/${id}`, dados, versao)
      : postJson<Pca>(`/pca/planos/${toValue(pcaId)}/itens`, dados),
  )
}

export function useExcluirItemPca(pcaId: MaybeRefOrGetter<number>) {
  return useMudanca(({ id, justificativa }: { id: number; justificativa: string }) =>
    deleteJson(`/pca/planos/${toValue(pcaId)}/itens/${id}?justificativa=${encodeURIComponent(justificativa)}`),
  )
}

export interface ItemDisponivel {
  id: number
  pcaAno: number
  numeroItem: number
  descricao: string
  tipo: TipoItem
  categoria: string
  quantidade: number
  unidadeFornecimento: string
  valorTotal: number
  unidadeRequisitante: string | null
  execucao: Execucao
}

export function useItensDisponiveis(ugId: MaybeRefOrGetter<number | null>) {
  return useQuery({
    queryKey: computed(() => ['licitacoes', 'itens-disponiveis', toValue(ugId)]),
    queryFn: () => getJson<ItemDisponivel[]>(`/pca/itens-disponiveis?unidadeGestoraId=${toValue(ugId)}`),
    enabled: () => !!toValue(ugId),
  })
}

// ---------- Processos ----------

export interface ResumoProcesso {
  id: number
  unidadeGestora: UgRef
  ano: number
  numero: number
  numeroAno: string
  processoAdministrativo: string
  forma: Forma
  modalidade: string
  objeto: string
  numeroCompra: string | null
  fase: Fase
  faseNome: string
  situacao: SituacaoProcesso
  valorEstimado: number
  valorHomologado: number
  publicadoPncp: boolean
  pncpPendente: boolean
  dataHomologacao: string | null
}

export interface Cotacao {
  id: number
  fonte: FonteCotacao
  origem: string
  documento: string | null
  dataCotacao: string
  valorUnitario: number
  referencia: string | null
  descartada: boolean
  motivoDescarte: string | null
  antiga: boolean
  destoa: boolean
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export interface DadosCotacao {
  fonte: FonteCotacao
  origem: string
  documento: string | null
  dataCotacao: string | null
  valorUnitario: number | null
  referencia: string | null
  descartada: boolean
  motivoDescarte: string | null
}

export interface ItemProcesso {
  id: number
  numeroItem: number
  pcaItemId: number | null
  pcaItem: string | null
  tipo: TipoItem
  codigoCatalogo: string | null
  descricao: string
  unidadeMedida: string
  quantidade: number
  valorUnitarioEstimado: number | null
  valorTotalEstimado: number | null
  metodoCalculo: MetodoCalculo
  justificativaPesquisa: string | null
  criterioJulgamento: number
  tipoBeneficio: number
  orcamentoSigiloso: boolean
  situacao: SituacaoItem
  fornecedor: { id: number; documento: string; nome: string } | null
  porteFornecedor: number | null
  quantidadeHomologada: number | null
  valorUnitarioHomologado: number | null
  valorTotalHomologado: number | null
  dataResultado: string | null
  pncpResultadoEnviado: boolean
  pendenciaPesquisa: string | null
  cotacoes: Cotacao[]
  /** PDM do item do PCA de onde este veio, para a busca de preços. */
  pdmCodigo: string | null
  pdmNome: string | null
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

/** Preço pago por outro órgão, achado no Compras.gov.br, com os textos prontos para virar cotação. */
export interface PrecoPublico {
  data: string
  orgao: string
  municipio: string | null
  uf: string | null
  fornecedor: string | null
  documento: string | null
  descricao: string | null
  marca: string | null
  quantidade: number | null
  unidade: string | null
  valorUnitario: number
  origem: string
  referencia: string
  /** Já está na pesquisa do item. */
  incluido: boolean
}
export interface ResultadoPrecos {
  precos: PrecoPublico[]
  total: number
  desde: string
  brasil: boolean
  podeAmpliar: boolean
}

export const cotacaoDoPreco = (p: PrecoPublico): DadosCotacao => ({
  fonte: 'PAINEL_PRECOS',
  origem: p.origem,
  documento: p.documento,
  dataCotacao: p.data,
  valorUnitario: p.valorUnitario,
  referencia: p.referencia,
  descartada: false,
  motivoDescarte: null,
})

export function mediana(valores: number[]): number {
  const v = [...valores].sort((a, b) => a - b)
  const meio = Math.floor(v.length / 2)
  return v.length % 2 ? v[meio]! : (v[meio - 1]! + v[meio]!) / 2
}

export interface DadosItemProcesso {
  pcaItemId: number | null
  tipo: TipoItem
  codigoCatalogo: string | null
  descricao: string
  unidadeMedida: string
  quantidade: number | null
  criterioJulgamento: number | null
  tipoBeneficio: number | null
  orcamentoSigiloso: boolean
}

export interface OpcaoFase {
  fase: Fase
  nome: string
}

export interface Pendencia {
  mensagem: string
  aba: string
  bloqueia: boolean
}

export interface Processo {
  resumo: ResumoProcesso
  informacaoComplementar: string | null
  modalidade: number
  instrumentoConvocatorio: number
  instrumento: string
  modoDisputa: number
  modo: string
  criterioJulgamento: number
  criterio: string
  amparoLegal: number
  amparo: string
  srp: boolean
  dataAberturaProposta: string | null
  dataEncerramentoProposta: string | null
  linkSistemaOrigem: string | null
  justificativaPresencial: string | null
  agenteContratacao: string | null
  equipeApoio: string | null
  justificativaForaPca: string | null
  parecerJuridicoData: string | null
  parecerJuridicoConclusao: ConclusaoParecer | null
  parecerJuridicoObservacao: string | null
  disponibilidadeOrcamentaria: string | null
  autorizacaoData: string | null
  autorizacaoAutoridade: string | null
  motivoSituacao: string | null
  pncpAno: number | null
  pncpSequencial: number | null
  pncpEnviadoEm: string | null
  sequencia: OpcaoFase[]
  proximasFases: OpcaoFase[]
  historico: { id: number; fase: Fase; nome: string; inicio: string; fim: string | null; observacao: string | null; registradoPor: string }[]
  pendencias: Pendencia[]
  /** Percentual da mediana acima do qual o preço pesquisado é marcado (regra do sistema). */
  foraDaMedia: number
  itens: ItemProcesso[]
  criadoPor: string
  criadoEm: string
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export interface DadosProcesso {
  unidadeGestoraId: number | null
  processoAdministrativo: string
  forma: Forma
  objeto: string
  informacaoComplementar: string | null
  modalidade: number | null
  instrumentoConvocatorio: number | null
  modoDisputa: number | null
  criterioJulgamento: number | null
  amparoLegal: number | null
  srp: boolean
  numeroCompra: string | null
  dataAberturaProposta: string | null
  dataEncerramentoProposta: string | null
  linkSistemaOrigem: string | null
  justificativaPresencial: string | null
  agenteContratacao: string | null
  equipeApoio: string | null
  justificativaForaPca: string | null
}

export function processoVazio(): DadosProcesso {
  return {
    unidadeGestoraId: null,
    processoAdministrativo: '',
    forma: 'LICITACAO',
    objeto: '',
    informacaoComplementar: null,
    modalidade: 6,
    instrumentoConvocatorio: 1,
    modoDisputa: 1,
    criterioJulgamento: 1,
    amparoLegal: null,
    srp: false,
    numeroCompra: null,
    dataAberturaProposta: null,
    dataEncerramentoProposta: null,
    linkSistemaOrigem: null,
    justificativaPresencial: null,
    agenteContratacao: null,
    equipeApoio: null,
    justificativaForaPca: null,
  }
}

export function dadosDoProcesso(p: Processo): DadosProcesso {
  return {
    unidadeGestoraId: p.resumo.unidadeGestora.id,
    processoAdministrativo: p.resumo.processoAdministrativo,
    forma: p.resumo.forma,
    objeto: p.resumo.objeto,
    informacaoComplementar: p.informacaoComplementar,
    modalidade: p.modalidade,
    instrumentoConvocatorio: p.instrumentoConvocatorio,
    modoDisputa: p.modoDisputa,
    criterioJulgamento: p.criterioJulgamento,
    amparoLegal: p.amparoLegal,
    srp: p.srp,
    numeroCompra: p.resumo.numeroCompra,
    dataAberturaProposta: p.dataAberturaProposta?.slice(0, 16) ?? null,
    dataEncerramentoProposta: p.dataEncerramentoProposta?.slice(0, 16) ?? null,
    linkSistemaOrigem: p.linkSistemaOrigem,
    justificativaPresencial: p.justificativaPresencial,
    agenteContratacao: p.agenteContratacao,
    equipeApoio: p.equipeApoio,
    justificativaForaPca: p.justificativaForaPca,
  }
}

/** Modalidades que o PNCP aceita para cada forma (8 = dispensa, 9 = inexigibilidade). */
export function modalidadesDaForma(forma: Forma, opcoes: { value: number; label: string }[]) {
  if (forma === 'DISPENSA') return opcoes.filter((o) => o.value === 8)
  if (forma === 'INEXIGIBILIDADE') return opcoes.filter((o) => o.value === 9)
  return opcoes.filter((o) => o.value !== 8 && o.value !== 9)
}

/** Processo administrativo no padrão da Defensoria: AAAA/NNNNNNN. */
export function mascaraProcesso(texto: string): string {
  const d = texto.replace(/\D/g, '').slice(0, 11)
  return d.length > 4 ? `${d.slice(0, 4)}/${d.slice(4)}` : d
}

export function useProcessos() {
  return useQuery({ queryKey: ['licitacoes', 'processos'], queryFn: () => getJson<ResumoProcesso[]>('/licitacoes/processos') })
}

export function useProcesso(id: MaybeRefOrGetter<number | null>) {
  return useQuery({
    queryKey: computed(() => ['licitacoes', 'processos', toValue(id)]),
    queryFn: () => getJson<Processo>(`/licitacoes/processos/${toValue(id)}`),
    enabled: () => !!toValue(id),
  })
}

export function useSalvarProcesso() {
  return useMudanca(({ id, versao, dados }: { id: number | null; dados: DadosProcesso; versao: string | null }) =>
    id ? putJson<Processo>(`/licitacoes/processos/${id}`, dados, versao) : postJson<Processo>('/licitacoes/processos', dados),
  )
}

/** Chamadas que mudam o processo e devolvem o processo atualizado. */
export function useAcaoProcesso(id: MaybeRefOrGetter<number>) {
  return useMudanca((a: { metodo: 'POST' | 'DELETE'; caminho: string; corpo?: unknown } | { metodo: 'PUT'; caminho: string; versao: string; corpo?: unknown }) => {
    const { metodo, caminho, corpo } = a
    const url = `/licitacoes/processos/${toValue(id)}${caminho}`
    if (metodo === 'DELETE') return deleteJson(url).then(() => null)
    return a.metodo === 'PUT' ? putJson<Processo>(url, corpo ?? {}, a.versao) : postJson<Processo>(url, corpo ?? {})
  })
}

export function useExcluirProcesso() {
  return useMudanca((id: number) => deleteJson(`/licitacoes/processos/${id}`))
}

export interface Documento {
  id: number | null
  tipo: TipoDocumento
  situacao: SituacaoDocumento
  responsavel: string | null
  justificativaDispensa: string | null
  concluidoEm: string | null
  concluidoPor: string | null
  secoes: Record<string, string>
  /** Seções exigidas na data do documento: as da lei e as que a Defensoria exige em Tabelas. */
  obrigatorias: string[]
  faltando: string[]
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export function useDocumento(processoId: MaybeRefOrGetter<number>, tipo: TipoDocumento) {
  return useQuery({
    queryKey: computed(() => ['licitacoes', 'processos', toValue(processoId), 'documento', tipo]),
    queryFn: () => getJson<Documento>(`/licitacoes/processos/${toValue(processoId)}/documentos/${tipo}`),
  })
}

export function useAcaoDocumento(processoId: MaybeRefOrGetter<number>, tipo: TipoDocumento) {
  return useMudanca((a: { acao: 'conclusao' | 'dispensa' | 'reabertura'; corpo?: unknown } | { acao: 'salvar'; versao: string; corpo: unknown }) => {
    const base = `/licitacoes/processos/${toValue(processoId)}/documentos/${tipo}`
    return a.acao === 'salvar'
      ? putJson<Documento>(base, a.corpo, a.versao)
      : postJson<Documento>(`${base}/${a.acao}`, a.corpo ?? {})
  })
}

export interface Arquivo {
  id: number
  tipoDocumento: number
  tipo: string
  titulo: string
  nomeArquivo: string
  tamanho: number
  pncpSequencial: number | null
  pncpEnviadoEm: string | null
  criadoPor: string
  criadoEm: string
}

export function useArquivos(processoId: MaybeRefOrGetter<number>) {
  return useQuery({
    queryKey: computed(() => ['licitacoes', 'processos', toValue(processoId), 'arquivos']),
    queryFn: () => getJson<Arquivo[]>(`/licitacoes/processos/${toValue(processoId)}/arquivos`),
  })
}

export function useEnviarArquivo(processoId: MaybeRefOrGetter<number>) {
  return useMudanca((d: { titulo: string; tipoDocumento: number; arquivo: File }) => {
    const f = new FormData()
    f.append('titulo', d.titulo)
    f.append('tipoDocumento', String(d.tipoDocumento))
    f.append('arquivo', d.arquivo)
    return postForm<Arquivo>(`/licitacoes/processos/${toValue(processoId)}/arquivos`, f)
  })
}

export interface Instrumento {
  tipo: 'CONTRATO' | 'ATA'
  id: number
  numeroAno: string
  situacao: string
  objeto: string
  valor: number
  dataFinal: string
  fornecedores: string[]
}

export function useInstrumentos(processoId: MaybeRefOrGetter<number>) {
  return useQuery({
    queryKey: computed(() => ['licitacoes', 'processos', toValue(processoId), 'instrumentos']),
    queryFn: () => getJson<Instrumento[]>(`/licitacoes/processos/${toValue(processoId)}/instrumentos`),
  })
}

/** Processo que já terminou (homologado, deserto, fracassado, revogado ou anulado). */
export const encerrado = (p: Processo) => !['EM_ANDAMENTO', 'SUSPENSA'].includes(p.resumo.situacao)

// ---------- PNCP ----------

export interface Operacao {
  descricao: string
  metodo: string
  endereco: string
  conteudo: string | null
  status: number | null
  resposta: string | null
  sucesso: boolean | null
}

export interface ResultadoEnvio {
  sucesso: boolean
  mensagem: string
  operacoes: Operacao[]
}

export type SituacaoEnvio = 'ENVIANDO' | 'CONCLUIDO' | 'RECUSADO' | 'INCERTO' | 'NAO_RECEBIDO'

export function textoEnvio(e: Pick<Envio, 'situacao' | 'aConferir' | 'statusHttp'>): string {
  if (e.aConferir) return 'sem confirmação, confira no portal'
  if (e.situacao === 'ENVIANDO') return 'enviando'
  if (e.situacao === 'NAO_RECEBIDO') return 'conferido: o PNCP não recebeu'
  if (e.situacao === 'CONCLUIDO') return e.statusHttp && e.statusHttp < 300 ? `ok (HTTP ${e.statusHttp})` : 'ok, conferido no portal'
  return e.statusHttp ? `falhou (HTTP ${e.statusHttp})` : 'falhou (sem resposta)'
}

export interface Envio {
  id: number
  operacao: string
  pcaId: number | null
  processoId: number | null
  ambiente: string
  metodo: string
  endereco: string
  conteudo: string | null
  statusHttp: number | null
  resposta: string | null
  sucesso: boolean
  enviadoPor: string
  enviadoEm: string
  situacao: SituacaoEnvio
  /** Sem resposta certa do PNCP: alguém precisa conferir no portal. */
  aConferir: boolean
  /** Primeira publicação: se o PNCP recebeu, é preciso informar o número que aparece no portal. */
  primeiraPublicacao: boolean
}

export interface SituacaoPncp {
  status: { ambiente: string; enderecoBase: string; configurado: boolean }
  unidades: { unidadeGestoraId: number; cnpjOrgao: string; codigoUnidade: string; versao: string }[]
}

export function useSituacaoPncp() {
  return useQuery({ queryKey: ['licitacoes', 'pncp'], queryFn: () => getJson<SituacaoPncp>('/licitacoes/pncp') })
}

/** Base do que vai ao PNCP: "/pca/planos/1" ou "/licitacoes/processos/1". */
export function usePreviaPncp(base: MaybeRefOrGetter<string>, ativo: MaybeRefOrGetter<boolean>) {
  return useQuery({
    queryKey: computed(() => ['licitacoes', 'previa', toValue(base)]),
    queryFn: () => getJson<Operacao[]>(`${toValue(base)}/pncp`),
    enabled: () => toValue(ativo),
  })
}

export function useEnviosPncp(base: MaybeRefOrGetter<string>) {
  return useQuery({
    queryKey: computed(() => ['licitacoes', 'envios', toValue(base)]),
    queryFn: () => getJson<Envio[]>(`${toValue(base)}/pncp/envios`),
  })
}

export function useTodosEnvios() {
  return useQuery({ queryKey: ['licitacoes', 'envios', 'todos'], queryFn: () => getJson<Envio[]>('/licitacoes/pncp/envios') })
}

export function useEnviarPncp(base: MaybeRefOrGetter<string>) {
  return useMudanca(() => postJson<ResultadoEnvio>(`${toValue(base)}/pncp`, {}))
}

/** Só o Administrador Geral: exclui a publicação ou um documento do PNCP ("/pncp/exclusao", "/pncp/arquivos/1/exclusao"). */
export function useExcluirDoPncp(base: MaybeRefOrGetter<string>) {
  return useMudanca((caminho: string) => postJson<ResultadoEnvio>(`${toValue(base)}${caminho}`, {}))
}

/** Só o Administrador Geral: acerta o número da publicação guardado no GRP (null = não está no PNCP), sem enviar nada. */
export function useCorrigirPncp(base: MaybeRefOrGetter<string>) {
  return useMudanca((d: { ano: number | null; numero: number | null }) => postJson<void>(`${toValue(base)}/pncp/correcao`, d))
}

export function useConferirEnvio(base: MaybeRefOrGetter<string>) {
  return useMudanca(({ id, ...dados }: { id: number; recebido: boolean; ano: number | null; numero: number | null }) =>
    postJson<Envio>(`${toValue(base)}/pncp/envios/${id}/conferencia`, dados),
  )
}

export function useSalvarUnidadePncp() {
  return useMudanca((d: { ugId: number; versao: string | null; cnpjOrgao: string; codigoUnidade: string }) =>
    putJson(`/licitacoes/pncp/unidades/${d.ugId}`, { cnpjOrgao: d.cnpjOrgao, codigoUnidade: d.codigoUnidade }, d.versao ?? VERSAO_NOVA),
  )
}

export function useAtualizarDominios() {
  return useMudanca(() => postJson<Record<string, number>>('/licitacoes/pncp/dominios', {}))
}

// ---------- Painel ----------

export interface Painel {
  ano: number
  planejado: { itens: number; valor: number }
  execucao: Record<Execucao, { itens: number; valor: number }>
  demandas: Record<SituacaoDemanda, number>
  processosPorFase: Record<string, number>
  processosPorSituacao: Record<SituacaoProcesso, number>
  valorEmContratacao: number
  valorHomologado: number
  economia: number
  avisos: { tipo: string; mensagem: string; link: string | null }[]
}

export function usePainel(ano: MaybeRefOrGetter<number>, ugId: MaybeRefOrGetter<number | null>) {
  return useQuery({
    queryKey: computed(() => ['licitacoes', 'painel', toValue(ano), toValue(ugId)]),
    queryFn: () =>
      getJson<Painel>(`/licitacoes/painel?ano=${toValue(ano)}${toValue(ugId) ? `&unidadeGestoraId=${toValue(ugId)}` : ''}`),
  })
}

/** Percentual de quanto o homologado ficou abaixo do estimado (economia da licitação). */
export function percentualEconomia(estimado: number, homologado: number): number {
  if (!estimado || !homologado) return 0
  return Math.round(((estimado - homologado) / estimado) * 10000) / 100
}
