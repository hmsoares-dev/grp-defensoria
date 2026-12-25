import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, type MaybeRefOrGetter, toValue } from 'vue'
import { deleteJson, getJson, postJson, putJson } from '../../api/cliente'
import type { PapelResponsavel } from './contratos'
import type { TipoDocumentoPagamento } from './execucao'

// Fiscalização do contrato (Lei 14.133/2021): ocorrências, IMR/ANS e glosas, ateste de faturas e sanções.

export interface ResponsavelRef {
  id: number
  papel: PapelResponsavel
  descricaoPapel: string
  nome: string
  identificacao: string | null
}

/** Aceita "92,5", "92.5", "-3" ou "1.234,5678" (até 4 casas). Devolve NaN se não for número. */
export function lerNumero(texto: string | null | undefined): number {
  const limpo = (texto ?? '').trim().replace(/\s|%/g, '')
  if (!limpo) return NaN
  const normalizado = limpo.includes(',') ? limpo.replace(/\./g, '').replace(',', '.') : limpo
  return /^-?\d+(\.\d{1,4})?$/.test(normalizado) ? Number(normalizado) : NaN
}

/** 2.5 → "2,5%". */
export function formatarPercentual(v: number | null | undefined): string {
  if (v === null || v === undefined) return '—'
  return `${v.toLocaleString('pt-BR', { maximumFractionDigits: 4 })}%`
}

/** "2026-11-01" → "Novembro/2026". */
export function formatarCompetencia(iso: string): string {
  const meses = ['Janeiro', 'Fevereiro', 'Março', 'Abril', 'Maio', 'Junho', 'Julho', 'Agosto', 'Setembro', 'Outubro',
    'Novembro', 'Dezembro']
  const [ano, mes] = iso.split('-')
  return `${meses[Number(mes) - 1]}/${ano}`
}

function invalidar(cliente: ReturnType<typeof useQueryClient>, contratoId: MaybeRefOrGetter<number>) {
  // A execução financeira mostra as faturas atestadas
  cliente.invalidateQueries({ queryKey: ['execucao', `/contratos/${toValue(contratoId)}`] })
  return cliente.invalidateQueries({ queryKey: ['contratos', toValue(contratoId)] })
}

// ---------- Resumo ----------

export interface ResumoFiscalizacao {
  ocorrenciasAbertas: number
  ocorrenciasComPrazoVencido: number
  processosEmAndamento: number
  sancoesEmVigor: number
  multasADescontar: number
  atestesEmRascunho: number
  semGestorVigente: boolean
  semFiscalVigente: boolean
}

export function useResumoFiscalizacao(contratoId: MaybeRefOrGetter<number>) {
  return useQuery({
    queryKey: ['contratos', computed(() => toValue(contratoId)), 'fiscalizacao'],
    queryFn: () => getJson<ResumoFiscalizacao>(`/contratos/${toValue(contratoId)}/fiscalizacao`),
    enabled: computed(() => toValue(contratoId) > 0),
  })
}

// ---------- Ocorrências ----------

export type TipoOcorrencia = 'OCORRENCIA' | 'NOTIFICACAO'
export type Gravidade = 'LEVE' | 'MEDIA' | 'GRAVE'
export type SituacaoOcorrencia = 'ABERTA' | 'REGULARIZADA' | 'ENCAMINHADA_SANCAO' | 'ARQUIVADA'

export const TIPOS_OCORRENCIA: Record<TipoOcorrencia, string> = {
  OCORRENCIA: 'Ocorrência',
  NOTIFICACAO: 'Notificação à contratada',
}
export const GRAVIDADES: Record<Gravidade, string> = { LEVE: 'Leve', MEDIA: 'Média', GRAVE: 'Grave' }
export const SITUACOES_OCORRENCIA: Record<SituacaoOcorrencia, string> = {
  ABERTA: 'Aberta',
  REGULARIZADA: 'Regularizada',
  ENCAMINHADA_SANCAO: 'Encaminhada para sanção',
  ARQUIVADA: 'Arquivada',
}

