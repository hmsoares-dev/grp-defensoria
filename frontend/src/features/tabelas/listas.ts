import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { deleteJson, getJson, postJson } from '../../api/cliente'
import { hojeIso } from '../receita/formato'

/** Listas para escolher que o Administrador mantém, com início e fim de cada item (enum ListaSistema na API). */
export interface PeriodoItem {
  id: number
  descricao: string
  inicio: string
  /** Nulo quando vale daqui em diante. */
  fim: string | null
  motivo: string
  /** Preenchido quando o item deixou de ser usado; vazio quando só mudou de nome. */
  motivoFim: string | null
  registradoPor: string
}

export interface ItemLista {
  codigo: string
  /** Do mais novo para o mais antigo. */
  periodos: PeriodoItem[]
}

export interface ListaSistema {
  codigo: string
  modulo: string
  nome: string
  descricao: string
  /** O código é um número do TCE-SP, que a pessoa informa. */
  numerica: boolean
  itens: ItemLista[]
}

const CHAVE = ['listas-sistema']

export function useListasSistema() {
  return useQuery({
    queryKey: CHAVE,
    queryFn: () => getJson<{ podeAlterar: boolean; listas: ListaSistema[] }>('/listas-sistema'),
  })
}

export type AcaoItem =
  | { tipo: 'incluir'; dados: { codigo: string | null; descricao: string; inicio: string; motivo: string } }
  | { tipo: 'mudar'; codigo: string; dados: { descricao: string; inicio: string; motivo: string } }
  | { tipo: 'encerrar'; codigo: string; dados: { aPartirDe: string; motivo: string } }
  | { tipo: 'cancelar'; codigo: string }

export function useMudarLista() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ lista, acao }: { lista: string; acao: AcaoItem }): Promise<unknown> => {
      const base = `/listas-sistema/${lista}/itens`
      if (acao.tipo === 'incluir') return postJson(base, acao.dados)
      const item = `${base}/${encodeURIComponent(acao.codigo)}`
      if (acao.tipo === 'mudar') return postJson(`${item}/periodos`, acao.dados)
      if (acao.tipo === 'encerrar') return postJson(`${item}/fim`, acao.dados)
      return deleteJson(`${item}/marcada`)
    },
    onSuccess: () => {
      void cliente.invalidateQueries({ queryKey: ['obras', 'dominios'] })
      return cliente.invalidateQueries({ queryKey: CHAVE })
    },
  })
}

type Periodo = { inicio: string; fim: string | null }
export const valeEm = (p: Periodo, data: string) => p.inicio <= data && (!p.fim || p.fim >= data)

/** Tipos de documento do ateste e do pagamento. */
export function useTiposDocumento() {
  const consulta = useListasSistema()
  const itens = () => consulta.data.value?.listas?.find((l) => l.codigo === 'DOCUMENTO_PAGAMENTO')?.itens ?? []
  /** O nome que valia na data do documento; sem ela, o último. */
  function nome(tipo: string, data?: string | null): string {
    const periodos = itens().find((i) => i.codigo === tipo)?.periodos ?? []
    const p = (data && periodos.find((x) => valeEm(x, data))) || periodos.find((x) => x.inicio <= hojeIso())
    return p?.descricao ?? tipo
  }
  /** Os que estão em uso hoje ou na emissão, mais o que o registro já tem. */
  function opcoes(atual: string | null, emissao?: string | null) {
    const hoje = hojeIso()
    return itens()
      .filter((i) => i.codigo === atual || i.periodos.some((p) => valeEm(p, hoje) || (emissao && valeEm(p, emissao))))
      .map((i) => ({ value: i.codigo, label: nome(i.codigo, emissao) }))
  }
  return { nome, opcoes }
}
