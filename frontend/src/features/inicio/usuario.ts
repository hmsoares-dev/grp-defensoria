import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, type MaybeRefOrGetter, toValue } from 'vue'
import { getJson, putJson } from '../../api/cliente'
import type { NomeLetra } from '../../tema/letras'
import type { CoresTema, NomeTema } from '../../tema/temas'
import type { ChaveModulo } from './modulos'

export interface TelaInicial {
  /** false enquanto o usuário não salvou nenhuma personalização (vale o padrão). */
  personalizada: boolean
  cartoes: string[]
  atalhos: string[]
}

export interface Aparencia {
  /** O tema que vale para o usuário. */
  tema: NomeTema
  /** Temas que ele pode escolher, com as cores em vigor. */
  temas: { codigo: NomeTema; nome: string; cores: Partial<CoresTema> }[]
  /** Tipo de fonte das telas, igual para todos: o Administrador muda em Tabelas. */
  letra?: NomeLetra
}

/** Níveis de acesso de um perfil em cada módulo ou tarefa (módulo Perfis de acesso). */
export type Nivel = 'CONSULTA' | 'EDICAO' | 'COMPLETO'

export interface UsuarioAtual {
  login: string
  /** Nomes dos perfis do usuário. */
  perfis: string[]
  modulos: { chave: ChaveModulo; nome: string }[]
  /** Nível em cada módulo ou tarefa (ex.: "contratos", "receita.exclusao"); sem chave = sem acesso. */
  acessos: Record<string, Nivel>
  /** Administrador Geral: pode liberar, com justificativa, regras que travam os outros perfis. */
  administradorGeral?: boolean
  /** Nome do perfil que o Administrador está simulando (só no computador local); null no uso normal. */
  simulacao: string | null
  /** Se dá para simular perfis (só no computador local, sem login). */
  simulacaoDisponivel?: boolean
  telaInicial: TelaInicial
  aparencia?: Aparencia
}

export const CHAVE_USUARIO = ['usuario-atual']

export function useUsuarioAtual() {
  return useQuery({ queryKey: CHAVE_USUARIO, queryFn: () => getJson<UsuarioAtual>('/usuario-atual'), staleTime: 60_000 })
}

const ORDEM: Record<Nivel, number> = { CONSULTA: 1, EDICAO: 2, COMPLETO: 3 }

/** Se o usuário tem pelo menos o nível exigido no módulo ou tarefa. */
export function temNivel(usuario: UsuarioAtual | undefined, area: string, exigido: Nivel): boolean {
  const nivel = usuario?.acessos?.[area]
  return !!nivel && ORDEM[nivel] >= ORDEM[exigido]
}

/**
 * O que o usuário pode fazer num módulo ou tarefa: consultar, incluir e alterar (editar) ou tudo (completo,
 * que também exclui e aprova). A API confere de novo: isto só esconde o que o perfil não pode usar.
 */
export function useAcesso(area: MaybeRefOrGetter<string>) {
  const usuario = useUsuarioAtual()
  const nivel = (exigido: Nivel) => computed(() => temNivel(usuario.data.value, toValue(area), exigido))
  return { consultar: nivel('CONSULTA'), editar: nivel('EDICAO'), completo: nivel('COMPLETO') }
}

/** Se a pessoa é Administrador Geral: a tela mostra também o que as regras travam para os outros, e a API pede a justificativa. */
export function useAdministradorGeral() {
  const usuario = useUsuarioAtual()
  return computed(() => usuario.data.value?.administradorGeral === true)
}

/** Módulo dono de um endereço da API usado por telas compartilhadas (anexos, execução financeira). */
export function moduloDaBase(base: string): 'contratos' | 'atas' | 'despesas' {
  if (base.startsWith('/atas')) return 'atas'
  if (base.startsWith('/despesas-sem-contrato')) return 'despesas'
  return 'contratos'
}

export function useSalvarTelaInicial() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (tela: { cartoes: string[]; atalhos: string[] }) => putJson<UsuarioAtual>('/usuario-atual/tela-inicial', tela, null),
    onSuccess: (usuario) => cliente.setQueryData(CHAVE_USUARIO, usuario),
  })
}

/** Troca o tema das telas. A tela muda na hora; se a gravação falhar, volta ao anterior. */
export function useEscolherTema() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (tema: NomeTema) => putJson<UsuarioAtual>('/usuario-atual/tema', { tema }, null),
    onMutate: async (tema) => {
      await cliente.cancelQueries({ queryKey: CHAVE_USUARIO })
      const antes = cliente.getQueryData<UsuarioAtual>(CHAVE_USUARIO)
      if (antes?.aparencia) {
        cliente.setQueryData<UsuarioAtual>(CHAVE_USUARIO, { ...antes, aparencia: { ...antes.aparencia, tema } })
      }
      return { antes }
    },
    onError: (_erro, _tema, contexto) => cliente.setQueryData(CHAVE_USUARIO, contexto?.antes),
    onSuccess: (usuario) => cliente.setQueryData(CHAVE_USUARIO, usuario),
  })
}
