import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed } from 'vue'
import { getJson, postJson } from '../../api/cliente'
import { useAcesso } from '../inicio/usuario'

/** Cópia de segurança do banco. Horário, pastas e prazos ficam em Regras do sistema. */
export interface Copia {
  id: number | null
  iniciadaEm: string
  terminadaEm: string
  automatica: boolean
  solicitadaPor: string
  arquivo: string | null
  tamanho: number | null
  /** Por que falhou; nulo quando a cópia está boa. */
  erro: string | null
  segundoArquivo: string | null
  /** A principal foi feita, mas a da segunda pasta não. */
  erroSegunda: string | null
  /** Apagada pelo GRP depois do prazo de guarda. */
  apagadaEm: string | null
  /** Se o arquivo continua na pasta. */
  disponivel: boolean
}

export interface SituacaoCopias {
  /** Falso quando a cópia não é feita pelo GRP neste servidor. */
  ativa: boolean
  automatica: boolean
  horario: number
  pasta: string
  segundaPasta: string | null
  avisos: string[]
  copias: Copia[]
}

const CHAVE = ['copias-seguranca']

export function useCopias() {
  return useQuery({ queryKey: [...CHAVE, 'lista'], queryFn: () => getJson<SituacaoCopias>('/copias-seguranca') })
}

export function useFazerCopia() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: () => postJson<Copia>('/copias-seguranca', {}),
    onSettled: () => cliente.invalidateQueries({ queryKey: CHAVE }),
  })
}

/** O que há de errado com a cópia, para avisar em todas as telas; só consulta para quem tem acesso completo a Tabelas. */
export function useAvisosCopia() {
  const administra = useAcesso('tabelas').completo
  const consulta = useQuery({
    queryKey: [...CHAVE, 'avisos'],
    queryFn: () => getJson<{ avisos: string[] }>('/copias-seguranca/avisos'),
    enabled: administra,
    refetchInterval: 5 * 60_000,
  })
  return computed(() => (administra.value ? (consulta.data.value?.avisos ?? []) : []))
}

export function tamanhoLegivel(bytes: number | null): string {
  return bytes == null ? '—' : `${(bytes / 1024 / 1024).toLocaleString('pt-BR', { maximumFractionDigits: 1 })} MB`
}
