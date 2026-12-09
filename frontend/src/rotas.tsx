import { createRootRoute, createRoute, createRouter } from '@tanstack/react-router'
import { Layout } from './layout/Layout'
import { TabelaClassificacao } from './features/receita/TabelaClassificacao'
import { ReceitasPage } from './features/receita/ReceitasPage'
import { NovaReceitaPage } from './features/receita/NovaReceitaPage'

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

const receitas = createRoute({
  getParentRoute: () => raiz,
  path: '/receitas',
  validateSearch: (s: Record<string, unknown>): { salvo?: number } => (s.salvo ? { salvo: 1 } : {}),
  component: function Receitas() {
    const { salvo } = receitas.useSearch()
    return <ReceitasPage salvo={Boolean(salvo)} />
  },
})

const novaReceita = createRoute({
  getParentRoute: () => raiz,
  path: '/receitas/nova',
  component: NovaReceitaPage,
})

const naturezas = createRoute({
  getParentRoute: () => raiz,
  path: '/cadastros/naturezas',
  component: () => <TabelaClassificacao titulo="Naturezas de receita" caminho="/naturezas-receita" tipo="natureza" />,
})

const fontes = createRoute({
  getParentRoute: () => raiz,
  path: '/cadastros/fontes',
  component: () => <TabelaClassificacao titulo="Fontes de recurso" caminho="/fontes-recurso" tipo="fonte" />,
})

export const router = createRouter({
  routeTree: raiz.addChildren([painel, receitas, novaReceita, naturezas, fontes]),
})

declare module '@tanstack/react-router' {
  interface Register {
    router: typeof router
  }
}
