import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { getJson, postJson } from '../../api/cliente'

export interface Ref {
  id: number
  codigo: string
  descricao: string
}

export interface UnidadeGestora {
  id: number
  codigo: string
  nome: string
}

export type TipoDocumento = 'GUIA' | 'DEPOSITO' | 'TED' | 'PIX' | 'GARE' | 'OUTRO'
export type Situacao = 'REGISTRADA' | 'CONFERIDA' | 'ESTORNADA'

export const TIPOS_DOCUMENTO: Record<TipoDocumento, string> = {
  DEPOSITO: 'Depósito',
  TED: 'TED',
  PIX: 'PIX',
  GUIA: 'Guia',
  GARE: 'GARE',
  OUTRO: 'Outro',
}

export const SITUACOES: Record<Situacao, string> = {
  REGISTRADA: 'Registrada',
  CONFERIDA: 'Conferida',
  ESTORNADA: 'Estornada',
}

export interface Arrecadacao {
  id: number
  unidadeGestora: Ref
  exercicio: number
  competencia: number
  dataCredito: string
  natureza: Ref
  fonte: Ref
  valor: number
  tipoDocumento: TipoDocumento
  numeroDocumento: string | null
  historico: string | null
  origem: string
  situacao: Situacao
  estornadoEm: string | null
  estornadoPor: string | null
  motivoEstorno: string | null
  criadoEm: string
  criadoPor: string
}

export interface Pagina {
  itens: Arrecadacao[]
  total: number
  pagina: number
  tamanho: number
  totalValor: number
}

export interface Filtro {
  unidadeGestoraId?: string
  inicio?: string
  fim?: string
  naturezaId?: string
  fonteId?: string
  situacao?: string
  pagina: number
}

export interface NovaArrecadacao {
  unidadeGestoraId: number
  dataCredito: string
  competencia: number
  naturezaId: number
  fonteId: number
  valor: number
  tipoDocumento: TipoDocumento
  numeroDocumento: string
  historico: string
}

export function useUnidadesGestoras() {
  return useQuery({ queryKey: ['unidades-gestoras'], queryFn: () => getJson<UnidadeGestora[]>('/unidades-gestoras') })
}

export function useNaturezas() {
  return useQuery({ queryKey: ['/naturezas-receita'], queryFn: () => getJson<Ref[]>('/naturezas-receita') })
}

export function useFontes() {
  return useQuery({ queryKey: ['/fontes-recurso'], queryFn: () => getJson<Ref[]>('/fontes-recurso') })
}

export function usePesquisaArrecadacoes(filtro: Filtro) {
  const params = new URLSearchParams()
  Object.entries(filtro).forEach(([chave, valor]) => {
    if (valor !== undefined && valor !== '') params.set(chave, String(valor))
  })
  params.set('tamanho', '20')
  return useQuery({
    queryKey: ['arrecadacoes', params.toString()],
    queryFn: () => getJson<Pagina>(`/arrecadacoes?${params}`),
  })
}

export function useRegistrarArrecadacao() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (nova: NovaArrecadacao) => postJson<Arrecadacao>('/arrecadacoes', nova),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['arrecadacoes'] }),
  })
}

export function useEstornarArrecadacao() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ id, motivo }: { id: number; motivo: string }) =>
      postJson<Arrecadacao>(`/arrecadacoes/${id}/estorno`, { motivo }),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['arrecadacoes'] }),
  })
}
