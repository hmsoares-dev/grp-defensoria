import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, type MaybeRefOrGetter, toValue } from 'vue'
import { deleteJson, getJson, postJson, putJson } from '../../api/cliente'

/**
 * Unidades da Defensoria: o cadastro único de Unidades e Regionais. A Regional é cadastrada do mesmo jeito, marcada
 * como Regional. A lista é aberta a todos os módulos, que escolhem Unidades dela.
 */
export type SituacaoUnidade = 'EM_USO' | 'ENCERRADA' | 'FUTURA'

export interface EnderecoUnidade {
  cep: string | null
  logradouro: string | null
  numero: string | null
  complemento: string | null
  bairro: string | null
  municipio: string | null
  uf: string
}

export interface Unidade extends EnderecoUnidade {
  id: number
  codigo: string
  regional: boolean
  nome: string
  sigla: string | null
  tipo: string | null
  tipoNome: string | null
  /** A Regional que vale: a da Unidade ou, quando ela fica dentro de outra, a da superior. */
  regionalId: number | null
  regionalNome: string | null
  superiorId: number | null
  superiorNome: string | null
  /** Endereço numa linha; nulo quando não há nada preenchido. */
  endereco: string | null
  enderecoCompleto: boolean
  observacao: string | null
  situacao: SituacaoUnidade
  /** O fornecedor pode escolher esta Unidade ao enviar a nota. */
  noPortal: boolean
  /** Dia de uma mudança ou de um encerramento já marcados. */
  mudancaMarcada: string | null
}

export interface PeriodoUnidade {
  id: number
  inicio: string
  fim: string | null
  motivo: string
  /** Preenchido quando a Unidade deixou de ser usada. */
  motivoFim: string | null
  nome: string
  sigla: string | null
  tipoNome: string | null
  regionalNome: string | null
  superiorNome: string | null
  endereco: string | null
  observacao: string | null
  criadoPor: string
  criadoEm: string
}

/** Onde a Unidade é usada. Nulo quando a pessoa não tem acesso ao módulo. */
export interface UsosUnidade {
  imoveis: { id: number; nome: string; endereco: string | null; tipo: string; ativo: boolean }[] | null
  responsaveis:
    | {
        contratoId: number
        contrato: string
        objeto: string
        nome: string
        papel: string
        substituto: boolean
        inicio: string | null
        fim: string | null
        vigente: boolean
      }[]
    | null
  verFrota: boolean
  frota: {
    ativa: boolean
    veiculoProprio: boolean
    locacao: boolean
    aplicativo: boolean
    combustivel: boolean
    veiculos: number
  } | null
}

export interface DetalheUnidade {
  unidade: Unidade
  inicio: string
  fim: string | null
  /** Do mais novo para o mais antigo. */
  periodos: PeriodoUnidade[]
  usos: UsosUnidade
  /** Devolvida ao gravar, para avisar se outra pessoa alterou antes. */
  versao: string
}

export interface DadosUnidade extends EnderecoUnidade {
  /** Só vale ao incluir. */
  regional: boolean
  nome: string
  sigla: string | null
  tipo: string | null
  regionalId: number | null
  superiorId: number | null
  observacao: string | null
  noPortal: boolean
  /** Ao incluir ou registrar mudança. */
  inicio: string | null
  motivo: string | null
}

const CHAVE = 'unidades'

export function useUnidades() {
  return useQuery({ queryKey: [CHAVE, 'lista'], queryFn: () => getJson<Unidade[]>('/unidades'), staleTime: 60_000 })
}

export function useUnidade(id: MaybeRefOrGetter<number>) {
  const i = computed(() => toValue(id))
  return useQuery({ queryKey: [CHAVE, 'unidade', i], queryFn: () => getJson<DetalheUnidade>(`/unidades/${i.value}`) })
}

