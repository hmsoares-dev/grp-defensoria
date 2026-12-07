/** Cliente HTTP do GRP. O token de login (Keycloak/AD) será adicionado aqui na integração com o portal. */
export async function getJson<T>(caminho: string): Promise<T> {
  const resposta = await fetch(`/api/v1${caminho}`, { headers: { Accept: 'application/json' } })
  if (!resposta.ok) {
    throw new Error(`Erro ${resposta.status} ao consultar ${caminho}`)
  }
  return (await resposta.json()) as T
}
