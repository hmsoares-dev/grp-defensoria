import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { type MaybeRefOrGetter, toValue } from 'vue'
import { deleteJson, getJson, postForm, postJson } from '../../api/cliente'
import type { TipoClassificacaoDespesa } from './orcamento'

// ---------- Arquivos da LOA ----------

export interface ArquivoLoa {
  id: number
  titulo: string
  nomeArquivo: string
  tipoConteudo: string
  tamanho: number
  criadoEm: string
  criadoPor: string
}

/** O PDF da LOA do Estado tem uns 16 MB; o servidor aceita até 60 MB. */
export const TAMANHO_MAXIMO_ARQUIVO_LOA = 60 * 1024 * 1024

export function urlArquivoLoa(id: number) {
  return `/api/v1/arquivos-loa/${id}/conteudo`
}

export function useArquivosLoa(exercicio: MaybeRefOrGetter<number>) {
  return useQuery({
    queryKey: ['loas', exercicio, 'arquivos'],
    queryFn: () => getJson<ArquivoLoa[]>(`/loas/${toValue(exercicio)}/arquivos`),
  })
}

export function useGuardarArquivoLoa() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ exercicio, titulo, arquivo }: { exercicio: number; titulo: string; arquivo: File }) => {
      const corpo = new FormData()
      corpo.append('titulo', titulo)
      corpo.append('arquivo', arquivo)
      return postForm<ArquivoLoa>(`/loas/${exercicio}/arquivos`, corpo)
    },
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['loas'] }),
  })
}

export function useExcluirArquivoLoa() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => deleteJson(`/arquivos-loa/${id}`),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['loas'] }),
  })
}

// ---------- Importação pelo PDF ----------

export interface ClassificacaoLida {
  tipo: TipoClassificacaoDespesa
  codigo: string
  descricaoLei: string
  existente: boolean
  descricaoAtual: string | null
}

export interface FonteLida {
  codigoLoa: string
  descricaoLoa: string
  fonteSugeridaId: number | null
}

export interface LinhaLida {
  funcao: string
  subfuncao: string
  programa: string
  acao: string
  natureza: string
  grupo: string
  fonteCodigoLoa: string
  valor: number
}

export interface PreviaImportacao {
  exercicio: number | null
  numeroLei: string | null
  dataLei: string | null
  unidadeCodigo: string
  unidadeNome: string | null
  totalUnidade: number | null
  totalLido: number
  unidadeGestoraSugeridaId: number | null
  loaExistente: { situacao: 'EM_ELABORACAO' | 'PUBLICADA'; quantidadeDotacoes: number } | null
  classificacoes: ClassificacaoLida[]
  fontes: FonteLida[]
  linhas: LinhaLida[]
  avisos: string[]
}

export interface Importacao {
  exercicio: number
  numeroLei: string | null
  dataLei: string | null
  unidadeGestoraId: number
  classificacoes: { tipo: TipoClassificacaoDespesa; codigo: string; descricao: string }[]
  fontes: { codigoLoa: string; fonteId: number | null; descricao: string | null }[]
  linhas: Omit<LinhaLida, 'grupo'>[]
}

export interface ResultadoImportacao {
  exercicio: number
  loaCriada: boolean
  dotacoesCriadas: number
  dotacoesAtualizadas: number
  classificacoesCriadas: number
  classificacoesAtualizadas: number
  fontesCriadas: number
  total: number
}

export function useLerLoa() {
  return useMutation({
    mutationFn: ({ arquivo, unidadeOrcamentaria }: { arquivo: File; unidadeOrcamentaria: string }) => {
      const corpo = new FormData()
      corpo.append('arquivo', arquivo)
      corpo.append('unidadeOrcamentaria', unidadeOrcamentaria)
      return postForm<PreviaImportacao>('/importacao-loa/leitura', corpo)
    },
  })
}

export function useGravarImportacao() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (imp: Importacao) => postJson<ResultadoImportacao>('/importacao-loa', imp),
    onSuccess: () => {
      cliente.invalidateQueries({ queryKey: ['loas'] })
      cliente.invalidateQueries({ queryKey: ['classificacoes-despesa'] })
      cliente.invalidateQueries({ queryKey: ['/fontes-recurso'] })
    },
  })
}

