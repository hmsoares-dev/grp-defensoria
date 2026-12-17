import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'

export const rotas: RouteRecordRaw[] = [
  { path: '/', name: 'painel', component: () => import('./paginas/PainelPage.vue') },
  {
    path: '/receitas',
    name: 'receitas',
    component: () => import('./features/receita/ReceitasPage.vue'),
    props: (r) => ({ salvo: r.query.salvo === '1' }),
  },
  { path: '/previsoes', name: 'previsoes', component: () => import('./features/previsao/PrevisoesPage.vue') },
  {
    path: '/previsoes/cadastro',
    name: 'cadastro-previsao',
    component: () => import('./features/previsao/CadastroPrevisaoPage.vue'),
  },
  {
    path: '/cadastros/fechamento-meses',
    name: 'fechamento-meses',
    component: () => import('./features/previsao/FechamentoMesesPage.vue'),
  },
  {
    path: '/previsoes/comparativo',
    name: 'comparativo',
    component: () => import('./features/previsao/ComparativoPage.vue'),
  },
  { path: '/receitas/nova', name: 'nova-receita', component: () => import('./features/receita/NovaReceitaPage.vue') },
  {
    path: '/cadastros/naturezas',
    component: () => import('./features/receita/TabelaClassificacao.vue'),
    props: { titulo: 'Naturezas de receita', caminho: '/naturezas-receita', tipo: 'natureza' },
  },
  {
    path: '/cadastros/fontes',
    component: () => import('./features/receita/TabelaClassificacao.vue'),
    props: { titulo: 'Fontes de recurso', caminho: '/fontes-recurso', tipo: 'fonte' },
  },
]

export const router = createRouter({ history: createWebHistory(), routes: rotas })