export interface DadosOcorrencia {
  tipo: TipoOcorrencia
  gravidade: Gravidade
  dataOcorrencia: string | null
  assunto: string
  descricao: string
  responsavelId: number | null
  /** Registrado sem designação, pelo Administrador ou pela Direção do Departamento de Contratos. */
  pelaDirecao: boolean
  prazoRegularizacao: string | null
  dataCiencia: string | null
  resposta: string | null
  dataResposta: string | null
  situacao: SituacaoOcorrencia
  dataEncerramento: string | null
}

export interface Ocorrencia extends Omit<DadosOcorrencia, 'responsavelId' | 'pelaDirecao'> {
  id: number
  numero: number
  numeroFormatado: string
  dataOcorrencia: string
  responsavel: ResponsavelRef | null
  registradoPorDirecao: string | null
  prazoVencido: boolean
  processoSancionatorioId: number | null
  alteradoEm: string
  alteradoPor: string
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export function useOcorrencias(contratoId: MaybeRefOrGetter<number>) {
  return useQuery({
    queryKey: ['contratos', computed(() => toValue(contratoId)), 'ocorrencias'],
    queryFn: () => getJson<Ocorrencia[]>(`/contratos/${toValue(contratoId)}/ocorrencias`),
  })
}

export function useSalvarOcorrencia(contratoId: MaybeRefOrGetter<number>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ id, versao, dados }: { id: number | null; dados: DadosOcorrencia; versao: string | null }) =>
      id ? putJson<Ocorrencia>(`/ocorrencias/${id}`, dados, versao) : postJson<Ocorrencia>(`/contratos/${toValue(contratoId)}/ocorrencias`, dados),
    onSuccess: () => invalidar(cliente, contratoId),
  })
}

export function useExcluirOcorrencia(contratoId: MaybeRefOrGetter<number>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => deleteJson(`/ocorrencias/${id}`),
    onSuccess: () => invalidar(cliente, contratoId),
  })
}

// ---------- IMR / ANS ----------

export interface Faixa {
  de: number | null
  ate: number | null
  percentualGlosa: number
}

export interface DadosIndicador {
  nome: string
  finalidade: string | null
  meta: string
  formaAfericao: string | null
  unidadeMedida: string | null
  ativo: boolean
  faixas: Faixa[]
}

export interface Indicador extends DadosIndicador {
  id: number
  alteradoEm: string
  alteradoPor: string
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export interface Imr {
  glosaMaximaPercentual: number | null
  /** O contrato prevê desconto da multa no faturamento. */
  descontoMultaFaturamento: boolean
  indicadores: Indicador[]
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

/** "de 90 até 94,9999" / "a partir de 95" / "até 89,9999". */
export function descreverFaixa(f: Faixa, unidade?: string | null): string {
  const n = (v: number) => v.toLocaleString('pt-BR', { maximumFractionDigits: 4 }) + (unidade ? ` ${unidade}` : '')
  if (f.de !== null && f.ate !== null) return `de ${n(f.de)} até ${n(f.ate)}`
  if (f.de !== null) return `a partir de ${n(f.de)}`
  if (f.ate !== null) return `até ${n(f.ate)}`
  return 'qualquer resultado'
}

/** Glosa da faixa em que o resultado cai (mesma regra do servidor); null se não cair em nenhuma. */
export function glosaDaFaixa(faixas: Faixa[], resultado: number): number | null {
  const f = faixas.find((x) => (x.de === null || resultado >= x.de) && (x.ate === null || resultado <= x.ate))
  return f ? f.percentualGlosa : null
}

export function useImr(contratoId: MaybeRefOrGetter<number>) {
  return useQuery({
    queryKey: ['contratos', computed(() => toValue(contratoId)), 'imr'],
    queryFn: () => getJson<Imr>(`/contratos/${toValue(contratoId)}/imr`),
  })
}

export function useSalvarIndicador(contratoId: MaybeRefOrGetter<number>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ id, versao, dados }: { id: number | null; dados: DadosIndicador; versao: string | null }) =>
      id ? putJson<Indicador>(`/indicadores-imr/${id}`, dados, versao) : postJson<Indicador>(`/contratos/${toValue(contratoId)}/indicadores-imr`, dados),
    onSuccess: () => invalidar(cliente, contratoId),
  })
}

