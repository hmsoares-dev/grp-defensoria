import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, type MaybeRefOrGetter, toValue } from 'vue'
import { deleteJson, ErroApi, getJson, postJson, putJson } from '../../api/cliente'
import { hojeIso } from '../receita/formato'
import { useListasSistema, valeEm } from '../tabelas/listas'
import type { ListaEquipamentos } from './listas'

/** Equipamentos e licenças de software: com quem está cada um, e os termos de recebimento e de devolução. */
export type SituacaoAparelho = 'DISPONIVEL' | 'EM_USO' | 'MANUTENCAO' | 'EXTRAVIADO' | 'BAIXADO'
export type Desfecho = 'DEVOLVIDO' | 'EXTRAVIADO'
/** Termo que falta assinar. ATRASADO: passou dos dias definidos em Tabelas. */
export type FaltaTermo = 'PENDENTE' | 'ATRASADO'
export type TipoTermo = 'RECEBIMENTO' | 'DEVOLUCAO'
export type SituacaoTermo = 'A_ENVIAR' | 'RECUSADO' | 'AGUARDANDO' | 'FALTA_SEI' | 'ASSINADO' | 'SEI'
export type Validade = 'VENCIDA' | 'VENCENDO' | 'EM_DIA'

export const TERMOS: Record<TipoTermo, string> = { RECEBIMENTO: 'Termo de recebimento', DEVOLUCAO: 'Termo de devolução' }
export const SITUACOES_TERMO: Record<SituacaoTermo, string> = {
  A_ENVIAR: 'Falta enviar para assinatura',
  AGUARDANDO: 'Aguardando assinatura',
  RECUSADO: 'Recusado',
  FALTA_SEI: 'Falta o nº do SEI',
  ASSINADO: 'Assinado no GRP',
  SEI: 'Assinado no SEI',
}
export const SITUACOES: Record<SituacaoAparelho, string> = {
  DISPONIVEL: 'Disponível',
  EM_USO: 'Em uso',
  MANUTENCAO: 'Em manutenção',
  EXTRAVIADO: 'Extraviado',
  BAIXADO: 'Baixado',
}

/** Um termo enviado para alguém assinar no GRP. */
export interface EnvioTermo {
  id: number
  termo: TipoTermo
  nome: string
  login: string
  situacao: 'AGUARDANDO' | 'ASSINADO' | 'RECUSADO' | 'CANCELADO'
  enviadoEm: string
  enviadoPor: string
  respondidoEm: string | null
  /** Da recusa ou do cancelamento. */
  motivo: string | null
  /** O que vai no fim do termo assinado. */
  assinatura: string | null
  /** Falso quando quem respondeu estava em um GRP sem login. */
  identidadeConfirmada: boolean | null
}
export interface EstadoTermo {
  situacao: SituacaoTermo
  /** Nulo quando já está assinado. */
  falta: FaltaTermo | null
  envio: EnvioTermo | null
  podeEnviar: boolean
}

export interface DadosAparelho {
  tipoId: number
  modelo: string
  imei: string | null
  imei2: string | null
  linha: string | null
  operadora: string | null
  patrimonio: string | null
  contrato: string | null
  observacao: string | null
  /** Campos próprios do tipo, pelo número do campo. */
  valores: Record<string, string | null>
}
export interface DadosEntrega {
  responsavel: string
  matricula: string | null
  cargo: string | null
  unidadeId: number | null
  dataEntrega: string
  acessorios: string | null
  estado: string | null
  sei: string | null
  observacao: string | null
}
export interface Entrega extends DadosEntrega {
  id: number
  unidadeNome: string | null
  /** A linha que estava no equipamento durante esta entrega. */
  linha: string | null
  termoRecebimento: string
  termoRecebimentoEstado: EstadoTermo
  /** Nulo enquanto o equipamento está com a pessoa. */
  desfecho: Desfecho | null
  dataDevolucao: string | null
  recebedor: string | null
  acessoriosDevolvidos: string | null
  estadoDevolucao: string | null
  seiDevolucao: string | null
  observacaoDevolucao: string | null
  termoDevolucao: string | null
  /** Nulo sem devolução ou no extravio, que não tem termo. */
  termoDevolucaoEstado: EstadoTermo | null
  /** Todos, do mais novo para o mais antigo. */
  envios: EnvioTermo[]
  registradoPor: string
  versao: string
}
export interface Aparelho extends DadosAparelho {
  id: number
  operadoraNome: string | null
  situacao: SituacaoAparelho
  motivoSituacao: string | null
  atual: Entrega | null
  faltaTermo: FaltaTermo | null
}
/** Linha da tela Termos. */
export interface Termo {
  entregaId: number
  termo: TipoTermo
  aparelhoId: number
  tipoId: number
  tipoNome: string
  modelo: string
  responsavel: string
  recebedor: string | null
  unidadeNome: string | null
  /** Da entrega ou da devolução. */
  data: string
  sei: string | null
  texto: string
  estado: EstadoTermo
}
export interface DetalheAparelho {
  aparelho: Aparelho
  /** Da mais nova para a mais antiga. */
  entregas: Entrega[]
  versao: string
}

