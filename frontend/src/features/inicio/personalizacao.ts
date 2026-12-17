import { CARTOES, PADRAO, type CartaoInicio } from './cartoes'
import { MODULOS, moduloDoItem, telasDoModulo, type ChaveModulo, type ItemMenu } from './modulos'
import type { UsuarioAtual } from './usuario'

export interface Atalho extends ItemMenu {
  modulo: ChaveModulo
}

/** Todas as telas de todos os módulos que o usuário enxerga, para virar atalho. */
export function atalhosDisponiveis(modulos: ChaveModulo[]): Atalho[] {
  return modulos.flatMap((m) => telasDoModulo(m).map((t) => ({ ...t, modulo: m })))
}

export function cartoesDisponiveis(modulos: ChaveModulo[]): CartaoInicio[] {
  return CARTOES.filter((c) => modulos.includes(c.modulo))
}

/**
 * Ids fixados que valem para o usuário: os que ele salvou ou, se nunca personalizou, o padrão.
 * Descarta ids de módulos sem acesso ou que não existem mais.
 */
export function idsFixados(usuario: UsuarioAtual, tipo: 'cartoes' | 'atalhos'): string[] {
  const modulos = usuario.modulos.map((m) => m.chave)
  const ids = usuario.telaInicial.personalizada ? usuario.telaInicial[tipo] : PADRAO[tipo]
  const existentes = new Set(
    (tipo === 'cartoes' ? cartoesDisponiveis(modulos) : atalhosDisponiveis(modulos)).map((i) => i.id),
  )
  return ids.filter((id) => existentes.has(id) && modulos.includes(moduloDoItem(id)))
}

export function nomeModulo(id: string): string {
  return MODULOS[moduloDoItem(id)]?.nome ?? ''
}
