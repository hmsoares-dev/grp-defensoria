import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, type MaybeRefOrGetter, toValue } from 'vue'
import { deleteJson, ErroApi, getJson, postForm, postJson, putJson } from '../../api/cliente'
import { hojeIso } from '../receita/formato'
import { useListasSistema, valeEm } from '../tabelas/listas'
import type { ListaControle } from './listas'

/** Controle Interno: apontamentos do TCE-SP, pedidos extraordinários, processos do Tribunal e prestação de contas anual. */
export type Especie = 'APONTAMENTO' | 'PEDIDO'
export type SituacaoRegistro = 'A_PROVIDENCIAR' | 'EM_ANDAMENTO' | 'RESPONDIDO' | 'ATENDIDO' | 'ENCERRADO'
export type SituacaoPrazo = 'VENCIDO' | 'VENCENDO' | 'NO_PRAZO'
export type SituacaoItem = 'PENDENTE' | 'EM_ELABORACAO' | 'PRONTO' | 'NAO_SE_APLICA'

export const SITUACOES: Record<SituacaoRegistro, string> = {
  A_PROVIDENCIAR: 'A providenciar',
  EM_ANDAMENTO: 'Em andamento',
  RESPONDIDO: 'Respondido, aguardando o Tribunal',
  ATENDIDO: 'Atendido',
  ENCERRADO: 'Encerrado sem providência',
}
export const SITUACOES_ITEM: Record<SituacaoItem, string> = {
  PENDENTE: 'Pendente',
  EM_ELABORACAO: 'Em elaboração',
  PRONTO: 'Pronto',
  NAO_SE_APLICA: 'Não se aplica',
}
export const encerrada = (s: SituacaoRegistro) => s === 'ATENDIDO' || s === 'ENCERRADO'

export interface DadosProcesso {
  numero: string
  tipo: string | null
  exercicio: number | null
  assunto: string
  relator: string | null
  fiscalizacao: string | null
  resultado: string | null
  dataDecisao: string | null
  link: string | null
  observacao: string | null
}
export interface Processo extends DadosProcesso {
  id: number
  tipoNome: string
  resultadoNome: string | null
  registros: number
  emAberto: number
}

export interface DadosRegistro {
  especie: Especie
  processoId: number | null
  orgao: string | null
  titulo: string
  descricao: string
  tipo: string | null
  assunto: string | null
  documento: string | null
  numeroDocumento: string | null
  dataDocumento: string | null
  dataCiencia: string | null
  prazo: string | null
  unidadeId: number | null
  responsavel: string | null
  processoInterno: string | null
  anteriorId: number | null
}
export interface Registro extends DadosRegistro {
  id: number
  processoNumero: string | null
  exercicio: number | null
  orgaoNome: string | null
  tipoNome: string
  assuntoNome: string
  documentoNome: string | null
  dataDocumento: string
  situacaoPrazo: SituacaoPrazo | null
  unidadeNome: string | null
  situacao: SituacaoRegistro
  providencias: number
  providenciasConcluidas: number
}
export interface Arquivo {
  id: number
  titulo: string
  nomeArquivo: string
  tamanho: number
  criadoPor: string
  criadoEm: string
}
export interface DadosProvidencia {
  descricao: string
  responsavel: string | null
  prazo: string | null
  concluidaEm: string | null
}
export interface Providencia extends DadosProvidencia {
  id: number
  situacaoPrazo: SituacaoPrazo | null
  versao: string
}
export interface DetalheRegistro {
  registro: Registro
  repete: Registro | null
  repetidoPor: Registro[]
  providencias: Providencia[]
  /** Do mais novo para o mais antigo. */
  historico: { id: number; situacao: SituacaoRegistro; data: string; observacao: string | null; criadoPor: string }[]
  arquivos: Arquivo[]
  versao: string
}
export interface DetalheProcesso {
  processo: Processo
  registros: Registro[]
  arquivos: Arquivo[]
  versao: string
}