export function useExcluirIndicador(contratoId: MaybeRefOrGetter<number>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => deleteJson(`/indicadores-imr/${id}`),
    onSuccess: () => invalidar(cliente, contratoId),
  })
}

export function useSalvarGlosaMaxima(contratoId: MaybeRefOrGetter<number>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ glosaMaximaPercentual, versao }: { glosaMaximaPercentual: number | null; versao: string }) =>
      putJson<Imr>(`/contratos/${toValue(contratoId)}/imr`, { glosaMaximaPercentual }, versao),
    onSuccess: () => invalidar(cliente, contratoId),
  })
}

export function useSalvarDescontoMulta(contratoId: MaybeRefOrGetter<number>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ previsto, versao }: { previsto: boolean; versao: string }) =>
      putJson<Imr>(`/contratos/${toValue(contratoId)}/desconto-multa`, { previsto }, versao),
    onSuccess: () => invalidar(cliente, contratoId),
  })
}

/** Valor da opção "sem designação" na lista de quem registra ou atesta. */
export const PELA_DIRECAO = -1

/** Quem registra ou atesta: o designado ou, sem designação, o Administrador ou a Direção do Departamento de Contratos. */
export function descreverAutor(responsavel: ResponsavelRef | null, direcao: string | null): string {
  if (responsavel) return `${responsavel.nome} (${responsavel.descricaoPapel})`
  if (direcao) return `${direcao} (Direção/Administrador, sem designação)`
  return '—'
}

// ---------- Atestes ----------

export type SituacaoAteste = 'RASCUNHO' | 'ATESTADO'

export interface ResultadoIndicador {
  indicadorId: number
  indicador: string
  meta: string
  unidadeMedida: string | null
  resultado: number
  percentualGlosa: number
  justificativa: string | null
}

export interface DadosAteste {
  competencia: string | null
  tipoDocumento: TipoDocumentoPagamento
  numeroDocumento: string
  dataEmissao: string | null
  valorDocumento: number | null
  glosaAdicional: number | null
  motivoGlosaAdicional: string | null
  responsavelId: number | null
  pelaDirecao: boolean
  dataAteste: string | null
  observacao: string | null
  resultados: { indicadorId: number; resultado: number | null; justificativa: string | null }[]
  descontosMulta: { processoId: number; valor: number | null }[]
}

/** Desconto de multa lançado na fatura. */
export interface DescontoMulta {
  processoId: number
  processoAdministrativo: string | null
  valorMulta: number
  valor: number
}

export interface Ateste {
  id: number
  competencia: string
  tipoDocumento: TipoDocumentoPagamento
  numeroDocumento: string
  dataEmissao: string | null
  valorDocumento: number
  percentualGlosaImr: number
  valorGlosaImr: number
  glosaAdicional: number
  motivoGlosaAdicional: string | null
  glosaTotal: number
  valorAtestado: number
  valorMultasDescontadas: number
  valorAPagar: number
  responsavel: ResponsavelRef | null
  atestadoPorDirecao: string | null
  /** Nome e cargo; só na despesa sem contrato. */
  atestante: string | null
  dataAteste: string | null
  situacao: SituacaoAteste
  observacao: string | null
  resultados: ResultadoIndicador[]
  descontosMulta: DescontoMulta[]
  alteradoEm: string
  alteradoPor: string
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export function useAtestes(contratoId: MaybeRefOrGetter<number>) {
  return useQuery({
    queryKey: ['contratos', computed(() => toValue(contratoId)), 'atestes'],
    queryFn: () => getJson<Ateste[]>(`/contratos/${toValue(contratoId)}/atestes`),
  })
}

export function useSalvarAteste(contratoId: MaybeRefOrGetter<number>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ id, versao, dados }: { id: number | null; dados: DadosAteste; versao: string | null }) =>
      id ? putJson<Ateste>(`/atestes/${id}`, dados, versao) : postJson<Ateste>(`/contratos/${toValue(contratoId)}/atestes`, dados),
    onSuccess: () => invalidar(cliente, contratoId),
  })
}

