import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import { TIPOS_APOIO, type TipoItemApoio } from './features/contratos/contratos'
import { TIPOS_DESPESA, type TipoClassificacaoDespesa } from './features/orcamento/orcamento'

export const rotas: RouteRecordRaw[] = [
  { path: '/', name: 'inicio', component: () => import('./features/inicio/InicioPage.vue') },
  { path: '/receita', name: 'painel', component: () => import('./paginas/PainelPage.vue') },
  {
    path: '/receitas',
    name: 'receitas',
    component: () => import('./features/receita/ReceitasPage.vue'),
    props: (r) => ({ salvo: r.query.salvo === '1' }),
  },
  {
    path: '/receitas/exclusoes',
    name: 'exclusoes',
    component: () => import('./features/receita/ExclusoesPage.vue'),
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

// ---------- Módulo de Orçamento ----------
rotas.push(
  { path: '/orcamento', redirect: '/orcamento/loa' },
  { path: '/orcamento/loa', name: 'loas', component: () => import('./features/orcamento/LoasPage.vue') },
  {
    path: '/orcamento/loa/:exercicio(\\d{4})',
    name: 'loa',
    component: () => import('./features/orcamento/LoaPage.vue'),
    props: (r) => ({ exercicio: Number(r.params.exercicio) }),
  },
  ...(Object.entries(TIPOS_DESPESA) as [TipoClassificacaoDespesa, (typeof TIPOS_DESPESA)[TipoClassificacaoDespesa]][]).map(
    ([tipo, c]) => ({
      path: c.rota,
      component: () => import('./features/orcamento/TabelaClassificacaoDespesa.vue'),
      props: { tipo },
    }),
  ),
)

// ---------- Módulo de Contratos ----------
rotas.push(
  { path: '/contratos', name: 'contratos', component: () => import('./features/contratos/ContratosPage.vue') },
  { path: '/contratos/novo', name: 'novo-contrato', component: () => import('./features/contratos/ContratoPage.vue') },
  {
    path: '/contratos/:id(\\d+)',
    name: 'contrato',
    component: () => import('./features/contratos/ContratoPage.vue'),
    props: (r) => ({ id: Number(r.params.id) }),
  },
  {
    path: '/contratos/fornecedores',
    name: 'fornecedores',
    component: () => import('./features/contratos/FornecedoresPage.vue'),
  },
  ...(Object.entries(TIPOS_APOIO) as [TipoItemApoio, (typeof TIPOS_APOIO)[TipoItemApoio]][]).map(([tipo, c]) => ({
    path: c.rota,
    component: () => import('./features/contratos/TabelaApoio.vue'),
    props: { tipo },
  })),
)

// ---------- Módulo Tabelas ----------
rotas.push(
  { path: '/tabelas', redirect: '/tabelas/unidades-gestoras' },
  {
    path: '/tabelas/unidades-gestoras',
    name: 'unidades-gestoras',
    component: () => import('./features/tabelas/UnidadesGestorasPage.vue'),
  },
)

export const router = createRouter({ history: createWebHistory(), routes: rotas })
