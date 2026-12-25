import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { getJson, postJson } from '../../api/cliente'

/** Imposto ou contribuição retido no pagamento ao fornecedor, com a alíquota de cada período. */
export interface AliquotaTributo {
  id: number
  aliquota: number
  inicio: string
  /** Nulo na que vale daqui em diante. */
  fim: string | null
  motivo: string
  registradoPor: string
}

export interface TributoRetencao {
  id: number
  nome: string
  descricao: string | null
  /** Da mais nova para a mais antiga. */
  vigencias: AliquotaTributo[]
}

const CHAVE = ['tributos-retencao']

export function useTributosRetencao() {
  return useQuery({
    queryKey: CHAVE,
    queryFn: () => getJson<{ podeAlterar: boolean; tributos: TributoRetencao[] }>('/tributos-retencao'),
  })
}

export interface DadosAliquota {
  aliquota: number
  inicio: string
  motivo: string
}

/** Sem id: inclui o imposto. Com id: nova alíquota do imposto. */
export function useSalvarTributo() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ id, nome, descricao, vigencia }: { id: number | null; nome: string; descricao: string | null; vigencia: DadosAliquota }) =>
      id
        ? postJson<TributoRetencao>(`/tributos-retencao/${id}/vigencias`, vigencia)
        : postJson<TributoRetencao>('/tributos-retencao', { nome, descricao, vigencia }),
    onSuccess: () => cliente.invalidateQueries({ queryKey: CHAVE }),
  })
}

export function useEncerrarTributo() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ id, aPartirDe }: { id: number; aPartirDe: string }) => postJson(`/tributos-retencao/${id}/fim`, { aPartirDe }),
    onSuccess: () => cliente.invalidateQueries({ queryKey: CHAVE }),
  })
}

/** Alíquota em uso na data (aaaa-mm-dd). */
export function aliquotaEm(t: TributoRetencao, data: string): AliquotaTributo | undefined {
  return t.vigencias.find((v) => v.inicio <= data && (!v.fim || v.fim >= data))
}

/** Lê "4,8" ou "0,6500" (até 4 casas); NaN se inválido ou fora de 0 a 100. */
export function lerAliquota(texto: string): number {
  const t = texto.trim().replace('%', '').replace(',', '.')
  const n = /^\d{1,3}(\.\d{1,4})?$/.test(t) ? Number(t) : NaN
  return n <= 100 ? n : NaN
}

export function formatarAliquota(v: number): string {
  return v.toLocaleString('pt-BR', { maximumFractionDigits: 4 })
}
