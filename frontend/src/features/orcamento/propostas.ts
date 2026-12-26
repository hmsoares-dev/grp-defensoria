import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { type MaybeRefOrGetter, toValue } from 'vue'
import { getJson, putJson, VERSAO_NOVA } from '../../api/cliente'
import { cores } from '../../tema/temas'
import type { Ref } from '../receita/arrecadacao'

/** As três etapas do orçamento, na ordem em que acontecem. */
export type Etapa = 'pos' | 'ploa' | 'loa'

/** A cor acompanha o tema: ler dentro do computed ou do template, sem copiar o objeto. */
export const ETAPAS: { chave: Etapa; sigla: string; nome: string; readonly cor: string }[] = [
  { chave: 'pos', sigla: 'POS', nome: 'Proposta Orçamentária Setorial (Defensoria)', get cor() { return cores.azul } },
  { chave: 'ploa', sigla: 'PLOA', nome: 'Projeto da LOA (Governo → ALESP)', get cor() { return cores.laranja } },
  { chave: 'loa', sigla: 'LOA', nome: 'Lei aprovada', get cor() { return cores.turquesa } },
]

/** Uma dotação nas três etapas. null = a etapa não tem a dotação (ou o valor ainda não foi informado). */
export interface LinhaProposta {
  propostaId: number | null
  unidadeGestora: Ref
  programaTrabalho: string
  funcao: Ref
  subfuncao: Ref
  programa: Ref
  acao: Ref
  natureza: Ref
  fonte: Ref
  pos: number | null
  ploa: number | null
  loa: number | null
  /** Nula enquanto não há registro gravado. */
  versao: string | null
}

export interface ComparacaoPropostas {
  exercicio: number
  temLoa: boolean
  situacaoLoa: 'EM_ELABORACAO' | 'PUBLICADA' | null
  linhas: LinhaProposta[]
  totalPos: number
  totalPloa: number
  totalLoa: number
}

export interface ValoresProposta {
  unidadeGestoraId: number
  funcaoId: number
  subfuncaoId: number
  programaId: number
  acaoId: number
  naturezaId: number
  fonteId: number
  pos: number | null
  ploa: number | null
}

export function useComparacaoPropostas(exercicio: MaybeRefOrGetter<number | null>) {
  return useQuery({
    queryKey: ['propostas-orcamentarias', exercicio],
    queryFn: () => getJson<ComparacaoPropostas>(`/propostas-orcamentarias/${toValue(exercicio)}`),
    enabled: () => !!toValue(exercicio),
  })
}

export function useSalvarProposta() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ exercicio, versao, valores }: { exercicio: number; versao: string | null; valores: ValoresProposta }) =>
      putJson<void>(`/propostas-orcamentarias/${exercicio}`, valores, versao ?? VERSAO_NOVA),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['propostas-orcamentarias'] }),
  })
}

/** Etapas que têm tela de cadastro própria (Lei Orçamentária > POS e > PLOA). */
export type EtapaCadastro = 'pos' | 'ploa'

export type ChaveDotacao = Omit<ValoresProposta, 'pos' | 'ploa'>

/** Grava só o valor de uma etapa, sem mexer na outra; null apaga o valor dessa etapa. */
export function useSalvarEtapa() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({
      exercicio,
      etapa,
      versao,
      chave,
      valor,
    }: { exercicio: number; etapa: EtapaCadastro; versao: string | null; chave: ChaveDotacao; valor: number | null }) =>
      putJson<void>(`/propostas-orcamentarias/${exercicio}/${etapa}`, { ...chave, valor }, versao ?? VERSAO_NOVA),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['propostas-orcamentarias'] }),
  })
}

/** Exercícios para escolher: o ano que vem, o atual, os que têm LOA e o já escolhido, do mais novo ao mais antigo. */
export function listaExercicios(comLoa: number[], escolhido: number | null): number[] {
  const ano = new Date().getFullYear()
  const anos = new Set<number>([ano + 1, ano, ...(escolhido ? [escolhido] : []), ...comLoa])
  return [...anos].sort((a, b) => b - a)
}

