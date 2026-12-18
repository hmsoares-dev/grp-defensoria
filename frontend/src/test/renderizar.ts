import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { render } from '@testing-library/vue'
import { Dialog, Quasar } from 'quasar'
import quasarLang from 'quasar/lang/pt-BR'
import { createMemoryHistory, createRouter } from 'vue-router'
import type { Component } from 'vue'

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
    global: { plugins: [[Quasar, { lang: quasarLang, plugins: { Dialog } }], [VueQueryPlugin, { queryClient }], router] },
  })
  return { ...r, router }
}

/** Resposta de /usuario-atual para testes de telas do módulo Tabelas (só o Administrador altera). */
export function respostaAdministrador(url: unknown): Response | null {
  return String(url).endsWith('/usuario-atual')
    ? new Response(JSON.stringify({ login: 'admin', perfis: ['ADMINISTRADOR'], modulos: [], telaInicial: {} }))
    : null
}