/** O que se faz com uma Unidade. "versao" é a do registro que preencheu a tela. */
export type AcaoUnidade =
  | { tipo: 'incluir'; dados: DadosUnidade }
  | { tipo: 'corrigir' | 'mudar'; id: number; versao: string; dados: DadosUnidade }
  | { tipo: 'encerrar'; id: number; versao: string; aPartirDe: string; motivo: string }
  | { tipo: 'cancelar' | 'excluir'; id: number }
  | { tipo: 'definirRegional'; ids: number[]; regionalId: number }

function executar(a: AcaoUnidade): Promise<{ id: number } | void> {
  switch (a.tipo) {
    case 'incluir':
      return postJson('/unidades', a.dados)
    case 'corrigir':
      return putJson(`/unidades/${a.id}`, a.dados, a.versao)
    case 'mudar':
      return putJson(`/unidades/${a.id}/mudanca`, a.dados, a.versao)
    case 'encerrar':
      return putJson(`/unidades/${a.id}/encerramento`, { aPartirDe: a.aPartirDe, motivo: a.motivo }, a.versao)
    case 'cancelar':
      return postJson(`/unidades/${a.id}/cancelamento-mudanca`, {})
    case 'excluir':
      return deleteJson(`/unidades/${a.id}`)
    case 'definirRegional':
      return postJson('/unidades/regional', { ids: a.ids, regionalId: a.regionalId })
  }
}

export function useMudarUnidade() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: executar,
    onSuccess: (_, a) => {
      if (a.tipo === 'excluir') {
        // a página da Unidade excluída não deve ser relida
        void cliente.invalidateQueries({ queryKey: [CHAVE, 'lista'] })
        return
      }
      // nome, endereço e Regional aparecem também nos Imóveis, na Frota e nos contratos
      void cliente.invalidateQueries()
    },
  })
}

type Escolhidas = number | null | undefined | (number | null | undefined)[]

/** Opções em uso (mais as já escolhidas, mesmo encerradas) para escolher Unidades ou Regionais. */
function opcoes(lista: Unidade[] | undefined, regional: boolean, atuais: Escolhidas) {
  const manter = Array.isArray(atuais) ? atuais : [atuais]
  return (lista ?? [])
    .filter((u) => u.regional === regional && (u.situacao === 'EM_USO' || manter.includes(u.id)))
    .map((u) => ({ value: u.id, label: u.nome }))
}
export const opcoesUnidade = (lista: Unidade[] | undefined, atuais?: Escolhidas) => opcoes(lista, false, atuais)
export const opcoesRegional = (lista: Unidade[] | undefined, atuais?: Escolhidas) => opcoes(lista, true, atuais)

/** Todas as que ficam dentro da Unidade, em qualquer nível. */
export function dentroDe(lista: Unidade[] | undefined, id: number): Unidade[] {
  const filhas = (lista ?? []).filter((u) => u.superiorId === id)
  return filhas.flatMap((u) => [u, ...dentroDe(lista, u.id)])
}

export function unidadeVazia(regional: boolean, hoje: string): DadosUnidade {
  return {
    regional,
    nome: '',
    sigla: null,
    tipo: regional ? null : 'UNIDADE',
    regionalId: null,
    superiorId: null,
    cep: null,
    logradouro: null,
    numero: null,
    complemento: null,
    bairro: null,
    municipio: null,
    uf: 'SP',
    observacao: null,
    noPortal: !regional,
    inicio: hoje,
    motivo: 'Cadastro inicial.',
  }
}

export function dadosDaUnidade(u: Unidade, hoje: string): DadosUnidade {
  const d = unidadeVazia(u.regional, hoje)
  for (const k of Object.keys(d) as (keyof DadosUnidade)[]) {
    if (k in u) (d as unknown as Record<string, unknown>)[k] = u[k as keyof Unidade]
  }
  // a Regional herdada não é da própria Unidade
  if (u.superiorId != null) d.regionalId = null
  d.motivo = ''
  return d
}
