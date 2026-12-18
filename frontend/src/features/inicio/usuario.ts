import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed } from 'vue'
import { getJson, putJson } from '../../api/cliente'
import type { ChaveModulo } from './modulos'

export interface TelaInicial {
  /** false enquanto o usuário não salvou nenhuma personalização (vale o padrão). */
  personalizada: boolean
  cartoes: string[]
  atalhos: string[]
}

export interface UsuarioAtual {
  login: string
  perfis: string[]
  modulos: { chave: ChaveModulo; nome: string }[]
  telaInicial: TelaInicial
}

const CHAVE = ['usuario-atual']

export function useUsuarioAtual() {
  return useQuery({ queryKey: CHAVE, queryFn: () => getJson<UsuarioAtual>('/usuario-atual'), staleTime: 60_000 })
}

/** Se o usuário tem o perfil Administrador. A API confere de novo: isto só esconde o que o perfil não pode usar. */
export function useEhAdministrador() {
  const usuario = useUsuarioAtual()
  return computed(() => usuario.data.value?.perfis.includes('ADMINISTRADOR') ?? false)
}

export function useSalvarTelaInicial() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (tela: { cartoes: string[]; atalhos: string[] }) => putJson<UsuarioAtual>('/usuario-atual/tela-inicial', tela),
    onSuccess: (usuario) => cliente.setQueryData(CHAVE, usuario),
  })
}

export const NOMES_PERFIS: Record<string, string> = {
  CONSULTA: 'Consulta',
  OPERADOR: 'Operador',
  GESTOR: 'Gestor',
  ADMINISTRADOR: 'Administrador',
}
