import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, type MaybeRefOrGetter, toValue } from 'vue'
import { deleteJson, ErroApi, getJson, postJson, putJson } from '../../api/cliente'
import { hojeIso } from '../receita/formato'
import { useListasSistema, valeEm } from '../tabelas/listas'
import type { ListaEquipamentos } from './listas'

/** Celulares, modems e licenças de software: com quem está cada um, e os termos de recebimento e de devolução. */
export type EspecieAparelho = 'CELULAR' | 'MODEM'
export type SituacaoAparelho = 'DISPONIVEL' | 'EM_USO' | 'MANUTENCAO' | 'EXTRAVIADO' | 'BAIXADO'
export type Desfecho = 'DEVOLVIDO' | 'EXTRAVIADO'
/** Termo sem número do SEI. ATRASADO: passou dos dias definidos em Tabelas. */
export type FaltaSei = 'PENDENTE' | 'ATRASADO'
export type Validade = 'VENCIDA' | 'VENCENDO' | 'EM_DIA'

export const ESPECIES: Record<EspecieAparelho, { um: string; muitos: string; rota: string }> = {
  CELULAR: { um: 'celular', muitos: 'Celulares', rota: '/equipamentos/celulares' },
  MODEM: { um: 'modem', muitos: 'Modems', rota: '/equipamentos/modems' },
}
export const SITUACOES: Record<SituacaoAparelho, string> = {
  DISPONIVEL: 'Disponível',
  EM_USO: 'Em uso',
  MANUTENCAO: 'Em manutenção',
  EXTRAVIADO: 'Extraviado',
  BAIXADO: 'Baixado',
}

export interface DadosAparelho {
  especie: EspecieAparelho
  modelo: string
  imei: string
  imei2: string | null
  linha: string | null
  operadora: string | null
  patrimonio: string | null
  contrato: string | null
  observacao: string | null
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
  /** A linha que estava no aparelho durante esta entrega. */
  linha: string | null
  faltaSei: FaltaSei | null
  termoRecebimento: string
  /** Nulo enquanto o aparelho está com a pessoa. */
  desfecho: Desfecho | null
  dataDevolucao: string | null
  recebedor: string | null
  acessoriosDevolvidos: string | null
  estadoDevolucao: string | null
  seiDevolucao: string | null
  faltaSeiDevolucao: FaltaSei | null
  observacaoDevolucao: string | null
  termoDevolucao: string | null
  registradoPor: string
  versao: string
}
export interface Aparelho extends DadosAparelho {
  id: number
  operadoraNome: string | null
  situacao: SituacaoAparelho
  motivoSituacao: string | null
  atual: Entrega | null
  faltaSei: FaltaSei | null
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
export const useAparelhos = (especie: MaybeRefOrGetter<EspecieAparelho>) => consulta<Aparelho[]>(() => `/aparelhos?especie=${toValue(especie)}`)
export const useAparelho = (id: MaybeRefOrGetter<number>) => consulta<DetalheAparelho>(() => `/aparelhos/${toValue(id)}`)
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

export const semAcento = (t: string) => t.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase()
