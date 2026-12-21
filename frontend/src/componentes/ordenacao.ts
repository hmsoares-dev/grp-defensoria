import { computed, reactive, toValue, type MaybeRefOrGetter } from 'vue'

/**
 * Ordenação de tabelas pelo cabeçalho (padrão do GRP).
 *
 * Toda tabela que lista registros deve poder ser ordenada clicando no título
 * da coluna: 1º clique = crescente, 2º = decrescente, 3º = volta à ordem original.
 *
 * - q-table: passe as colunas por `colunasOrdenaveis([...])`.
 * - q-markup-table: use `useOrdenacao(...)` e troque os `<th>` por `<ThOrdenavel>`.
 *
 * Veja docs/padrao-tabelas.md.
 */

const colador = new Intl.Collator('pt-BR', { numeric: true, sensitivity: 'base' })

function vazio(v: unknown): boolean {
  return v === null || v === undefined || v === '' || (typeof v === 'number' && Number.isNaN(v))
}

/**
 * Compara dois valores para ordenar: números e datas pelo valor, textos em
 * ordem alfabética do português (ignora acentos e maiúsculas, "2" antes de "10").
 * Valores vazios ficam sempre no fim.
 */
export function compararValores(a: unknown, b: unknown): number {
  if (vazio(a) || vazio(b)) return vazio(a) === vazio(b) ? 0 : vazio(a) ? 1 : -1
  if (typeof a === 'number' && typeof b === 'number') return a - b
  if (typeof a === 'boolean' && typeof b === 'boolean') return Number(a) - Number(b)
  if (a instanceof Date && b instanceof Date) return a.getTime() - b.getTime()
  return colador.compare(String(a), String(b))
}

/** Coluna de q-table aceita por `colunasOrdenaveis` (mesmo formato do Quasar). */
export interface ColunaTabela {
  name: string
  label: string
  // eslint-disable-next-line @typescript-eslint/no-explicit-any
  field: string | ((row: any) => any)
  sortable?: boolean
  // eslint-disable-next-line @typescript-eslint/no-explicit-any
  sort?: (a: any, b: any, rowA: any, rowB: any) => number
  // eslint-disable-next-line @typescript-eslint/no-explicit-any
  [outro: string]: any
}

/**
 * Deixa todas as colunas de uma q-table ordenáveis pelo cabeçalho.
 * Ficam de fora a coluna de botões (`name: 'acoes'`), colunas sem título
 * e as marcadas com `sortable: false`. Quando o texto exibido não serve para ordenar
 * (ex.: data formatada), informe na coluna um `field` com o valor bruto
 * ou uma função `sort`.
 */
export function colunasOrdenaveis<T extends ColunaTabela>(
  colunas: readonly T[],
): Array<T & Pick<ColunaTabela, 'sortable' | 'sort'>> {
  return colunas.map((c) => {
    if (c.sortable === false || c.name === 'acoes' || !c.label || c.field === '' || c.field === undefined) {
      return { ...c, sortable: false }
    }
    return { ...c, sortable: true, sort: c.sort ?? compararValores }
  })
}

/** Estado da ordenação de uma q-markup-table, passado a cada `<ThOrdenavel>`. */
export interface EstadoOrdenacao {
  chave: string | null
  descendente: boolean
  ordenar: (chave: string) => void
}

type Acessor<T> = (linha: T) => unknown

/** Cria o estado de ordenação (1º clique crescente, 2º decrescente, 3º ordem original). */
export function criarOrdenacao(): EstadoOrdenacao {
  const ordenacao: EstadoOrdenacao = reactive({
    chave: null,
    descendente: false,
    ordenar(chave: string) {
      if (ordenacao.chave !== chave) {
        ordenacao.chave = chave
        ordenacao.descendente = false
      } else if (!ordenacao.descendente) {
        ordenacao.descendente = true
      } else {
        ordenacao.chave = null
        ordenacao.descendente = false
      }
    },
  })
  return ordenacao
}

/**
 * Devolve uma cópia da lista ordenada conforme o estado. Útil quando a tabela
 * tem grupos (ordena as linhas dentro de cada grupo).
 */
export function ordenarLista<T>(
  lista: readonly T[] | null | undefined,
  ordenacao: EstadoOrdenacao,
  chaves: Record<string, Acessor<T>>,
): T[] {
  const copia = [...(lista ?? [])]
  const acessor = ordenacao.chave ? chaves[ordenacao.chave] : undefined
  if (!acessor) return copia
  const dir = ordenacao.descendente ? -1 : 1
  return copia.sort((a, b) => {
    const va = acessor(a)
    const vb = acessor(b)
    // vazios ficam no fim nos dois sentidos
    if (vazio(va) || vazio(vb)) return compararValores(va, vb)
    return compararValores(va, vb) * dir
  })
}

/**
 * Ordenação para q-markup-table (tabelas montadas à mão).
 *
 * @param linhas  lista original (ref, computed ou função)
 * @param chaves  para cada coluna ordenável, como obter o valor a comparar
 *
 * @example
 * const { linhas: veiculosOrdenados, ordenacao } = useOrdenacao(() => veiculos.value, {
 *   placa: (v) => v.placa,
 *   km: (v) => v.kmAtual,
 * })
 * // <ThOrdenavel :ordenacao="ordenacao" chave="placa">Placa</ThOrdenavel>
 * // <tr v-for="v in veiculosOrdenados" ...>
 */
export function useOrdenacao<T>(
  linhas: MaybeRefOrGetter<readonly T[] | null | undefined>,
  chaves: Record<string, Acessor<T>>,
) {
  const ordenacao = criarOrdenacao()
  const ordenadas = computed<T[]>(() => ordenarLista(toValue(linhas), ordenacao, chaves))
  return { linhas: ordenadas, ordenacao }
}

const NUMERO_ANO = /^\D*(\d+)\s*\/\s*(\d{4})\b/

/**
 * Para colunas no formato "número/ano" (contratos, processos, atas): ordena
 * pelo ano e depois pelo número, ex.: 15/2025 antes de 3/2026.
 * Uso: `{ ..., field: 'numeroFormatado', sort: compararNumeroAno }`.
 */
export function compararNumeroAno(a: unknown, b: unknown): number {
  const ma = NUMERO_ANO.exec(String(a ?? ''))
  const mb = NUMERO_ANO.exec(String(b ?? ''))
  if (!ma || !mb) return compararValores(a, b)
  return Number(ma[2]) - Number(mb[2]) || Number(ma[1]) - Number(mb[1]) || compararValores(a, b)
}

/**
 * Valor para ordenar "número/ano" em `useOrdenacao` (ano e depois número).
 * Uso: `contrato: (c) => chaveNumeroAno(c.numeroFormatado)`.
 */
export function chaveNumeroAno(texto: string | null | undefined): number | string | null {
  if (!texto) return null
  const m = NUMERO_ANO.exec(texto)
  return m ? Number(m[2]) * 1_000_000 + Number(m[1]) : texto
}