export interface Prestacao {
  id: number
  exercicio: number
  unidadeGestoraId: number
  unidadeGestora: string
  prazo: string
  situacaoPrazo: SituacaoPrazo | null
  processoId: number | null
  processoNumero: string | null
  responsavel: string | null
  observacao: string | null
  enviadaEm: string | null
  protocolo: string | null
  motivoReabertura: string | null
  documentos: number
  /** Prontos ou que não se aplicam. */
  resolvidos: number
}
export interface ItemPrestacao {
  id: number
  nome: string
  /** Veio da lista em Tabelas; os outros foram incluídos só nesta prestação. */
  daLista: boolean
  situacao: SituacaoItem
  responsavel: string | null
  prazo: string | null
  situacaoPrazo: SituacaoPrazo | null
  observacao: string | null
  arquivos: Arquivo[]
  versao: string
}
export interface DetalhePrestacao {
  prestacao: Prestacao
  itens: ItemPrestacao[]
  versao: string
}

const BASE = '/controle-interno'
const CHAVE = 'controle-interno'

function consulta<T>(caminho: MaybeRefOrGetter<string>) {
  const c = computed(() => toValue(caminho))
  return useQuery({ queryKey: [CHAVE, c], queryFn: () => getJson<T>(`${BASE}${c.value}`) })
}
export const useRegistros = (especie: MaybeRefOrGetter<Especie>) => consulta<Registro[]>(() => `/registros?especie=${toValue(especie)}`)
export const useRegistro = (id: MaybeRefOrGetter<number>) => consulta<DetalheRegistro>(() => `/registros/${toValue(id)}`)
export const useProcessos = () => consulta<Processo[]>('/processos')
export const useProcesso = (id: MaybeRefOrGetter<number>) => consulta<DetalheProcesso>(() => `/processos/${toValue(id)}`)
export const usePrestacoes = () => consulta<Prestacao[]>('/prestacoes')
export const usePrestacao = (id: MaybeRefOrGetter<number>) => consulta<DetalhePrestacao>(() => `/prestacoes/${toValue(id)}`)

/** Fim do prazo pela regra de Tabelas, contado em dias úteis. */
export const buscarPrazoSugerido = (ciencia: string) =>
  getJson<{ prazo: string }>(`${BASE}/prazo-sugerido?ciencia=${ciencia}`).then((r) => r.prazo)

export type Gravacao =
  | { metodo: 'POST'; caminho: string; dados: unknown }
  | { metodo: 'PUT'; caminho: string; dados: unknown; versao: string }
  | { metodo: 'DELETE'; caminho: string }
  | { metodo: 'ARQUIVO'; dono: DonoArquivo; donoId: number; titulo: string; arquivo: File }
export type DonoArquivo = 'PROCESSO' | 'REGISTRO' | 'ITEM'

function executar(g: Gravacao): Promise<unknown> {
  if (g.metodo === 'POST') return postJson(`${BASE}${g.caminho}`, g.dados)
  if (g.metodo === 'PUT') return putJson(`${BASE}${g.caminho}`, g.dados, g.versao)
  if (g.metodo === 'DELETE') return deleteJson(`${BASE}${g.caminho}`)
  const corpo = new FormData()
  corpo.append('dono', g.dono)
  corpo.append('donoId', String(g.donoId))
  corpo.append('titulo', g.titulo)
  corpo.append('arquivo', g.arquivo)
  return postForm(`${BASE}/arquivos`, corpo)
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

/** Itens em uso hoje ou na data do documento, mais o que o registro já tem. */
export function useOpcoesControle() {
  const listas = useListasSistema()
  return (lista: ListaControle, atual?: string | null, data?: string | null) => {
    const hoje = hojeIso()
    return (listas.data.value?.listas.find((l) => l.codigo === lista)?.itens ?? [])
      .filter((i) => i.codigo === atual || i.periodos.some((p) => valeEm(p, hoje) || (data && valeEm(p, data))))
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
export const processoVazio = (): DadosProcesso => ({
  numero: '', tipo: 'CONTAS_ANUAIS', exercicio: null, assunto: '', relator: null, fiscalizacao: null, resultado: null, dataDecisao: null, link: null, observacao: null,
})
export const registroVazio = (especie: Especie, processoId: number | null = null): DadosRegistro => ({
  especie, processoId, orgao: null, titulo: '', descricao: '', tipo: null, assunto: null, documento: null, numeroDocumento: null,
  dataDocumento: null, dataCiencia: null, prazo: null, unidadeId: null, responsavel: null, processoInterno: null, anteriorId: null,
})

export const semAcento = (t: string) => t.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase()