// ---------- POS e PLOA: arquivos e importação (PDF; na POS também planilha Excel) ----------

export type EtapaArquivo = 'pos' | 'ploa'

export function urlArquivoProposta(id: number) {
  return `/api/v1/arquivos-propostas/${id}/conteudo`
}

export const URL_MODELO_PLANILHA_POS = '/api/v1/importacao-propostas/modelo-planilha'

export function useArquivosProposta(exercicio: MaybeRefOrGetter<number | null>, etapa: MaybeRefOrGetter<EtapaArquivo>) {
  return useQuery({
    queryKey: ['propostas-arquivos', exercicio, etapa],
    queryFn: () => getJson<ArquivoLoa[]>(`/propostas-orcamentarias/${toValue(exercicio)}/${toValue(etapa)}/arquivos`),
    enabled: () => !!toValue(exercicio),
  })
}

export function useGuardarArquivoProposta() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ exercicio, etapa, titulo, arquivo }: { exercicio: number; etapa: EtapaArquivo; titulo: string; arquivo: File }) => {
      const corpo = new FormData()
      corpo.append('titulo', titulo)
      corpo.append('arquivo', arquivo)
      return postForm<ArquivoLoa>(`/propostas-orcamentarias/${exercicio}/${etapa}/arquivos`, corpo)
    },
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['propostas-arquivos'] }),
  })
}

export function useExcluirArquivoProposta() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => deleteJson(`/arquivos-propostas/${id}`),
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['propostas-arquivos'] }),
  })
}

export interface LinhaLidaProposta {
  linhaPlanilha: number | null
  ugCodigo: string | null
  unidadeGestoraId: number | null
  funcao: string
  subfuncao: string
  programa: string
  acao: string
  natureza: string
  fonteCodigo: string
  valor: number
}

export interface PreviaProposta {
  etapa: 'POS' | 'PLOA'
  origem: 'PDF' | 'PLANILHA'
  exercicio: number | null
  unidadeCodigo: string | null
  unidadeNome: string | null
  totalUnidade: number | null
  totalLido: number
  unidadeGestoraSugeridaId: number | null
  classificacoes: ClassificacaoLida[]
  fontes: FonteLida[]
  linhas: LinhaLidaProposta[]
  avisos: string[]
}

export interface ImportacaoProposta {
  exercicio: number
  unidadeGestoraId: number
  substituir: boolean
  classificacoes: { tipo: TipoClassificacaoDespesa; codigo: string; descricao: string }[]
  fontes: { codigoLoa: string; fonteId: number | null; descricao: string | null }[]
  linhas: Omit<LinhaLidaProposta, 'linhaPlanilha' | 'ugCodigo'>[]
}

export interface ResultadoImportacaoProposta {
  exercicio: number
  etapa: 'POS' | 'PLOA'
  dotacoesGravadas: number
  valoresApagados: number
  classificacoesCriadas: number
  classificacoesAtualizadas: number
  fontesCriadas: number
  total: number
}

export function useLerProposta() {
  return useMutation({
    mutationFn: ({ etapa, arquivo, unidadeOrcamentaria }: { etapa: EtapaArquivo; arquivo: File; unidadeOrcamentaria: string }) => {
      const corpo = new FormData()
      corpo.append('arquivo', arquivo)
      corpo.append('unidadeOrcamentaria', unidadeOrcamentaria)
      return postForm<PreviaProposta>(`/importacao-propostas/${etapa}/leitura`, corpo)
    },
  })
}

export function useGravarImportacaoProposta() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ etapa, importacao }: { etapa: EtapaArquivo; importacao: ImportacaoProposta }) =>
      postJson<ResultadoImportacaoProposta>(`/importacao-propostas/${etapa}`, importacao),
    onSuccess: () => {
      cliente.invalidateQueries({ queryKey: ['propostas-orcamentarias'] })
      cliente.invalidateQueries({ queryKey: ['classificacoes-despesa'] })
      cliente.invalidateQueries({ queryKey: ['/fontes-recurso'] })
    },
  })
}
