import { keepPreviousData, useQuery } from '@tanstack/vue-query'
import { type MaybeRefOrGetter, toValue } from 'vue'
import { getJson } from '../../api/cliente'

/** O que aconteceu com o registro (mesmos códigos da API). */
export type TipoEvento = 'INCLUSAO' | 'ALTERACAO' | 'ESTORNO' | 'EXCLUSAO_LOGICA' | 'EXCLUSAO' | 'ACESSO' | 'LIBERACAO'

export interface Alteracao {
  campo: string
  antes: string | null
  depois: string | null
}

export interface EventoAuditoria {
  id: number
  ocorridoEm: string
  usuario: string
  modulo: string
  moduloNome: string
  tipo: TipoEvento
  tipoNome: string
  objeto: string
  tabela: string
  registroId: string | null
  descricao: string
  motivo: string | null
  alteracoes: Alteracao[]
  /** GRP = gravado na hora; HISTORICO = recuperado dos registros antigos ao criar a trilha. */
  origem: 'GRP' | 'HISTORICO'
}

export interface PaginaEventos {
  itens: EventoAuditoria[]
  total: number
  pagina: number
  tamanho: number
}

export interface Opcao {
  codigo: string
  nome: string
}

export interface FiltrosDisponiveis {
  modulos: Opcao[]
  tipos: Opcao[]
  usuarios: string[]
}

export interface FiltroAuditoria {
  usuario: string
  de: string
  ate: string
  modulos: string[]
  tipos: TipoEvento[]
  texto: string
}

export function filtroVazio(): FiltroAuditoria {
  return { usuario: '', de: '', ate: '', modulos: [], tipos: [], texto: '' }
}

/** Parâmetros da consulta (os mesmos para a tela e para a planilha). */
export function parametros(f: FiltroAuditoria): URLSearchParams {
  const p = new URLSearchParams()
  if (f.usuario.trim()) p.set('usuario', f.usuario.trim())
  if (f.de) p.set('de', f.de)
  if (f.ate) p.set('ate', f.ate)
  f.modulos.forEach((m) => p.append('modulo', m))
  f.tipos.forEach((t) => p.append('tipo', t))
  if (f.texto.trim()) p.set('texto', f.texto.trim())
  return p
}

export function useFiltrosAuditoria() {
  return useQuery({ queryKey: ['auditoria', 'filtros'], queryFn: () => getJson<FiltrosDisponiveis>('/auditoria/filtros') })
}

export function useEventos(filtro: MaybeRefOrGetter<FiltroAuditoria>, pagina: MaybeRefOrGetter<number>, tamanho = 50) {
  return useQuery({
    queryKey: ['auditoria', 'eventos', filtro, pagina],
    queryFn: () => {
      const p = parametros(toValue(filtro))
      p.set('pagina', String(toValue(pagina)))
      p.set('tamanho', String(tamanho))
      return getJson<PaginaEventos>(`/auditoria/eventos?${p}`)
    },
    placeholderData: keepPreviousData,
  })
}

/** Data ISO (aaaa-mm-dd) de hoje menos n dias, no horário local. */
export function diasAtras(n: number, hoje = new Date()): string {
  const d = new Date(hoje.getFullYear(), hoje.getMonth(), hoje.getDate() - n)
  const mm = String(d.getMonth() + 1).padStart(2, '0')
  const dd = String(d.getDate()).padStart(2, '0')
  return `${d.getFullYear()}-${mm}-${dd}`
}

export function formatarDataHora(iso: string): string {
  return new Date(iso).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'medium' })
}

/** Tipos que pedem atenção de quem audita (aparecem destacados). */
export const TIPOS_SENSIVEIS: TipoEvento[] = ['ESTORNO', 'EXCLUSAO_LOGICA', 'EXCLUSAO', 'ACESSO', 'LIBERACAO']

export const ICONES_TIPO: Record<TipoEvento, string> = {
  INCLUSAO: 'sym_r_add_circle',
  ALTERACAO: 'sym_r_edit',
  ESTORNO: 'sym_r_undo',
  EXCLUSAO_LOGICA: 'sym_r_visibility_off',
  EXCLUSAO: 'sym_r_delete',
  ACESSO: 'sym_r_admin_panel_settings',
  LIBERACAO: 'sym_r_key',
}