// ---------- Agrupamento para a comparação ----------

export type Agrupamento = 'UG' | 'GRUPO' | 'NATUREZA' | 'PROGRAMA' | 'ACAO' | 'FONTE' | 'DOTACAO'

export const AGRUPAMENTOS: { value: Agrupamento; label: string }[] = [
  { value: 'GRUPO', label: 'Grupo de despesa' },
  { value: 'NATUREZA', label: 'Natureza da despesa' },
  { value: 'UG', label: 'Unidade Gestora' },
  { value: 'PROGRAMA', label: 'Programa' },
  { value: 'ACAO', label: 'Ação (programa de trabalho)' },
  { value: 'FONTE', label: 'Fonte de recurso' },
  { value: 'DOTACAO', label: 'Dotação (linha a linha)' },
]

/** Grupos de natureza de despesa (Portaria Interministerial 163/2001): 2º dígito da natureza. */
const GRUPOS_DESPESA: Record<string, string> = {
  '1': 'Pessoal e encargos sociais',
  '2': 'Juros e encargos da dívida',
  '3': 'Outras despesas correntes',
  '4': 'Investimentos',
  '5': 'Inversões financeiras',
  '6': 'Amortização da dívida',
  '9': 'Reserva de contingência',
}

export interface LinhaComparada {
  chave: string
  codigo: string
  descricao: string
  pos: number
  ploa: number
  loa: number
}

function grupo(l: LinhaProposta): { codigo: string; descricao: string } {
  const [categoria, g] = l.natureza.codigo.split('.')
  return { codigo: `${categoria}.${g}`, descricao: GRUPOS_DESPESA[g] ?? 'Outros' }
}

function rotulo(l: LinhaProposta, a: Agrupamento): { codigo: string; descricao: string } {
  switch (a) {
    case 'UG':
      return l.unidadeGestora
    case 'GRUPO':
      return grupo(l)
    case 'NATUREZA':
      return l.natureza
    case 'PROGRAMA':
      return l.programa
    case 'ACAO':
      return { codigo: l.programaTrabalho, descricao: l.acao.descricao }
    case 'FONTE':
      return l.fonte
    case 'DOTACAO':
      return {
        codigo: `${l.unidadeGestora.codigo} · ${l.programaTrabalho} · ${l.natureza.codigo} · ${l.fonte.codigo}`,
        descricao: `${l.acao.descricao} · ${l.natureza.descricao}`,
      }
  }
}

/** Soma POS, PLOA e LOA pelo agrupamento escolhido (valor vazio conta como zero), em ordem de código. */
export function agrupar(linhas: LinhaProposta[], a: Agrupamento): LinhaComparada[] {
  const mapa = new Map<string, LinhaComparada>()
  for (const l of linhas) {
    const r = rotulo(l, a)
    const item = mapa.get(r.codigo) ?? { chave: r.codigo, codigo: r.codigo, descricao: r.descricao, pos: 0, ploa: 0, loa: 0 }
    item.pos += l.pos ?? 0
    item.ploa += l.ploa ?? 0
    item.loa += l.loa ?? 0
    mapa.set(r.codigo, item)
  }
  return [...mapa.values()].sort((x, y) => x.codigo.localeCompare(y.codigo, 'pt-BR', { numeric: true }))
}

/** Variação percentual de "de" para "para"; null quando "de" é zero (não há base para comparar). */
export function variacao(de: number, para: number): number | null {
  return de === 0 ? null : ((para - de) / de) * 100
}

export function formatarVariacao(p: number | null): string {
  if (p === null) return '—'
  const s = Math.abs(p).toLocaleString('pt-BR', { minimumFractionDigits: 1, maximumFractionDigits: 1 })
  return `${p > 0 ? '+' : p < 0 ? '−' : ''}${s}%`
}
