import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, type MaybeRefOrGetter, toValue } from 'vue'
import { deleteJson, getJson, postJson, putJson } from '../../api/cliente'
import { MESES } from '../receita/formato'

/**
 * Módulo de Gestão de Frota: unidades e serviços de transporte, veículos próprios e locados, atestados de
 * utilização (locação e aplicativo mensais; cartão combustível quinzenal), revisões e reparos e painel do DIM.
 */

export type Servico = 'LOCACAO' | 'APLICATIVO' | 'COMBUSTIVEL' | 'MANUTENCAO'
export type TipoAtestado = 'LOCACAO' | 'APLICATIVO' | 'COMBUSTIVEL'
export type SituacaoAtestado = 'RASCUNHO' | 'ENVIADO'
export type Avaliacao = 'SATISFATORIO' | 'PARCIALMENTE_SATISFATORIO' | 'INSATISFATORIO'
export type Propriedade = 'PROPRIO' | 'LOCADO'
export type CombustivelVeiculo = 'FLEX' | 'GASOLINA' | 'ETANOL' | 'DIESEL' | 'ELETRICO' | 'HIBRIDO'
export type CombustivelAbastecimento = 'GASOLINA' | 'ETANOL' | 'DIESEL'

export const SERVICOS: Record<Servico, { rotulo: string; icone: string }> = {
  LOCACAO: { rotulo: 'Locação de veículos', icone: 'sym_r_car_rental' },
  APLICATIVO: { rotulo: 'Aplicativo de transporte', icone: 'sym_r_local_taxi' },
  COMBUSTIVEL: { rotulo: 'Cartão combustível', icone: 'sym_r_local_gas_station' },
  MANUTENCAO: { rotulo: 'Manutenção (oficina)', icone: 'sym_r_build' },
}

export const TIPOS_ATESTADO: Record<TipoAtestado, { rotulo: string; curto: string; icone: string; periodicidade: string }> = {
  LOCACAO: { rotulo: 'Atestado de locação de veículo', curto: 'Locação', icone: 'sym_r_car_rental', periodicidade: 'Mensal' },
  APLICATIVO: {
    rotulo: 'Atestado de transporte por aplicativo',
    curto: 'Aplicativo',
    icone: 'sym_r_local_taxi',
    periodicidade: 'Mensal',
  },
  COMBUSTIVEL: {
    rotulo: 'Atestado de cartão combustível',
    curto: 'Combustível',
    icone: 'sym_r_local_gas_station',
    periodicidade: 'Quinzenal',
  },
}

export const AVALIACOES: { value: Avaliacao; label: string }[] = [
  { value: 'SATISFATORIO', label: 'Satisfatório' },
  { value: 'PARCIALMENTE_SATISFATORIO', label: 'Parcialmente satisfatório' },
  { value: 'INSATISFATORIO', label: 'Insatisfatório' },
]

export const COMBUSTIVEIS_VEICULO: { value: CombustivelVeiculo; label: string }[] = [
  { value: 'FLEX', label: 'Flex (álcool/gasolina)' },
  { value: 'GASOLINA', label: 'Gasolina' },
  { value: 'ETANOL', label: 'Etanol' },
  { value: 'DIESEL', label: 'Diesel' },
  { value: 'ELETRICO', label: 'Elétrico' },
  { value: 'HIBRIDO', label: 'Híbrido' },
]

export const COMBUSTIVEIS_ABASTECIMENTO: { value: CombustivelAbastecimento; label: string }[] = [
  { value: 'GASOLINA', label: 'Gasolina' },
  { value: 'ETANOL', label: 'Etanol' },
  { value: 'DIESEL', label: 'Diesel' },
]

// ---------- Períodos e prazos (mesma regra da API) ----------

/** Regra do sistema com o dia do prazo de cada atestado. */
export function regraDoPrazo(tipo: TipoAtestado, quinzena: number | null): string {
  if (tipo !== 'COMBUSTIVEL') return `FROTA_PRAZO_${tipo}`
  return quinzena === 1 ? 'FROTA_PRAZO_COMBUSTIVEL_1' : 'FROTA_PRAZO_COMBUSTIVEL_2'
}

const iso = (a: number, m: number, d: number) => `${a}-${String(m).padStart(2, '0')}-${String(d).padStart(2, '0')}`
const ultimoDia = (a: number, m: number) => new Date(a, m, 0).getDate()

/** Período de um atestado. Combustível: 1ª quinzena de 1 a 15, 2ª de 16 ao fim do mês. */
export function periodo(tipo: TipoAtestado, ano: number, mes: number, quinzena: number | null) {
  const primeira = tipo === 'COMBUSTIVEL' && quinzena === 1
  const segunda = tipo === 'COMBUSTIVEL' && quinzena !== 1
  return { inicio: iso(ano, mes, segunda ? 16 : 1), fim: iso(ano, mes, primeira ? 15 : ultimoDia(ano, mes)) }
}

