import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, type MaybeRefOrGetter, toValue } from 'vue'
import { getJson, postJson, putJson } from '../../api/cliente'
import type { SITUACOES } from './comum'

export type SituacaoEnvio = keyof typeof SITUACOES

export interface EnvioRecebido {
  envio: {
    id: number
    protocolo: string
    numeroNota: string
    dataEmissao: string
    valorTotal: number
    mesReferencia: string
    unidade: string
    situacao: SituacaoEnvio
    enviadoEm: string
    analisadoEm: string | null
    motivoDevolucao: string | null
    arquivos: { id: number; certidao: string | null; nome: string; tamanho: number }[]
  }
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

export function useEnvios(situacao: MaybeRefOrGetter<SituacaoEnvio | null>) {
  return useQuery({
    queryKey: computed(() => ['envios-fornecedores', toValue(situacao)]),
    queryFn: () => getJson<EnvioRecebido[]>(`/envios-fornecedores${toValue(situacao) ? `?situacao=${toValue(situacao)}` : ''}`),
  })
}

/** Confere a nota ou, com motivo, devolve ao fornecedor. */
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
