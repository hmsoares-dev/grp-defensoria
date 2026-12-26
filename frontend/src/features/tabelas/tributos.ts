import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { getJson, postJson } from '../../api/cliente'

/** Imposto ou contribuição que pode ser retido no pagamento ao fornecedor. O valor é lançado em cada pagamento. */
export interface VigenciaTributo {
  id: number
  inicio: string
  /** Nulo quando vale daqui em diante. */
  fim: string | null
  motivo: string
  registradoPor: string
}

export interface TributoRetencao {
  id: number
  nome: string
  descricao: string | null
  /** Da mais nova para a mais antiga. */
  vigencias: VigenciaTributo[]
}

const CHAVE = ['tributos-retencao']

export function useTributosRetencao() {
  return useQuery({
    queryKey: CHAVE,
    queryFn: () => getJson<{ podeAlterar: boolean; tributos: TributoRetencao[] }>('/tributos-retencao'),
  })
}

export interface DadosVigencia {
  inicio: string
  motivo: string
}

/** Sem id: inclui o imposto. Com id: volta a ser usado depois de encerrado. */
export function useSalvarTributo() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ id, nome, descricao, vigencia }: { id: number | null; nome: string; descricao: string | null; vigencia: DadosVigencia }) =>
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

/** Período de uso que inclui a data (aaaa-mm-dd). */
export function vigenciaEm(t: TributoRetencao, data: string): VigenciaTributo | undefined {
  return t.vigencias.find((v) => v.inicio <= data && (!v.fim || v.fim >= data))
}
