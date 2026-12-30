import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, type MaybeRefOrGetter, toValue } from 'vue'
import { deleteJson, ErroApi, getJson, postJson } from '../../api/cliente'
import type { ItemMenu } from '../inicio/modulos'
import { formatarData, hojeIso } from '../receita/formato'
import { valeEm } from '../tabelas/listas'

/** Tipos de equipamento que o Administrador mantém em Tabelas, cada um com os próprios campos. */
export type FormatoCampo = 'TEXTO' | 'NUMERO' | 'DATA' | 'SIM_NAO' | 'LISTA'
export const FORMATOS: Record<FormatoCampo, string> = {
  TEXTO: 'Texto',
  NUMERO: 'Número',
  DATA: 'Data',
  SIM_NAO: 'Sim ou não',
  LISTA: 'Lista de opções',
}

export interface Periodo {
  id: number
  inicio: string
  /** Nulo quando vale daqui em diante. */
  fim: string | null
  motivo: string
  /** Preenchido quando saiu de uso; vazio quando só mudou. */
  motivoFim: string | null
  registradoPor: string
}
export interface PeriodoTipo extends Periodo {
  nome: string
  /** Nome no menu. */
  plural: string
  usaImei: boolean
  usaLinha: boolean
}
export interface PeriodoCampo extends Periodo {
  nome: string
  obrigatorio: boolean
  unico: boolean
  noTermo: boolean
  ordem: number
  opcoes: string[]
}
/** Períodos do mais novo para o mais antigo. */
export interface CampoTipo {
  id: number
  formato: FormatoCampo
  /** Já preenchido em algum equipamento: não dá para excluir, só encerrar. */
  usado: boolean
  periodos: PeriodoCampo[]
}
export interface TipoEquipamento {
  id: number
  usado: boolean
  periodos: PeriodoTipo[]
  campos: CampoTipo[]
}

/** Celular e modem vêm prontos com o GRP. */
export const TIPO_CELULAR = 1
export const TIPO_MODEM = 2
const ICONES: Record<number, string> = { [TIPO_CELULAR]: 'sym_r_smartphone', [TIPO_MODEM]: 'sym_r_router' }

export const rotaTipo = (id: number) => `/equipamentos/tipos/${id}`
export const rotaEquipamento = (id: number) => `/equipamentos/aparelhos/${id}`

const CHAVE = ['tipos-equipamento']

export function useTipos(ativo: MaybeRefOrGetter<boolean> = true) {
  return useQuery({
    queryKey: CHAVE,
    queryFn: () => getJson<{ podeAlterar: boolean; tipos: TipoEquipamento[] }>('/tipos-equipamento'),
    enabled: computed(() => toValue(ativo)),
  })
}

/** O período de hoje, ou o último que já começou, ou o que vai começar. */
export function atual<P extends Periodo>(periodos: P[], hoje = hojeIso()): P {
  return periodos.find((p) => p.inicio <= hoje) ?? periodos[periodos.length - 1]
}
export const emUso = (x: { periodos: Periodo[] }, hoje = hojeIso()) => x.periodos.some((p) => valeEm(p, hoje))

/** Campos em uso hoje, na ordem da tela. */
export function camposDeHoje(tipo: TipoEquipamento | undefined): { campo: CampoTipo; regra: PeriodoCampo }[] {
  const hoje = hojeIso()
  return (tipo?.campos ?? [])
    .flatMap((campo) => campo.periodos.filter((p) => valeEm(p, hoje)).map((regra) => ({ campo, regra })))
    .sort((a, b) => a.regra.ordem - b.regra.ordem || a.regra.nome.localeCompare(b.regra.nome))
}

/** O valor gravado como a pessoa lê e digita. */
export function exibirValor(formato: FormatoCampo, valor: string): string {
  if (formato === 'NUMERO') return valor.replace('.', ',')
  if (formato === 'DATA') return formatarData(valor)
  if (formato === 'SIM_NAO') return valor === 'SIM' ? 'Sim' : 'Não'
  return valor
}

/** "Telefone celular" no meio de uma frase; a sigla, como "TV", fica como está. */
export const naFrase = (nome: string) => (/^.\p{Lu}/u.test(nome) ? nome : nome.charAt(0).toLowerCase() + nome.slice(1))

/** Um item de menu para cada tipo em uso e para os encerrados que ainda têm equipamento. */
export function itensDeTipos(tipos: TipoEquipamento[]): ItemMenu[] {
  return tipos
    .filter((t) => emUso(t) || (t.usado && atual(t.periodos).inicio <= hojeIso()))
    .map((t) => ({ id: `equipamentos.tipo-${t.id}`, para: rotaTipo(t.id), rotulo: atual(t.periodos).plural, icone: ICONES[t.id] ?? 'sym_r_devices_other' }))
}

/** Inclui, muda, encerra... e relê os tipos e os equipamentos. Devolve a mensagem de erro, ou null. */
export function useMudarTipos() {
  const cliente = useQueryClient()
  const m = useMutation({
    mutationFn: ({ caminho, dados }: { caminho: string; dados?: unknown }): Promise<unknown> =>
      dados === undefined ? deleteJson(`/tipos-equipamento${caminho}`) : postJson(`/tipos-equipamento${caminho}`, dados),
    onSuccess: async () => {
      void cliente.invalidateQueries({ queryKey: ['equipamentos'] })
      await cliente.invalidateQueries({ queryKey: CHAVE })
    },
  })
  async function mudar(caminho: string, dados?: unknown): Promise<{ resposta?: unknown; erro: string | null }> {
    try {
      return { resposta: await m.mutateAsync({ caminho, dados }), erro: null }
    } catch (e) {
      return { erro: e instanceof ErroApi ? e.message : 'Não foi possível salvar.' }
    }
  }
  return { mudar, mudando: m.isPending }
}