/** Prazo do atestado: no mesmo mês para a 1ª quinzena do combustível, no mês seguinte para os outros. */
export function prazoDoAtestado(tipo: TipoAtestado, ano: number, mes: number, quinzena: number | null, dia: number) {
  if (tipo === 'COMBUSTIVEL' && quinzena === 1) return iso(ano, mes, dia)
  return mes === 12 ? iso(ano + 1, 1, dia) : iso(ano, mes + 1, dia)
}

export function rotuloCompetencia(mes: number, ano: number, quinzena: number) {
  const m = `${MESES[mes - 1]}/${ano}`
  return quinzena ? `${quinzena}ª quinzena de ${m.toLowerCase()}` : m
}

// ---------- Cadastros ----------

export interface DadosUnidade {
  /** Unidade do cadastro da Defensoria; só vale ao incluir. */
  unidadeDefensoriaId: number | null
  ativa: boolean
  usaVeiculoProprio: boolean
  usaLocacao: boolean
  usaAplicativo: boolean
  usaCombustivel: boolean
}

export interface Unidade extends DadosUnidade {
  id: number
  /** Nome, sigla, Regional e endereço vêm do módulo Unidades da Defensoria. */
  nome: string
  sigla: string | null
  regional: string | null
  endereco: string | null
  veiculos: number
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export interface DadosEmpresa {
  servico: Servico
  nome: string
  cnpj: string | null
  numeroContrato: string | null
  vigenciaFim: string | null
  ativa: boolean
}

export interface Empresa extends DadosEmpresa {
  id: number
  servicoDescricao: string
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export interface DadosVeiculo {
  propriedade: Propriedade
  placa: string
  prefixo: string | null
  marcaModelo: string
  anoFabricacao: number | null
  anoModelo: number | null
  cor: string | null
  combustivel: CombustivelVeiculo
  renavam: string | null
  unidadeId: number | null
  locadoraId: number | null
  valorMensal: number | null
  comMotorista: boolean
  cartaoCombustivel: string | null
  kmAtual: number | null
  ativo: boolean
  observacao: string | null
}

export interface Veiculo extends DadosVeiculo {
  id: number
  unidade: string
  locadora: string | null
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export function veiculoVazio(): DadosVeiculo {
  return {
    propriedade: 'LOCADO',
    placa: '',
    prefixo: null,
    marcaModelo: '',
    anoFabricacao: null,
    anoModelo: null,
    cor: null,
    combustivel: 'FLEX',
    renavam: null,
    unidadeId: null,
    locadoraId: null,
    valorMensal: null,
    comMotorista: false,
    cartaoCombustivel: null,
    kmAtual: null,
    ativo: true,
    observacao: null,
  }
}

function invalidar(cliente: ReturnType<typeof useQueryClient>) {
  return cliente.invalidateQueries({ queryKey: ['frota'] })
}

export function useUnidadesFrota() {
  return useQuery({ queryKey: ['frota', 'unidades'], queryFn: () => getJson<Unidade[]>('/frota/unidades') })
}

export function useEmpresasFrota() {
  return useQuery({ queryKey: ['frota', 'empresas'], queryFn: () => getJson<Empresa[]>('/frota/empresas') })
}

export function useVeiculos() {
  return useQuery({ queryKey: ['frota', 'veiculos'], queryFn: () => getJson<Veiculo[]>('/frota/veiculos') })
}

function salvarCadastro<D, R>(caminho: string) {
  return () => {
    const cliente = useQueryClient()
    return useMutation({
      mutationFn: ({ id, versao, dados }: { id: number | null; dados: D; versao: string | null }) =>
        id == null ? postJson<R>(`/frota/${caminho}`, dados) : putJson<R>(`/frota/${caminho}/${id}`, dados, versao),
      onSuccess: () => invalidar(cliente),
    })
  }
}

export const useSalvarUnidade = salvarCadastro<DadosUnidade, Unidade>('unidades')
export const useSalvarEmpresa = salvarCadastro<DadosEmpresa, Empresa>('empresas')
export const useSalvarVeiculo = salvarCadastro<DadosVeiculo, Veiculo>('veiculos')

/** Serviços de que a unidade dispõe, para mostrar como selos. */
export function servicosDaUnidade(u: DadosUnidade): Servico[] {
  const s: Servico[] = []
  if (u.usaLocacao) s.push('LOCACAO')
  if (u.usaAplicativo) s.push('APLICATIVO')
  if (u.usaCombustivel) s.push('COMBUSTIVEL')
  return s
}

export function dispoe(u: DadosUnidade, tipo: TipoAtestado): boolean {
  return tipo === 'LOCACAO' ? u.usaLocacao : tipo === 'APLICATIVO' ? u.usaAplicativo : u.usaCombustivel
}

// ---------- Atestados ----------

export interface ResumoAtestado {
  id: number
  tipo: TipoAtestado
  tipoTitulo: string
  unidadeId: number
  unidade: string
  ano: number
  mes: number
  quinzena: number
  referencia: string
  prazo: string
  situacao: SituacaoAtestado
  houveUtilizacao: boolean
  itens: number
  valor: number
  atrasado: boolean
  enviadoEm: string | null
  devolucaoMotivo: string | null
}

export interface ItemVeiculo {
  veiculoId: number | null
  kmInicial: number | null
  kmFinal: number | null
  observacao: string | null
}

export interface ItemCorrida {
  data: string
  numeroChamado: string | null
  solicitante: string
  passageiro: string | null
  origem: string | null
  destino: string
  justificativa: string
  km: number | null
  valor: number | null
}

export interface ItemAbastecimento {
  data: string
  cupom: string | null
  veiculoId: number | null
  posto: string | null
  hodometro: number | null
  combustivel: CombustivelAbastecimento
  litros: number | null
  valor: number | null
}

export interface DadosAtestado {
  empresaId: number | null
  houveUtilizacao: boolean
  avaliacao: Avaliacao | null
  ocorrencias: string | null
  responsavelNome: string | null
  responsavelCargo: string | null
  veiculos: ItemVeiculo[]
  corridas: ItemCorrida[]
  abastecimentos: ItemAbastecimento[]
}

export interface Atestado {
  resumo: ResumoAtestado
  empresaId: number | null
  empresa: string | null
  periodoInicio: string
  periodoFim: string
  avaliacao: Avaliacao | null
  ocorrencias: string | null
  responsavelNome: string | null
  responsavelCargo: string | null
  enviadoPor: string | null
  veiculos: (ItemVeiculo & { id: number; placa: string; marcaModelo: string; kmRodado: number | null; valorMensal: number | null })[]
  corridas: (ItemCorrida & { id: number })[]
  abastecimentos: (ItemAbastecimento & { id: number; placa: string })[]
  criadoPor: string
  criadoEm: string
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export function dadosDoAtestado(a: Atestado): DadosAtestado {
  return {
    empresaId: a.empresaId,
    houveUtilizacao: a.resumo.houveUtilizacao,
    avaliacao: a.avaliacao,
    ocorrencias: a.ocorrencias,
    responsavelNome: a.responsavelNome,
    responsavelCargo: a.responsavelCargo,
    veiculos: a.veiculos.map((v) => ({ veiculoId: v.veiculoId, kmInicial: v.kmInicial, kmFinal: v.kmFinal, observacao: v.observacao })),
    corridas: a.corridas.map(({ id: _id, ...c }) => c),
    abastecimentos: a.abastecimentos.map(({ id: _id, placa: _p, ...b }) => b),
  }
}

export interface FiltrosAtestado {
  ano: number
  mes: number | null
  tipo: TipoAtestado | null
  unidadeId: number | null
  situacao: SituacaoAtestado | null
}

export function parametrosAtestado(f: FiltrosAtestado): string {
  const p = new URLSearchParams({ ano: String(f.ano) })
  if (f.mes) p.set('mes', String(f.mes))
  if (f.tipo) p.set('tipo', f.tipo)
  if (f.unidadeId) p.set('unidadeId', String(f.unidadeId))
  if (f.situacao) p.set('situacao', f.situacao)
  return `?${p.toString()}`
}

export function useAtestados(filtros: MaybeRefOrGetter<FiltrosAtestado>) {
  const qs = computed(() => parametrosAtestado(toValue(filtros)))
  return useQuery({ queryKey: ['frota', 'atestados', qs], queryFn: () => getJson<ResumoAtestado[]>(`/frota/atestados${qs.value}`) })
}

export function useAtestado(id: MaybeRefOrGetter<number>) {
  return useQuery({
    queryKey: ['frota', 'atestado', computed(() => toValue(id))],
    queryFn: () => getJson<Atestado>(`/frota/atestados/${toValue(id)}`),
  })
}

export interface NovoAtestado {
  tipo: TipoAtestado
  unidadeId: number
  ano: number
  mes: number
  quinzena: number | null
}

export function useCriarAtestado() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (n: NovoAtestado) => postJson<Atestado>('/frota/atestados', n),
    onSuccess: () => invalidar(cliente),
  })
}

export function useSalvarAtestado(id: MaybeRefOrGetter<number>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ versao, dados }: { versao: string; dados: DadosAtestado }) =>
      putJson<Atestado>(`/frota/atestados/${toValue(id)}`, dados, versao),
    onSuccess: () => invalidar(cliente),
  })
}

