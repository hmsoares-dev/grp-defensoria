const moeda = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' })

export function formatarMoeda(valor: number): string {
  return moeda.format(valor)
}

/** Preço unitário, com até 4 casas: 0.0149 → "R$ 0,0149"; 10 → "R$ 10,00". */
export function formatarPrecoUnitario(v: number): string {
  return v.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL', minimumFractionDigits: 2, maximumFractionDigits: 4 })
}

/** "2026-11-10" → "10/11/2026" (sem passar por Date, para não sofrer com fuso horário). */
export function formatarData(iso: string): string {
  const [ano, mes, dia] = iso.split('-')
  return `${dia}/${mes}/${ano}`
}

const BRASILEIRO = /^-?([1-9]\d{0,2}(\.\d{3})+|\d+)(,(\d+))?$/
const COM_PONTO = /^-?\d+(\.(\d+))?$/

/**
 * Número digitado, com até `casas` decimais: "1.234,56", "1234,56" ou "1234.56". "1.500" é mil e quinhentos, como as
 * telas mostram. NaN se vazio, negativo (sem `negativo`) ou fora do formato, como "12.34,56".
 */
export function lerNumero(texto: string | null | undefined, casas = 2, negativo = false): number {
  const limpo = (texto ?? '').replace(/\s|R\$/g, '')
  if (!negativo && limpo.startsWith('-')) return NaN
  const brasileiro = BRASILEIRO.exec(limpo)
  const decimais = (brasileiro ? brasileiro[4] : COM_PONTO.exec(limpo)?.[2]) ?? ''
  if (decimais.length > casas) return NaN
  if (brasileiro) return Number(limpo.replace(/\./g, '').replace(',', '.'))
  return COM_PONTO.test(limpo) ? Number(limpo) : NaN
}

/** Valor em reais: até 2 casas. */
export const lerValor = (texto: string): number => lerNumero(texto)

export const MESES = [
  'Janeiro', 'Fevereiro', 'Março', 'Abril', 'Maio', 'Junho',
  'Julho', 'Agosto', 'Setembro', 'Outubro', 'Novembro', 'Dezembro',
]

export function hojeIso(): string {
  const d = new Date()
  const p = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`
}
