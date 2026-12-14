import type { z } from 'zod'

/** Valida os dados com o esquema zod e devolve as mensagens por campo (vazio se estiver tudo certo). */
export function validar<T>(esquema: z.ZodType<T>, dados: unknown): Record<string, string> {
  const r = esquema.safeParse(dados)
  if (r.success) return {}
  const erros: Record<string, string> = {}
  for (const issue of r.error.issues) {
    const campo = String(issue.path[0] ?? '')
    if (!erros[campo]) erros[campo] = issue.message
  }
  return erros
}
