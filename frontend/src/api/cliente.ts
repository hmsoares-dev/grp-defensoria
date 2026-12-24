import { type Conflito, perguntarEdicaoSimultanea, recarregar } from './edicaoSimultanea'

/** Erro devolvido pela API (Problem Details), com a mensagem para o usuário e os campos inválidos. */
export class ErroApi extends Error {
  readonly status: number
  readonly campos: Record<string, string>
  /** A operação é permitida, mas parece engano: perguntar à pessoa e repetir o pedido com a confirmação. */
  readonly confirmar: boolean
  /** Outra pessoa alterou o registro depois que a tela o abriu (só nas alterações). */
  readonly conflito: Conflito | null
  /** Duas gravações no mesmo instante: repetir o pedido traz o aviso completo. */
  readonly repetir: boolean

  constructor(
    status: number,
    mensagem: string,
    campos: Record<string, string> = {},
    confirmar = false,
    conflito: Conflito | null = null,
    repetir = false,
  ) {
    super(mensagem)
    this.status = status
    this.campos = campos
    this.confirmar = confirmar
    this.conflito = conflito
    this.repetir = repetir
  }
}

async function tratar<T>(resposta: Response, caminho: string): Promise<T> {
  if (!resposta.ok) {
    let mensagem = `Erro ${resposta.status} ao acessar ${caminho}`
    let campos: Record<string, string> = {}
    let confirmar = false
    let conflito: Conflito | null = null
    let repetir = false
    try {
      const corpo = await resposta.json()
      if (corpo?.detail) mensagem = corpo.detail
      if (corpo?.campos) campos = corpo.campos
      confirmar = corpo?.confirmar === true
      repetir = corpo?.repetir === true
      if (corpo?.versaoAtual) {
        conflito = {
          mensagem,
          versaoAtual: corpo.versaoAtual,
          alteradoPor: corpo.alteradoPor ?? null,
          alteradoEm: corpo.alteradoEm ?? null,
        }
      }
    } catch {
      // resposta sem corpo JSON
    }
    if (resposta.status === 403) mensagem = 'Seu perfil não permite esta operação.'
    throw new ErroApi(resposta.status, mensagem, campos, confirmar, conflito, repetir)
  }
  if (resposta.status === 204) return undefined as T
  return (await resposta.json()) as T
}

const CHAVE_SIMULACAO = 'grp.simular-perfil'

/**
 * Simulação de perfil (só funciona no computador local, sem login): o Administrador vê o GRP como se
 * tivesse outro perfil, para conferir o que esse perfil enxerga. A API ignora isto fora do ambiente local.
 */
export function perfilSimulado(): string | null {
  return sessionStorage.getItem(CHAVE_SIMULACAO)
}

export function simularPerfil(perfilId: number | null) {
  if (perfilId == null) sessionStorage.removeItem(CHAVE_SIMULACAO)
  else sessionStorage.setItem(CHAVE_SIMULACAO, String(perfilId))
}

/** Cabeçalhos de toda chamada à API. O token de login (Keycloak/AD) será adicionado aqui na integração com o portal. */
export function cabecalhos(extra: Record<string, string> = {}): Record<string, string> {
  const simulado = perfilSimulado()
  return simulado ? { Accept: 'application/json', ...extra, 'X-GRP-Simular-Perfil': simulado } : { Accept: 'application/json', ...extra }
}

export async function getJson<T>(caminho: string): Promise<T> {
  const resposta = await fetch(`/api/v1${caminho}`, { headers: cabecalhos() })
  return tratar<T>(resposta, caminho)
}

export async function postJson<T>(caminho: string, corpo: unknown): Promise<T> {
  const resposta = await fetch(`/api/v1${caminho}`, {
    method: 'POST',
    headers: cabecalhos({ 'Content-Type': 'application/json' }),
    body: JSON.stringify(corpo),
  })
  return tratar<T>(resposta, caminho)
}

/** Versão a mandar quando a tela abriu um cadastro que ainda não existia e o PUT inclui ou altera. */
export const VERSAO_NOVA = 'novo'

async function put<T>(caminho: string, corpo: unknown, versao: string | null): Promise<T> {
  const extra: Record<string, string> = { 'Content-Type': 'application/json' }
  if (versao) extra['X-GRP-Versao'] = versao
  const resposta = await fetch(`/api/v1${caminho}`, { method: 'PUT', headers: cabecalhos(extra), body: JSON.stringify(corpo) })
  return tratar<T>(resposta, caminho)
}

/**
 * Altera um registro. "versao" é o campo de mesmo nome que veio da API quando o formulário foi preenchido: guarde-a
 * junto com os dados do formulário, porque a lista por trás dele pode se atualizar sozinha. Se outra pessoa tiver
 * alterado o registro nesse meio-tempo, a pessoa é avisada e escolhe se grava por cima. Passe null só onde não há o
 * que conferir (preferências da própria pessoa).
 */
export async function putJson<T>(caminho: string, corpo: unknown, versao: string | null): Promise<T> {
  let atual = versao
  let repetiu = false
  for (;;) {
    try {
      return await put<T>(caminho, corpo, atual)
    } catch (e) {
      if (!(e instanceof ErroApi) || !atual) throw e
      if (e.repetir && !repetiu) {
        repetiu = true
        continue
      }
      if (!e.conflito) throw e
      const decisao = await perguntarEdicaoSimultanea(e.conflito)
      if (decisao === 'gravar') {
        atual = e.conflito.versaoAtual
        continue
      }
      if (decisao === 'ver-atual') recarregar.pagina()
      throw new ErroApi(e.status, 'Nada foi gravado: outra pessoa alterou este registro depois que você o abriu.')
    }
  }
}

export async function deleteJson(caminho: string): Promise<void> {
  const resposta = await fetch(`/api/v1${caminho}`, { method: 'DELETE', headers: cabecalhos() })
  return tratar<void>(resposta, caminho)
}

/** Envio de arquivo (multipart). O navegador monta o Content-Type com o boundary. */
export async function postForm<T>(caminho: string, corpo: FormData): Promise<T> {
  const resposta = await fetch(`/api/v1${caminho}`, { method: 'POST', headers: cabecalhos(), body: corpo })
  return tratar<T>(resposta, caminho)
}