/** Ações do ateste: "atestado" (concluir) ou "reabertura". */
export function useAcaoAteste(contratoId: MaybeRefOrGetter<number>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ id, acao }: { id: number; acao: 'atestado' | 'reabertura' }) => postJson<Ateste>(`/atestes/${id}/${acao}`, {}),
    onSuccess: () => invalidar(cliente, contratoId),
  })
}

export function useExcluirAteste(contratoId: MaybeRefOrGetter<number>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => deleteJson(`/atestes/${id}`),
    onSuccess: () => invalidar(cliente, contratoId),
  })
}

// ---------- Atestes da despesa sem contrato (sem IMR, multas nem fiscal designado) ----------

export interface DadosAtesteDespesa {
  competencia: string | null
  tipoDocumento: TipoDocumentoPagamento
  numeroDocumento: string
  dataEmissao: string | null
  valorDocumento: number | null
  glosaAdicional: number | null
  motivoGlosaAdicional: string | null
  atestante: string | null
  dataAteste: string | null
  observacao: string | null
}

/** base: "/despesas-sem-contrato/3". */
export function useAtestesDespesa(base: MaybeRefOrGetter<string>) {
  return useQuery({
    queryKey: ['despesas', computed(() => toValue(base)), 'atestes'],
    queryFn: () => getJson<Ateste[]>(`${toValue(base)}/atestes`),
  })
}

function invalidarDespesa(cliente: ReturnType<typeof useQueryClient>) {
  cliente.invalidateQueries({ queryKey: ['execucao'] })
  return cliente.invalidateQueries({ queryKey: ['despesas'] })
}

export function useSalvarAtesteDespesa(base: MaybeRefOrGetter<string>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ id, versao, dados }: { id: number | null; dados: DadosAtesteDespesa; versao: string | null }) =>
      id ? putJson<Ateste>(`${toValue(base)}/atestes/${id}`, dados, versao) : postJson<Ateste>(`${toValue(base)}/atestes`, dados),
    onSuccess: () => invalidarDespesa(cliente),
  })
}

export function useAcaoAtesteDespesa(base: MaybeRefOrGetter<string>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ id, acao }: { id: number; acao: 'atestado' | 'reabertura' | 'exclusao' }) =>
      acao === 'exclusao' ? deleteJson(`${toValue(base)}/atestes/${id}`) : postJson(`${toValue(base)}/atestes/${id}/${acao}`, {}),
    onSuccess: () => invalidarDespesa(cliente),
  })
}

/** Mês anterior, "MM/AAAA": o mais comum ao atestar. */
export function mesAnterior(): string {
  const d = new Date()
  d.setDate(1)
  d.setMonth(d.getMonth() - 1)
  return `${String(d.getMonth() + 1).padStart(2, '0')}/${d.getFullYear()}`
}

/** "11/2026" → "2026-11-01"; null se inválido. */
export function competenciaIso(texto: string): string | null {
  const m = /^(\d{2})\/(\d{4})$/.exec(texto)
  return m && Number(m[1]) >= 1 && Number(m[1]) <= 12 ? `${m[2]}-${m[1]}-01` : null
}

// ---------- Processos sancionatórios ----------

