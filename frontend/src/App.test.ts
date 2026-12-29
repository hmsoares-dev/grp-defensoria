import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { render, screen } from '@testing-library/vue'
import { Quasar } from 'quasar'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'
import App from './App.vue'
import { rotas } from './router'
import { usuarioTeste } from './test/renderizar'

async function abrir(caminho: string, perfil: string) {
  vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) =>
    String(url).endsWith('/usuario-atual')
      ? new Response(JSON.stringify(usuarioTeste(perfil, 'teste', { modulos: [{ chave: 'contratos', nome: 'Contratos' }] })))
      : new Response('{}', { status: 404 }),
  )
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/contratos', component: { template: '<p>pesquisa de contratos</p>' } },
      { path: '/contratos/novo', component: { template: '<p>formulário de novo contrato</p>' }, meta: { nivel: 'EDICAO' } },
    ],
  })
  await router.push(caminho)
  await router.isReady()
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(App, { global: { plugins: [Quasar, [VueQueryPlugin, { queryClient }], router] } })
}

describe('aviso da cópia de segurança', () => {
  afterEach(() => vi.restoreAllMocks())

  async function comFalha(perfil: string) {
    const fetch = vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) =>
      String(url).endsWith('/avisos')
        ? new Response(JSON.stringify({ avisos: ['A cópia de segurança falhou.'] }))
        : new Response(JSON.stringify(usuarioTeste(perfil, 'teste', { modulos: [{ chave: 'contratos', nome: 'Contratos' }] }))),
    )
    const router = createRouter({ history: createMemoryHistory(), routes: [{ path: '/contratos', component: { template: '<p>contratos</p>' } }, { path: '/:p(.*)*', component: { template: '<p/>' } }] })
    await router.push('/contratos')
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(App, { global: { plugins: [Quasar, [VueQueryPlugin, { queryClient }], router] } })
    await screen.findByText('contratos')
    return fetch
  }

  it('aparece para o Administrador em qualquer tela', async () => {
    await comFalha('ADMINISTRADOR')
    expect(await screen.findByText('A cópia de segurança falhou.')).toBeInTheDocument()
  })

  it('não aparece nem é consultado para os outros perfis', async () => {
    const fetch = await comFalha('GESTOR')
    await screen.findByText('Contratos')
    expect(fetch.mock.calls.some(([u]) => String(u).includes('copias-seguranca'))).toBe(false)
    expect(screen.queryByText('A cópia de segurança falhou.')).not.toBeInTheDocument()
  })
})

describe('telas de inclusão', () => {
  afterEach(() => vi.restoreAllMocks())

  it('quem só consulta não abre a tela de inclusão pelo endereço', async () => {
    await abrir('/contratos/novo', 'CONSULTA')
    expect(await screen.findByText(/Seu perfil não permite incluir nesta tela do módulo Contratos/)).toBeInTheDocument()
    expect(screen.queryByText('formulário de novo contrato')).not.toBeInTheDocument()
  })

  it('quem pode incluir abre a tela normalmente', async () => {
    await abrir('/contratos/novo', 'OPERADOR')
    expect(await screen.findByText('formulário de novo contrato')).toBeInTheDocument()
  })

  it('quem só consulta continua abrindo as telas de consulta', async () => {
    await abrir('/contratos', 'CONSULTA')
    expect(await screen.findByText('pesquisa de contratos')).toBeInTheDocument()
  })

  it('as telas de inclusão do GRP pedem nível de inclusão', () => {
    const nivel = (caminho: string) => rotas.find((r) => r.path === caminho)?.meta?.nivel
    for (const caminho of ['/receitas/nova', '/contratos/novo', '/atas/nova', '/despesas/nova', '/obras/nova', '/imoveis/novo', '/orcamento/alteracoes/nova']) {
      expect(nivel(caminho), caminho).toBe('EDICAO')
    }
    expect(nivel('/previsoes/cadastro')).toBe('COMPLETO')
  })
})