export function useAcaoAtestado(id: MaybeRefOrGetter<number>) {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: async ({ acao, motivo }: { acao: 'envio' | 'devolucao' | 'exclusao'; motivo?: string }): Promise<void> => {
      if (acao === 'exclusao') await deleteJson(`/frota/atestados/${toValue(id)}`)
      else await postJson<Atestado>(`/frota/atestados/${toValue(id)}/${acao}`, acao === 'devolucao' ? { motivo } : {})
    },
    onSuccess: () => invalidar(cliente),
  })
}

export function urlDocumentoAtestado(id: number) {
  return `/frota/atestados/${id}/documento`
}

// ---------- Revisões e reparos ----------

export type TipoManutencao = 'REVISAO' | 'REPARO'
export type SituacaoManutencao = 'AGENDADA' | 'EM_ANDAMENTO' | 'CONCLUIDA'

export const SITUACOES_MANUTENCAO: { value: SituacaoManutencao; label: string; cor: string }[] = [
  { value: 'AGENDADA', label: 'Agendada', cor: 'info' },
  { value: 'EM_ANDAMENTO', label: 'Na oficina', cor: 'warning' },
  { value: 'CONCLUIDA', label: 'Concluída', cor: 'primary' },
]

export interface DadosManutencao {
  veiculoId: number | null
  tipo: TipoManutencao
  situacao: SituacaoManutencao
  dataEntrada: string
  dataSaida: string | null
  km: number | null
  oficina: string | null
  descricao: string
  documento: string | null
  valor: number | null
  proximaRevisaoData: string | null
  proximaRevisaoKm: number | null
}

