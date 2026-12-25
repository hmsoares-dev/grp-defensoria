import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { deleteJson, getJson, postJson } from '../../api/cliente'

/** Regras que o Administrador muda sem alterar o código, com vigência e histórico (enum RegraSistema na API). */
export interface OpcaoRegra {
  valor: string
  nome: string
  explicacao: string
}

export interface VigenciaRegra {
  id: number
  valor: string
  inicio: string
  /** Nulo na que vale daqui em diante. */
  fim: string | null
  motivo: string
  registradoPor: string
  registradoEm: string
}

export interface RegraSistema {
  codigo: string
  modulo: string
  nome: string
  descricao: string
  opcoes: OpcaoRegra[]
  /** Da mais nova para a mais antiga. */
  vigencias: VigenciaRegra[]
}

const CHAVE = ['regras-sistema']

export function useRegrasSistema() {
  return useQuery({
    queryKey: CHAVE,
    queryFn: () => getJson<{ podeAlterar: boolean; regras: RegraSistema[] }>('/regras-sistema'),
  })
}

export function useMudarRegra() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ codigo, dados }: { codigo: string; dados: { valor: string; inicio: string; motivo: string } }) =>
      postJson<VigenciaRegra>(`/regras-sistema/${codigo}/vigencias`, dados),
    onSuccess: () => cliente.invalidateQueries({ queryKey: CHAVE }),
  })
}

export function useCancelarMudanca() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (codigo: string) => deleteJson(`/regras-sistema/${codigo}/vigencias/marcada`),
    onSuccess: () => cliente.invalidateQueries({ queryKey: CHAVE }),
  })
}

export function opcaoDe(regra: RegraSistema, valor: string | undefined): OpcaoRegra {
  return regra.opcoes.find((o) => o.valor === valor) ?? regra.opcoes[0]
}

/** A vigência que vale na data (aaaa-mm-dd). */
export function vigenteEm(regra: RegraSistema, data: string): VigenciaRegra | undefined {
  return regra.vigencias.find((v) => v.inicio <= data)
}
