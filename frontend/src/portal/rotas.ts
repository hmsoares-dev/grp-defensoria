import { createRouter, createWebHashHistory, type RouterHistory } from 'vue-router'
import { carregarSessao, sessao } from './portal'

/** O código do convite fica depois do "#": o navegador não o manda ao servidor. */
export function criarRotas(historico: RouterHistory = createWebHashHistory()) {
  const rotas = createRouter({
    history: historico,
    routes: [
      { path: '/', name: 'notas', component: () => import('./MinhasNotasPage.vue') },
      { path: '/nova', name: 'nova', component: () => import('./NovaNotaPage.vue') },
      { path: '/pagamentos', name: 'pagamentos', component: () => import('./PagamentosPage.vue') },
      { path: '/senha', name: 'senha', component: () => import('./TrocarSenhaPage.vue') },
      { path: '/entrar', name: 'entrar', component: () => import('./EntrarPage.vue'), meta: { aberta: true } },
      { path: '/ativar/:codigo', name: 'ativar', component: () => import('./AtivarPage.vue'), props: true, meta: { aberta: true } },
      { path: '/:resto(.*)*', redirect: '/' },
    ],
  })
  rotas.beforeEach(async (para) => {
    if (sessao.value === undefined) await carregarSessao()
    if (!para.meta.aberta && !sessao.value) return { name: 'entrar' }
    if (para.name === 'entrar' && sessao.value) return { name: 'notas' }
    if (para.name === 'pagamentos' && !sessao.value?.pagamentosLiberados) return { name: 'notas' }
  })
  return rotas
}