export interface DadosLicenca {
  produto: string
  fabricante: string | null
  tipo: string | null
  quantidade: number | null
  inicio: string | null
  fim: string | null
  contrato: string | null
  sei: string | null
  observacao: string | null
}
export interface Licenca extends DadosLicenca {
  id: number
  tipoNome: string
  quantidade: number
  distribuidas: number
  saldo: number
  validade: Validade | null
  /** Pessoas, Unidades e contas que estão com a licença. */
  com: string[]
}
export interface DadosDistribuicao {
  responsavel: string | null
  matricula: string | null
  cargo: string | null
  unidadeId: number | null
  dataEntrega: string
  quantidade: number | null
  conta: string | null
  sei: string | null
  observacao: string | null
}
export interface Distribuicao extends DadosDistribuicao {
  id: number
  unidadeNome: string | null
  dataRetirada: string | null
  motivoRetirada: string | null
  registradoPor: string
  versao: string
}
export interface DetalheLicenca {
  licenca: Licenca
  distribuicoes: Distribuicao[]
  versao: string
}

const BASE = '/equipamentos'
const CHAVE = 'equipamentos'

function consulta<T>(caminho: MaybeRefOrGetter<string>) {
  const c = computed(() => toValue(caminho))
  return useQuery({ queryKey: [CHAVE, c], queryFn: () => getJson<T>(`${BASE}${c.value}`) })
}
export const useAparelhos = (tipo: MaybeRefOrGetter<number>) => consulta<Aparelho[]>(() => `/aparelhos?tipo=${toValue(tipo)}`)
export const useAparelho = (id: MaybeRefOrGetter<number>) => consulta<DetalheAparelho>(() => `/aparelhos/${toValue(id)}`)
export const useTermos = () => consulta<Termo[]>('/termos')
export const useDestinatarios = () => consulta<{ login: string; nome: string }[]>('/destinatarios')
export const useLicencas = () => consulta<Licenca[]>('/licencas')
export const useLicenca = (id: MaybeRefOrGetter<number>) => consulta<DetalheLicenca>(() => `/licencas/${toValue(id)}`)

export type Gravacao =
  | { metodo: 'POST'; caminho: string; dados: unknown }
  | { metodo: 'PUT'; caminho: string; dados: unknown; versao: string }
  | { metodo: 'DELETE'; caminho: string }

function executar(g: Gravacao): Promise<unknown> {
  if (g.metodo === 'POST') return postJson(`${BASE}${g.caminho}`, g.dados)
  if (g.metodo === 'PUT') return putJson(`${BASE}${g.caminho}`, g.dados, g.versao)
  return deleteJson(`${BASE}${g.caminho}`)
}

/** Grava e relê o módulo. Com "saiu", a página do registro excluído não é relida. */
export function useGravar() {
  const cliente = useQueryClient()
  const m = useMutation({ mutationFn: executar })
  async function gravar(g: Gravacao, saiu = false): Promise<{ resposta?: unknown; erro: string | null }> {
    try {
      const resposta = await m.mutateAsync(g)
      void cliente.invalidateQueries({ queryKey: [CHAVE], refetchType: saiu ? 'none' : 'active' })
      void cliente.invalidateQueries({ queryKey: ['meus-termos'] })
      void cliente.invalidateQueries({ queryKey: ['tipos-equipamento'] })
      return { resposta, erro: null }
    } catch (e) {
      return { erro: e instanceof ErroApi ? e.message : 'Não foi possível salvar.' }
    }
  }
  return { gravar, gravando: m.isPending }
}

/** Itens em uso hoje, mais o que o registro já tem. */
export function useOpcoesEquipamentos() {
  const listas = useListasSistema()
  return (lista: ListaEquipamentos, atual?: string | null) => {
    const hoje = hojeIso()
    return (listas.data.value?.listas.find((l) => l.codigo === lista)?.itens ?? [])
      .filter((i) => i.codigo === atual || i.periodos.some((p) => valeEm(p, hoje)))
      .map((i) => ({ value: i.codigo, label: (i.periodos.find((p) => p.inicio <= hoje) ?? i.periodos[0]).descricao }))
      .sort((a, b) => a.label.localeCompare(b.label))
  }
}

/** Preenche o formulário só com os campos que a gravação aceita. */
export function copiarCampos<T extends object>(vazio: T, origem: Partial<T> | undefined): T {
  const d = { ...vazio }
  for (const k of Object.keys(vazio) as (keyof T)[]) if (origem && k in origem) d[k] = origem[k] as T[keyof T]
  return d
}

/** (11) 91234-5678; o número com outra quantidade de algarismos sai como está. */
export function formatarLinha(linha: string | null): string {
  if (!linha) return ''
  if (linha.length !== 10 && linha.length !== 11) return linha
  return `(${linha.slice(0, 2)}) ${linha.slice(2, -4)}-${linha.slice(-4)}`
}

/** "30/12/2026 às 09:15", no fuso de quem está vendo. */
export function formatarMomento(instante: string): string {
  const d = new Date(instante)
  return `${d.toLocaleDateString('pt-BR')} às ${d.toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' })}`
}

export const semAcento = (t: string) => t.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase()
