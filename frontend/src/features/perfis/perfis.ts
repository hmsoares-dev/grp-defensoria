import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { deleteJson, getJson, postJson, putJson } from '../../api/cliente'
import type { Nivel } from '../inicio/usuario'

/** Módulo ou tarefa do GRP a que um perfil pode ter acesso. Tarefa tem "modulo" preenchido. */
export interface Area {
  chave: string
  nome: string
  descricao: string
  modulo: string | null
}

export interface Catalogo {
  areas: Area[]
  niveis: { codigo: Nivel; nome: string }[]
}

export interface Perfil {
  id: number
  nome: string
  descricao: string | null
  codigo: string | null
  /** Administrador: acesso completo a tudo; não pode ser alterado nem excluído. */
  acessoTotal: boolean
  /** Administrador Geral: acesso total e liberação de regras; só outro Administrador Geral dá ou tira este perfil. */
  administradorGeral?: boolean
  acessos: Record<string, Nivel>
  /** Quantos usuários têm este perfil. */
  usuarios: number
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export interface DadosPerfil {
  nome: string
  descricao: string
  codigo: string
  acessos: Record<string, Nivel>
}

export interface Usuario {
  id: number
  login: string
  nome: string
  ativo: boolean
  perfis: { id: number; nome: string }[]
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export interface DadosUsuario {
  login: string
  nome: string
  ativo: boolean
  perfis: number[]
}

/** Os três níveis, na ordem, com os nomes pedidos pela Defensoria. */
export const NIVEIS: { codigo: Nivel; nome: string }[] = [
  { codigo: 'CONSULTA', nome: 'Apenas consulta' },
  { codigo: 'EDICAO', nome: 'Consulta, inclusão e alteração' },
  { codigo: 'COMPLETO', nome: 'Acesso completo' },
]

export const NOME_NIVEL: Record<Nivel, string> = { CONSULTA: 'Apenas consulta', EDICAO: 'Consulta, inclusão e alteração', COMPLETO: 'Acesso completo' }

export function useCatalogoAcesso() {
  return useQuery({ queryKey: ['acesso-areas'], queryFn: () => getJson<Catalogo>('/acesso/areas'), staleTime: Infinity })
}

export function usePerfis() {
  return useQuery({ queryKey: ['perfis'], queryFn: () => getJson<Perfil[]>('/perfis') })
}

export function useUsuarios() {
  return useQuery({ queryKey: ['usuarios'], queryFn: () => getJson<Usuario[]>('/usuarios') })
}

function useAtualizar() {
  const cliente = useQueryClient()
  return () => {
    cliente.invalidateQueries({ queryKey: ['perfis'] })
    cliente.invalidateQueries({ queryKey: ['usuarios'] })
    cliente.invalidateQueries({ queryKey: ['usuario-atual'] })
  }
}

export function useSalvarPerfil() {
  const atualizar = useAtualizar()
  return useMutation({
    mutationFn: ({ id, versao, dados }: { id: number | null; dados: DadosPerfil; versao: string | null }) =>
      id == null ? postJson<Perfil>('/perfis', dados) : putJson<Perfil>(`/perfis/${id}`, dados, versao),
    onSuccess: atualizar,
  })
}

export function useExcluirPerfil() {
  const atualizar = useAtualizar()
  return useMutation({ mutationFn: (id: number) => deleteJson(`/perfis/${id}`), onSuccess: atualizar })
}

export function useSalvarUsuario() {
  const atualizar = useAtualizar()
  return useMutation({
    mutationFn: ({ id, versao, dados }: { id: number | null; dados: DadosUsuario; versao: string | null }) =>
      id == null
        ? postJson<Usuario>('/usuarios', dados)
        : putJson<Usuario>(`/usuarios/${id}`, { nome: dados.nome, ativo: dados.ativo, perfis: dados.perfis }, versao),
    onSuccess: atualizar,
  })
}

export function useExcluirUsuario() {
  const atualizar = useAtualizar()
  return useMutation({ mutationFn: (id: number) => deleteJson(`/usuarios/${id}`), onSuccess: atualizar })
}
