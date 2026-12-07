import { createRootRoute, createRoute, createRouter } from '@tanstack/react-router'
import { Layout } from './layout/Layout'
import { TabelaClassificacao } from './features/receita/TabelaClassificacao'

const raiz = createRootRoute({ component: Layout })

const painel = createRoute({
  getParentRoute: () => raiz,
  path: '/',
  component: () => (
    <section className="space-y-2">
      <h1 className="text-xl font-semibold text-slate-800">Painel da receita</h1>
      <p className="text-sm text-slate-600">Previsto x realizado, pendências de conciliação e meses abertos (Sprint 6).</p>
    </section>
  ),
})

const naturezas = createRoute({
  getParentRoute: () => raiz,
  path: '/cadastros/naturezas',
  component: () => <TabelaClassificacao titulo="Naturezas de receita" caminho="/naturezas-receita" />,
})

const fontes = createRoute({
  getParentRoute: () => raiz,
  path: '/cadastros/fontes',
  component: () => <TabelaClassificacao titulo="Fontes de recurso" caminho="/fontes-recurso" />,
})

export const router = createRouter({ routeTree: raiz.addChildren([painel, naturezas, fontes]) })

declare module '@tanstack/react-router' {
  interface Register {
    router: typeof router
  }
}
