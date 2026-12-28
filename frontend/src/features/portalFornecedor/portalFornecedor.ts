import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { getJson, postJson, putJson } from '../../api/cliente'
import type { Envio } from './comum'

export interface EnvioRecebido {
  envio: Envio
  fornecedor: string
  documento: string
  enviadoPor: string
  analisadoPor: string | null
}

export type SituacaoAcesso = 'CONVIDADO' | 'CONVITE_VENCIDO' | 'COM_SENHA' | 'SEM_ACESSO'
export const SITUACOES_ACESSO: Record<SituacaoAcesso, string> = {
  CONVIDADO: 'Aguardando criar a senha',
  CONVITE_VENCIDO: 'Convite vencido',
  COM_SENHA: 'Em uso',
  SEM_ACESSO: 'Sem acesso',
}
export interface AcessoFornecedor {
  id: number
  fornecedorId: number
  fornecedor: string
  documento: string
  nome: string
  email: string
  situacao: SituacaoAcesso
  conviteExpiraEm: string | null
  ultimoAcessoEm: string | null
}
export interface AcessoConvidado { acesso: AcessoFornecedor; convite: string }

export const linkDoArquivo = (id: number) => `/api/v1/envios-fornecedores/arquivos/${id}`
/** O código vai depois do "#", parte do endereço que o navegador não manda ao servidor. */
export const linkDoConvite = (codigo: string) => `${window.location.origin}/portal/#/ativar/${codigo}`

export function useEnvios() {
  return useQuery({ queryKey: ['envios-fornecedores'], queryFn: () => getJson<EnvioRecebido[]>('/envios-fornecedores') })
}

/** Confere o envio ou, com motivo, devolve ao fornecedor. */
export function useAnalisarEnvio() {
  const cache = useQueryClient()
  return useMutation({
    mutationFn: ({ id, motivo }: { id: number; motivo?: string }) =>
      motivo === undefined
        ? postJson<EnvioRecebido>(`/envios-fornecedores/${id}/conferencia`, {})
        : postJson<EnvioRecebido>(`/envios-fornecedores/${id}/devolucao`, { motivo }),
    onSettled: () => cache.invalidateQueries({ queryKey: ['envios-fornecedores'] }),
  })
}

/** Período em que o contrato pede o documento, em meses de referência ("2026-11"). Sem fim, vale daqui em diante. */
export interface DocumentoPedido {
  id: number
  codigo: string
  nome: string
  inicio: string
  fim: string | null
  incluidoPor: string
  incluidoEm: string
}
export interface ContratoDocumentos {
  id: number
  numero: string
  unidadeGestora: string
  objeto: string
  vigente: boolean
  inicio: string
  fim: string
  fornecedores: string[]
  documentos: DocumentoPedido[]
}

export function useDocumentosContratos() {
  return useQuery({ queryKey: ['documentos-contratos'], queryFn: () => getJson<ContratoDocumentos[]>('/documentos-contratos') })
}

export function useTiposDocumento() {
  return useQuery({ queryKey: ['documentos-contratos', 'tipos'], queryFn: () => getJson<{ codigo: string; nome: string }[]>('/documentos-contratos/tipos') })
}

export function useMudarDocumentosContrato() {
  const cache = useQueryClient()
  const onSettled = () => cache.invalidateQueries({ queryKey: ['documentos-contratos'] })
  return {
    incluir: useMutation({
      mutationFn: (dados: { contratoId: number; tipos: string[]; inicio: string }) => postJson<ContratoDocumentos>('/documentos-contratos', dados),
      onSettled,
    }),
    encerrar: useMutation({
      mutationFn: ({ id, aPartirDe }: { id: number; aPartirDe: string }) => putJson<ContratoDocumentos>(`/documentos-contratos/${id}/fim`, { aPartirDe }, null),
      onSettled,
    }),
  }
}

export function useAcessosFornecedores() {
  return useQuery({ queryKey: ['acessos-fornecedores'], queryFn: () => getJson<AcessoFornecedor[]>('/acessos-fornecedores') })
}

export function useMudarAcesso() {
  const cache = useQueryClient()
  const onSettled = () => cache.invalidateQueries({ queryKey: ['acessos-fornecedores'] })
  return {
    incluir: useMutation({
      mutationFn: (dados: { fornecedorId: number; nome: string; email: string }) => postJson<AcessoConvidado>('/acessos-fornecedores', dados),
      onSettled,
    }),
    convidar: useMutation({ mutationFn: (id: number) => postJson<AcessoConvidado>(`/acessos-fornecedores/${id}/convite`, {}), onSettled }),
    definirAtivo: useMutation({
      mutationFn: ({ id, ativo }: { id: number; ativo: boolean }) => putJson<AcessoFornecedor>(`/acessos-fornecedores/${id}/ativo`, { ativo }, null),
      onSettled,
    }),
  }
}
