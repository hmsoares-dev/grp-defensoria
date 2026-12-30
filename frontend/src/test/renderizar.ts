import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { render } from '@testing-library/vue'
import { Quasar } from 'quasar'
import { createMemoryHistory, createRouter } from 'vue-router'
import type { Component } from 'vue'
import { opcoesQuasar } from '../quasar'

/** Monta um componente com Quasar, Vue Query e um roteador em memória (para testes). */
export async function renderizar(componente: Component, opcoes: { props?: Record<string, unknown>; rota?: string } = {}) {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/receitas/nova', component: { template: '<div/>' } },
      { path: '/receitas', component: { template: '<p>lista</p>' } },
      { path: '/:p(.*)*', component: { template: '<div/>' } },
    ],
  })
  await router.push(opcoes.rota ?? '/')
  await router.isReady()
  const r = render(componente, {
    props: opcoes.props,
    global: { plugins: [[Quasar, opcoesQuasar], [VueQueryPlugin, { queryClient }], router] },
  })
  return { ...r, router }
}

const MODULOS_NEGOCIO = ['receita', 'orcamento', 'contratos', 'atas', 'despesas', 'obras', 'frota', 'imoveis', 'unidades', 'portal', 'equipamentos', 'controle-interno']
const TODAS_AREAS = [
  ...MODULOS_NEGOCIO,
  'receita.fechamento-meses',
  'receita.exclusao',
  'contratos.direcao-fiscalizacao',
  'orcamento.publicacao',
  'orcamento.importacao',
  'obras.reabertura-medicao',
  'portal.acessos',
  'portal.documentos',
  'tabelas',
  'perfis',
  'auditoria',
]
const nivelEm = (areas: string[], nivel: string) => Object.fromEntries(areas.map((a) => [a, nivel]))

/** Acessos dos perfis padrão (migração V29), para simular o usuário logado nos testes. */
export const ACESSOS_PADRAO: Record<string, Record<string, string>> = {
  ADMINISTRADOR: nivelEm(TODAS_AREAS, 'COMPLETO'),
  GESTOR: { ...nivelEm(MODULOS_NEGOCIO, 'COMPLETO'), 'controle-interno': 'CONSULTA' },
  OPERADOR: { ...nivelEm(['receita', 'contratos', 'atas', 'despesas', 'obras', 'frota', 'imoveis'], 'EDICAO'), unidades: 'CONSULTA' },
  CONSULTA: nivelEm(MODULOS_NEGOCIO, 'CONSULTA'),
  OPERADOR_CONTRATOS: { contratos: 'COMPLETO' },
  DIRETOR_CONTRATOS: nivelEm(['contratos', 'contratos.direcao-fiscalizacao', 'atas'], 'COMPLETO'),
  AUDITORIA: { ...nivelEm([...MODULOS_NEGOCIO, 'tabelas', 'auditoria'], 'CONSULTA'), 'controle-interno': 'COMPLETO' },
}

/** Corpo de /usuario-atual de um usuário com um perfil padrão (ADMINISTRADOR, GESTOR, OPERADOR, CONSULTA...). */
export function usuarioTeste(perfil: string, login = 'teste', extra: Record<string, unknown> = {}) {
  return { login, perfis: [perfil], modulos: [], acessos: ACESSOS_PADRAO[perfil] ?? {}, simulacao: null, telaInicial: {}, ...extra }
}

/** Resposta de /usuario-atual para testes de telas do módulo Tabelas (só o Administrador altera). */
export function respostaAdministrador(url: unknown): Response | null {
  return String(url).endsWith('/usuario-atual') ? new Response(JSON.stringify(usuarioTeste('ADMINISTRADOR', 'admin'))) : null
}
