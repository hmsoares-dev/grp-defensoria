/** Erro devolvido pela API (Problem Details), com a mensagem para o usuário e os campos inválidos. */
export class ErroApi extends Error {
  readonly status: number
  readonly campos: Record<string, string>

  constructor(status: number, mensagem: string, campos: Record<string, string> = {}) {
    super(mensagem)
    this.status = status
    this.campos = campos
  }
}

async function tratar<T>(resposta: Response, caminho: string): Promise<T> {
  if (!resposta.ok) {
    let mensagem = `Erro ${resposta.status} ao acessar ${caminho}`
    let campos: Record<string, string> = {}
    try {
      const corpo = await resposta.json()
      if (corpo?.detail) mensagem = corpo.detail
      if (corpo?.campos) campos = corpo.campos
    } catch {
      // resposta sem corpo JSON
    }
    if (resposta.status === 403) mensagem = 'Seu perfil não permite esta operação.'
    throw new ErroApi(resposta.status, mensagem, campos)
  }
  if (resposta.status === 204) return undefined as T
  return (await resposta.json()) as T
}

/** Cliente HTTP do GRP. O token de login (Keycloak/AD) será adicionado aqui na integração com o portal. */
export async function getJson<T>(caminho: string): Promise<T> {
  const resposta = await fetch(`/api/v1${caminho}`, { headers: { Accept: 'application/json' } })
  return tratar<T>(resposta, caminho)
}

export async function postJson<T>(caminho: string, corpo: unknown): Promise<T> {
  const resposta = await fetch(`/api/v1${caminho}`, {
    method: 'POST',
    headers: { Accept: 'application/json', 'Content-Type': 'application/json' },
    body: JSON.stringify(corpo),
  })
  return tratar<T>(resposta, caminho)
}

export async function putJson<T>(caminho: string, corpo: unknown): Promise<T> {
  const resposta = await fetch(`/api/v1${caminho}`, {
    method: 'PUT',
    headers: { Accept: 'application/json', 'Content-Type': 'application/json' },
    body: JSON.stringify(corpo),
  })
  return tratar<T>(resposta, caminho)
}

export async function deleteJson(caminho: string): Promise<void> {
  const resposta = await fetch(`/api/v1${caminho}`, { method: 'DELETE', headers: { Accept: 'application/json' } })
  return tratar<void>(resposta, caminho)
}

/** Envio de arquivo (multipart). O navegador monta o Content-Type com o boundary. */
export async function postForm<T>(caminho: string, corpo: FormData): Promise<T> {
  const resposta = await fetch(`/api/v1${caminho}`, { method: 'POST', headers: { Accept: 'application/json' }, body: corpo })
  return tratar<T>(resposta, caminho)
}