export type Infracao = 'I' | 'II' | 'III' | 'IV' | 'V' | 'VI' | 'VII' | 'VIII' | 'IX' | 'X' | 'XI' | 'XII'
export type Sancao = 'ADVERTENCIA' | 'MULTA' | 'IMPEDIMENTO' | 'INIDONEIDADE'
export type Decisao = 'APLICADA' | 'ARQUIVADA'
export type ResultadoRecurso = 'PROVIDO' | 'PARCIALMENTE_PROVIDO' | 'NAO_PROVIDO'
export type FormaCobranca = 'DESCONTO_PAGAMENTO' | 'GARANTIA' | 'GUIA_RECOLHIMENTO' | 'COBRANCA_JUDICIAL'
export type SituacaoMulta = 'A_RECOLHER' | 'DESCONTADA' | 'PAGA' | 'DIVIDA_ATIVA'
export type Fase =
  | 'INSTAURADO' | 'AGUARDANDO_DEFESA' | 'AGUARDANDO_DECISAO' | 'PRAZO_RECURSO' | 'EM_RECURSO' | 'CONCLUIDO' | 'ARQUIVADO'

/** Infrações do art. 155 da Lei 14.133/2021. */
export const INFRACOES: Record<Infracao, string> = {
  I: 'dar causa à inexecução parcial do contrato',
  II: 'inexecução parcial que cause grave dano à Administração, aos serviços públicos ou ao interesse coletivo',
  III: 'dar causa à inexecução total do contrato',
  IV: 'deixar de entregar a documentação exigida para o certame',
  V: 'não manter a proposta',
  VI: 'não celebrar o contrato ou não entregar a documentação exigida para a contratação',
  VII: 'ensejar o retardamento da execução ou da entrega do objeto sem motivo justificado',
  VIII: 'apresentar declaração ou documentação falsa',
  IX: 'fraudar a licitação ou praticar ato fraudulento na execução do contrato',
  X: 'comportar-se de modo inidôneo ou cometer fraude de qualquer natureza',
  XI: 'praticar atos ilícitos com vistas a frustrar os objetivos da licitação',
  XII: 'praticar ato lesivo previsto no art. 5º da Lei nº 12.846/2013',
}

export const SANCOES: Record<Sancao, string> = {
  ADVERTENCIA: 'Advertência',
  MULTA: 'Multa',
  IMPEDIMENTO: 'Impedimento de licitar e contratar',
  INIDONEIDADE: 'Declaração de inidoneidade',
}

export const RESULTADOS_RECURSO: Record<ResultadoRecurso, string> = {
  PROVIDO: 'Provido (sanção afastada)',
  PARCIALMENTE_PROVIDO: 'Parcialmente provido',
  NAO_PROVIDO: 'Não provido',
}

export const FORMAS_COBRANCA: Record<FormaCobranca, string> = {
  DESCONTO_PAGAMENTO: 'Desconto nos pagamentos',
  GARANTIA: 'Execução da garantia',
  GUIA_RECOLHIMENTO: 'Guia de recolhimento',
  COBRANCA_JUDICIAL: 'Cobrança judicial',
}

export const SITUACOES_MULTA: Record<SituacaoMulta, string> = {
  A_RECOLHER: 'A recolher',
  DESCONTADA: 'Descontada',
  PAGA: 'Paga',
  DIVIDA_ATIVA: 'Inscrita em dívida ativa',
}

export const FASES: Record<Fase, string> = {
  INSTAURADO: 'Instaurado (falta notificar)',
  AGUARDANDO_DEFESA: 'Aguardando defesa',
  AGUARDANDO_DECISAO: 'Aguardando decisão',
  PRAZO_RECURSO: 'Decidido, no prazo de recurso',
  EM_RECURSO: 'Em recurso',
  CONCLUIDO: 'Concluído',
  ARQUIVADO: 'Arquivado',
}

