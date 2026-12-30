import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, type MaybeRefOrGetter, toValue } from 'vue'
import { deleteJson, getJson, postJson } from '../../api/cliente'
import { formatarMoeda, hojeIso } from '../receita/formato'
import type { NomeTema } from '../../tema/temas'
import { CHAVE_USUARIO } from '../inicio/usuario'

/** Regras que o Administrador muda sem alterar o código, com vigência e histórico (enum RegraSistema na API). */
export interface OpcaoRegra {
  valor: string
  nome: string
  explicacao: string
}

/** Regra em que se informa um número: o que o administrador pode digitar. */
export interface NumeroRegra {
  minimo: number
  maximo: number
  casas: number
  unidade: string
  /** Ex.: "%", "dias úteis", "R$". */
  textoUnidade: string
}

/** Cor de um tema (#RRGGBB) e as outras cores do mesmo tema que aparecem junto com ela. */
export interface CorRegra {
  tema: NomeTema
  chave: string
  pares: { regra: string; minimo: number }[]
}

export interface VigenciaRegra {
  id: number
  valor: string
  inicio: string
  /** Nulo na que vale daqui em diante. */
  fim: string | null
  motivo: string
  registradoPor: string
  registradoEm: string
}

export interface RegraSistema {
  codigo: string
  modulo: string
  nome: string
  descricao: string
  opcoes: OpcaoRegra[]
  /** Nulo na regra de escolher uma opção. */
  numero?: NumeroRegra | null
  /** Só na regra de escolher a cor de um tema. */
  cor?: CorRegra | null
  /** Só na regra de informar uma pasta; "padrao" é a palavra aceita no lugar dela (PADRAO, NENHUMA). */
  texto?: { padrao: string; maximo: number } | null
  /** Só na regra de escrever o texto de um documento: o que pode ir entre chaves. */
  modelo?: { maximo: number; marcadores: { nome: string; explicacao: string }[] } | null
  /** Da mais nova para a mais antiga. */
  vigencias: VigenciaRegra[]
}

const CHAVE = ['regras-sistema']

export function useRegrasSistema() {
  return useQuery({
    queryKey: CHAVE,
    queryFn: () => getJson<{ podeAlterar: boolean; regras: RegraSistema[] }>('/regras-sistema'),
  })
}

export function useMudarRegra() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: ({ codigo, dados }: { codigo: string; dados: { valor: string; inicio: string; motivo: string } }) =>
      postJson<VigenciaRegra>(`/regras-sistema/${codigo}/vigencias`, dados),
    onSuccess: async () => {
      await cliente.invalidateQueries({ queryKey: CHAVE })
      // as cores e os temas disponíveis chegam às telas junto com o usuário
      void cliente.invalidateQueries({ queryKey: CHAVE_USUARIO })
    },
  })
}

export function useCancelarMudanca() {
  const cliente = useQueryClient()
  return useMutation({
    mutationFn: (codigo: string) => deleteJson(`/regras-sistema/${codigo}/vigencias/marcada`),
    onSuccess: () => cliente.invalidateQueries({ queryKey: CHAVE }),
  })
}

export function numeroComUnidade(n: NumeroRegra, valor: number): string {
  if (n.unidade === 'REAIS') return formatarMoeda(valor)
  const texto = valor.toLocaleString('pt-BR', { maximumFractionDigits: n.casas })
  if (n.unidade === 'HORA') return `${texto}h`
  if (n.unidade === 'DIA_DO_MES') return `dia ${texto}`
  return n.unidade === 'PERCENTUAL' ? `${texto}%` : `${texto} ${n.textoUnidade}`
}

/** Palavras aceitas no lugar de uma pasta. */
const PALAVRAS: Record<string, string | undefined> = { PADRAO: 'Pasta definida na instalação', NENHUMA: 'Nenhuma' }

/** A opção escolhida ou, na regra de número, o número com a unidade; na de cor, o código da cor. */
export function opcaoDe(regra: RegraSistema, valor: string | undefined): OpcaoRegra {
  if (regra.numero) return { valor: valor ?? '', nome: valor ? numeroComUnidade(regra.numero, Number(valor)) : '—', explicacao: '' }
  if (regra.texto) return { valor: valor ?? '', nome: valor ? (PALAVRAS[valor] ?? valor) : '—', explicacao: '' }
  // do texto do documento aparece só a primeira linha; ele inteiro fica em "Ver o texto"
  if (regra.modelo) return { valor: valor ?? '', nome: valor?.split('\n')[0] ?? '—', explicacao: '' }
  if (regra.cor) return { valor: valor ?? '', nome: valor ?? '—', explicacao: '' }
  return regra.opcoes.find((o) => o.valor === valor) ?? regra.opcoes[0]
}

/** A vigência que vale na data (aaaa-mm-dd). */
export function vigenteEm(regra: RegraSistema, data: string): VigenciaRegra | undefined {
  return regra.vigencias.find((v) => v.inicio <= data)
}

/** Valor da regra em vigor na data (aaaa-mm-dd); null enquanto carrega ou se a regra não existe. */
export function useValorRegra(codigo: string, data: MaybeRefOrGetter<string | null | undefined>) {
  const consulta = useRegrasSistema()
  return computed(() => {
    const regra = consulta.data.value?.regras?.find((r) => r.codigo === codigo)
    const dia = toValue(data)
    const vigencia = regra && dia ? vigenteEm(regra, dia) : undefined
    return vigencia?.valor ?? null
  })
}

/** Número que a regra manda na data. */
export function useNumeroRegra(codigo: string, data: MaybeRefOrGetter<string | null | undefined>) {
  const valor = useValorRegra(codigo, data)
  return computed(() => (valor.value === null ? null : Number(valor.value)))
}

/** Tamanho máximo dos arquivos do módulo (contratos, atas, despesas, licitacoes, orcamento). A API confere de novo. */
export function useTamanhoMaximo(modulo: MaybeRefOrGetter<string>) {
  const consulta = useRegrasSistema()
  const mb = computed(() => {
    const regra = consulta.data.value?.regras?.find((r) => r.codigo === `ARQUIVO_${toValue(modulo).toUpperCase()}`)
    const valor = regra && vigenteEm(regra, hojeIso())?.valor
    return valor ? Number(valor) : null
  })
  return {
    /** " (até 20 MB)"; vazio enquanto carrega. */
    ate: computed(() => (mb.value ? ` (até ${mb.value} MB)` : '')),
    erro: (arquivo: File) => (mb.value && arquivo.size > mb.value * 1024 * 1024 ? `O arquivo passa de ${mb.value} MB` : null),
  }
}