export interface Manutencao extends DadosManutencao {
  id: number
  veiculo: string
  unidade: string
  criadoPor: string
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export function useManutencoes() {
  return useQuery({ queryKey: ['frota', 'manutencoes'], queryFn: () => getJson<Manutencao[]>('/frota/manutencoes') })
}

export const useSalvarManutencao = salvarCadastro<DadosManutencao, Manutencao>('manutencoes')

export function useExcluirManutencao() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => deleteJson(`/frota/manutencoes/${id}`),
    onSuccess: () => invalidar(cliente),
  })
}

// ---------- Painel ----------

export type SituacaoEntrega = 'PENDENTE' | 'ATRASADO' | 'RASCUNHO' | 'ENVIADO' | 'ENVIADO_COM_ATRASO'

export const SITUACOES_ENTREGA: Record<SituacaoEntrega, { rotulo: string; cor: string; icone: string }> = {
  PENDENTE: { rotulo: 'No prazo, não enviado', cor: 'grey-7', icone: 'sym_r_schedule' },
  RASCUNHO: { rotulo: 'Em preenchimento', cor: 'info', icone: 'sym_r_edit_note' },
  ATRASADO: { rotulo: 'Atrasado', cor: 'negative', icone: 'sym_r_alarm' },
  ENVIADO: { rotulo: 'Enviado', cor: 'primary', icone: 'sym_r_task_alt' },
  ENVIADO_COM_ATRASO: { rotulo: 'Enviado com atraso', cor: 'warning', icone: 'sym_r_task_alt' },
}

export interface Gasto {
  locacao: number
  aplicativo: number
  combustivel: number
  manutencao: number
}

export function totalGasto(g: Gasto): number {
  return g.locacao + g.aplicativo + g.combustivel + g.manutencao
}

export interface Painel {
  ano: number
  mes: number
  entregas: {
    unidadeId: number
    unidade: string
    tipo: TipoAtestado
    quinzena: number
    referencia: string
    prazo: string
    situacao: SituacaoEntrega
    atestadoId: number | null
  }[]
  meses: { mes: number; gasto: Gasto; kmLocacao: number; corridas: number; kmAplicativo: number; litros: number }[]
  unidades: { unidadeId: number; unidade: string; gasto: Gasto }[]
  alertas: { veiculoId: number; veiculo: string; unidade: string; alerta: string }[]
}

export function usePainelFrota(filtro: MaybeRefOrGetter<{ ano: number; mes: number }>) {
  return useQuery({
    queryKey: ['frota', 'painel', computed(() => toValue(filtro))],
    queryFn: () => {
      const f = toValue(filtro)
      return getJson<Painel>(`/frota/painel?ano=${f.ano}&mes=${f.mes}`)
    },
  })
}

export function anosRecentes(): number[] {
  const atual = new Date().getFullYear()
  return [atual + 1, atual, atual - 1, atual - 2]
}

export const OPCOES_MES = MESES.map((m, i) => ({ value: i + 1, label: m }))