export interface DadosProcesso {
  fornecedorId: number | null
  processoAdministrativo: string | null
  dataAbertura: string | null
  infracao: Infracao | null
  sancaoProposta: Sancao
  descricaoFatos: string
  dataNotificacao: string | null
  dataDefesa: string | null
  decisao: Decisao | null
  dataDecisao: string | null
  fundamentoDecisao: string | null
  sancaoAplicada: Sancao | null
  valorMulta: number | null
  prazoMeses: number | null
  dataInicioEfeitos: string | null
  dataPublicacao: string | null
  dataIntimacaoDecisao: string | null
  dataRecurso: string | null
  resultadoRecurso: ResultadoRecurso | null
  dataJulgamentoRecurso: string | null
  formaCobrancaMulta: FormaCobranca | null
  situacaoMulta: SituacaoMulta | null
  dataRegistroCadastro: string | null
  observacao: string | null
  ocorrenciaIds: number[]
}

export interface Processo extends Omit<DadosProcesso, 'fornecedorId' | 'ocorrenciaIds' | 'infracao' | 'dataAbertura'> {
  id: number
  fornecedor: { id: number; documento: string; nome: string }
  dataAbertura: string
  infracao: Infracao
  descricaoInfracao: string
  prazoDefesa: string | null
  percentualMulta: number | null
  dataFimEfeitos: string | null
  prazoRecurso: string | null
  prazoRegistroCadastro: string | null
  /** Já descontado em atestes fechados (só para multa cobrada por desconto). */
  valorDescontado: number | null
  /** Quanto falta lançar em ateste. */
  saldoMulta: number
  multaForaDaFaixaLegal: boolean
  fase: Fase
  descricaoFase: string
  pendencias: string[]
  ocorrencias: Ocorrencia[]
  alteradoEm: string
  alteradoPor: string
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export function useProcessos(contratoId: MaybeRefOrGetter<number>) {
  return useQuery({
    queryKey: ['contratos', computed(() => toValue(contratoId)), 'processos-sancionatorios'],
    queryFn: () => getJson<Processo[]>(`/contratos/${toValue(contratoId)}/processos-sancionatorios`),
  })
}

export function useSalvarProcesso(contratoId: MaybeRefOrGetter<number>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ id, versao, dados }: { id: number | null; dados: DadosProcesso; versao: string | null }) =>
      id
        ? putJson<Processo>(`/processos-sancionatorios/${id}`, dados, versao)
        : postJson<Processo>(`/contratos/${toValue(contratoId)}/processos-sancionatorios`, dados),
    onSuccess: () => invalidar(cliente, contratoId),
  })
}

export function useExcluirProcesso(contratoId: MaybeRefOrGetter<number>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => deleteJson(`/processos-sancionatorios/${id}`),
    onSuccess: () => invalidar(cliente, contratoId),
  })
}

// ---------- Histórico para o ateste ----------

export interface HistoricoAteste {
  contrato: {
    id: number
    numeroFormatado: string
    unidadeGestora: string
    processoAdministrativo: string
    objeto: string
    fornecedores: { id: number; documento: string; nome: string }[]
    dataInicioVigencia: string
    dataFinalAtual: string
    valorAtual: number
    glosaMaximaPercentual: number | null
  }
  ateste: Ateste
  inicioCompetencia: string
  fimCompetencia: string
  designados: {
    id: number
    descricaoPapel: string
    nome: string
    identificacao: string | null
    atoDesignacao: string | null
    dataInicio: string | null
    dataFim: string | null
  }[]
  ocorrencias: Ocorrencia[]
  processos: Processo[]
  multasADescontar: number
  atestesAnteriores: {
    id: number
    competencia: string
    documento: string
    valorDocumento: number
    glosaTotal: number
    valorAtestado: number
    valorMultasDescontadas: number
    valorAPagar: number
    situacao: SituacaoAteste
  }[]
  geradoEm: string
}

export function useHistoricoAteste(atesteId: MaybeRefOrGetter<number>) {
  return useQuery({
    queryKey: ['contratos', 'historico-ateste', computed(() => toValue(atesteId))],
    queryFn: () => getJson<HistoricoAteste>(`/atestes/${toValue(atesteId)}/historico`),
  })
}
