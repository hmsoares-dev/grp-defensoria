import { ref } from 'vue'

/** Chamadas do portal do fornecedor. À parte de api/cliente.ts, que cuida do login e dos avisos dos servidores. */
export interface Sessao {
  nome: string
  email: string
  fornecedor: string
  documento: string
  pagamentosLiberados: boolean
}
export interface Opcao { codigo: string; nome: string }
export interface Formulario {
  unidades: Opcao[]
  certidoes: Opcao[]
  regraCertidoes: 'AO_MENOS_UMA' | 'TODAS' | 'OPCIONAL'
  exigeTexto: boolean
  tamanhoMaximoMb: number
}
export interface Envio {
  id: number
  protocolo: string
  numeroNota: string
  dataEmissao: string
  valorTotal: number
  mesReferencia: string
  unidade: string
  situacao: 'ENVIADA' | 'CONFERIDA' | 'DEVOLVIDA'
  enviadoEm: string
  analisadoEm: string | null
  motivoDevolucao: string | null
  arquivos: { id: number; certidao: string | null; nome: string; tamanho: number }[]
}
export interface Pagamento {
  id: number
  origem: string
  tipoDocumento: string
  numeroDocumento: string
  dataEmissao: string | null
  dataPagamento: string
  valorBruto: number
  valorRetido: number
  valorLiquido: number
}
export interface Convite { nome: string; email: string; fornecedor: string; senhaMinima: number }

export class ErroPortal extends Error {
  readonly status: number
  readonly campos: Record<string, string>
  constructor(status: number, mensagem: string, campos: Record<string, string> = {}) {
    super(mensagem)
    this.status = status
    this.campos = campos
  }
}

export const BASE = '/api/v1/portal'

/** Indefinida até a primeira consulta; nula quando ninguém entrou ou a sessão terminou. */
export const sessao = ref<Sessao | null | undefined>(undefined)
/** Mostrado na entrada quando a sessão termina no meio do uso. */
export const sessaoTerminou = ref(false)

export async function chamar<T>(metodo: string, caminho: string, corpo?: unknown): Promise<T> {
  const formulario = corpo instanceof FormData
  let resposta: Response
  try {
    resposta = await fetch(BASE + caminho, {
      method: metodo,
      headers: {
        Accept: 'application/json',
        'X-GRP-Portal': '1',
        ...(corpo !== undefined && !formulario ? { 'Content-Type': 'application/json' } : {}),
      },
      body: corpo === undefined ? undefined : formulario ? corpo : JSON.stringify(corpo),
    })
  } catch {
    throw new ErroPortal(0, 'Não foi possível falar com o portal. Confira sua conexão e tente de novo.')
  }
  if (!resposta.ok) {
    const problema = await resposta.json().catch(() => null)
    if (resposta.status === 401 && sessao.value) {
      sessao.value = null
      sessaoTerminou.value = true
    }
    throw new ErroPortal(
      resposta.status,
      resposta.status === 401 ? 'Entre de novo para continuar.' : (problema?.detail ?? 'Algo deu errado. Tente de novo em alguns minutos.'),
      problema?.campos ?? {},
    )
  }
  return resposta.status === 204 ? (undefined as T) : ((await resposta.json()) as T)
}

export async function carregarSessao() {
  try {
    sessao.value = await chamar<Sessao>('GET', '/sessao')
    sessaoTerminou.value = false
  } catch {
    sessao.value = null
  }
}

/** Entrar, criar a senha ou trocá-la: a resposta traz o cookie da sessão, que esta página não consegue ler. */
export async function abrirSessao(metodo: string, caminho: string, corpo: unknown) {
  await chamar<void>(metodo, caminho, corpo)
  await carregarSessao()
}

export async function sair() {
  await chamar<void>('DELETE', '/sessao')
  sessao.value = null
}

export const mensagemDe = (e: unknown) => (e instanceof Error ? e.message : 'Algo deu errado.')

export { formatarInstante, formatarMes, SITUACOES } from '../features/portalFornecedor/comum'
