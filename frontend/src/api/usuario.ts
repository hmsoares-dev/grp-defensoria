import { useQuery } from '@tanstack/vue-query'
import { computed } from 'vue'
import { getJson } from './cliente'

export type Perfil = 'CONSULTA' | 'OPERADOR' | 'GESTOR' | 'ADMINISTRADOR'

export interface Usuario {
  login: string
  perfis: Perfil[]
}

/** Usuário logado e seus perfis. A API confere as permissões de novo: isto só esconde o que o perfil não pode usar. */
export function useUsuario() {
  const consulta = useQuery({
    queryKey: ['usuario-atual'],
    queryFn: () => getJson<Usuario>('/usuario-atual'),
    staleTime: 5 * 60_000,
  })
  const ehAdministrador = computed(() => consulta.data.value?.perfis.includes('ADMINISTRADOR') ?? false)
  return { ...consulta, ehAdministrador }
}
