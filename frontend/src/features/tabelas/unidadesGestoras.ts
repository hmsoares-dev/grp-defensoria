import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { getJson, postJson, putJson } from '../../api/cliente'

/** Unidade Gestora como aparece no cadastro do módulo Tabelas. */
export interface UnidadeGestoraCadastro {
  id: number
  codigo: string
  nome: string
  sigla: string | null
  cnpj: string | null
  ativa: boolean
  usaReceita: boolean
  usaOrcamento: boolean
  usaContratos: boolean
  /** Códigos do Audesp (TCE-SP), usados nos arquivos de envio de obras e contratos. */
  audespMunicipio: number | null
  audespEntidade: number | null
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export interface DadosUnidadeGestora {
  codigo: string
  nome: string
  sigla: string
  cnpj: string
  ativa: boolean
  usaReceita: boolean
  usaOrcamento: boolean
  usaContratos: boolean
  audespMunicipio: number | null
  audespEntidade: number | null
}

const CHAVE = ['tabelas', 'unidades-gestoras']

export function useCadastroUnidadesGestoras() {
  return useQuery({ queryKey: CHAVE, queryFn: () => getJson<UnidadeGestoraCadastro[]>('/tabelas/unidades-gestoras') })
}

/** Inclui (sem id) ou altera (com id). Depois atualiza também as listas de UG das outras telas. */
export function useSalvarUnidadeGestora() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ id, versao, dados }: { id: number | null; dados: DadosUnidadeGestora; versao: string | null }) => {
      const { codigo, ...resto } = dados
      return id == null
        ? postJson<UnidadeGestoraCadastro>('/tabelas/unidades-gestoras', { codigo, ...resto })
        : putJson<UnidadeGestoraCadastro>(`/tabelas/unidades-gestoras/${id}`, resto, versao)
    },
    onSuccess: () => {
      cliente.invalidateQueries({ queryKey: CHAVE })
      cliente.invalidateQueries({ queryKey: ['unidades-gestoras'] })
    },
  })
}

/** 12345678000190 -> 12.345.678/0001-90 */
export function formatarCnpj(cnpj: string | null): string {
  if (!cnpj || cnpj.length !== 14) return cnpj ?? ''
  return cnpj.replace(/^(\d{2})(\d{3})(\d{3})(\d{4})(\d{2})$/, '$1.$2.$3/$4-$5')
}

/** Módulos em que a UG pode ser escolhida, para mostrar na lista. */
export function modulosDaUnidade(u: UnidadeGestoraCadastro): string {
  const m = [u.usaReceita && 'Receita', u.usaOrcamento && 'Orçamento', u.usaContratos && 'Contratos'].filter(Boolean)
  return m.length ? m.join(', ') : 'Nenhum'
}
