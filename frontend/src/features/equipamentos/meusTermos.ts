import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { ErroApi, getJson, postJson } from '../../api/cliente'
import type { EnvioTermo } from './equipamentos'

/** Termo que a pessoa recebeu para assinar. Não depende de perfil: cada um só recebe os próprios. */
export interface MeuTermo extends Omit<EnvioTermo, 'identidadeConfirmada'> {
  /** "telefone celular Galaxy A55, IMEI 35..." */
  equipamento: string
  texto: string
}

const CHAVE = ['meus-termos']

export function useMeusTermos() {
  return useQuery({
    queryKey: CHAVE,
    queryFn: () => getJson<{ semLogin: boolean; termos: MeuTermo[] }>('/meus-termos'),
    staleTime: 60_000,
  })
}

export function useResponderTermo() {
  const cliente = useQueryClient()
  const m = useMutation({
    mutationFn: ({ id, acao, dados }: { id: number; acao: 'assinatura' | 'recusa'; dados: unknown }) => postJson<MeuTermo>(`/meus-termos/${id}/${acao}`, dados),
    onSuccess: () => {
      void cliente.invalidateQueries({ queryKey: ['equipamentos'] })
      return cliente.invalidateQueries({ queryKey: CHAVE })
    },
  })
  /** Devolve a mensagem de erro, ou null. */
  async function responder(id: number, acao: 'assinatura' | 'recusa', dados: unknown): Promise<string | null> {
    try {
      await m.mutateAsync({ id, acao, dados })
      return null
    } catch (e) {
      return e instanceof ErroApi ? e.message : 'Não foi possível gravar.'
    }
  }
  return { responder, respondendo: m.isPending }
}
