import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar, usuarioTeste } from '../../test/renderizar'
import PerfisPage from './PerfisPage.vue'
import UsuariosPage from './UsuariosPage.vue'

const catalogo = {
  areas: [
    { chave: 'receita', nome: 'Receita', descricao: 'Receitas', modulo: null },
    { chave: 'receita.exclusao', nome: 'Exclusão de lançamentos', descricao: 'Excluir receita', modulo: 'receita' },
    { chave: 'contratos', nome: 'Contratos', descricao: 'Contratos', modulo: null },
  ],
  niveis: [],
}
const perfis = [
  { id: 1, nome: 'Administrador', descricao: 'Tudo', codigo: 'ADMINISTRADOR', acessoTotal: true, acessos: { receita: 'COMPLETO' }, usuarios: 0 },
  { id: 3, nome: 'Operador de Contratos', descricao: null, codigo: null, acessoTotal: false, acessos: { contratos: 'COMPLETO' }, usuarios: 2 },
]
const usuarios = [{ id: 7, login: 'joao.silva', nome: 'João Silva', ativo: true, perfis: [{ id: 3, nome: 'Operador de Contratos' }] }]

type Chamada = { url: string; metodo: string; corpo: unknown }

function simularApi(chamadas: Chamada[], perfil = 'ADMINISTRADOR') {
  vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
    const u = String(url)
    const metodo = init?.method ?? 'GET'
    chamadas.push({ url: u, metodo, corpo: init?.body ? JSON.parse(String(init.body)) : null })
    if (u.endsWith('/usuario-atual')) return new Response(JSON.stringify(usuarioTeste(perfil)))
    if (u.endsWith('/acesso/areas')) return new Response(JSON.stringify(catalogo))
    if (u.endsWith('/perfis') && metodo === 'GET') return new Response(JSON.stringify(perfis))
    if (u.endsWith('/usuarios') && metodo === 'GET') return new Response(JSON.stringify(usuarios))
    return new Response(JSON.stringify({ id: 9 }), { status: metodo === 'POST' ? 201 : 200 })
  })
}

describe('Perfis de acesso', () => {
  afterEach(() => vi.restoreAllMocks())

  it('lista os perfis com o nível de cada módulo', async () => {
    simularApi([])
    await renderizar(PerfisPage)
    expect(await screen.findByText('Operador de Contratos')).toBeInTheDocument()
    expect(screen.getByText('Acesso completo')).toBeInTheDocument()
    expect(screen.getByText('2 usuários')).toBeInTheDocument()
    // o Administrador só pode ser visto, não alterado nem excluído
    expect(screen.getByRole('button', { name: 'Ver perfil Administrador' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Excluir perfil Administrador' })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Excluir perfil Operador de Contratos' })).toBeInTheDocument()
  })

  it('cria um perfil escolhendo um dos três níveis em cada módulo e tarefa', async () => {
    const chamadas: Chamada[] = []
    simularApi(chamadas)
    await renderizar(PerfisPage)
    await fireEvent.click(await screen.findByRole('button', { name: /Novo perfil/ }))
    const dialogo = await screen.findByRole('dialog', { name: /Novo perfil/ })

    await fireEvent.click(within(dialogo).getByRole('button', { name: 'Salvar' }))
    expect(await within(dialogo).findByText('Informe o nome do perfil')).toBeInTheDocument()

    await fireEvent.update(within(dialogo).getByLabelText(/Nome do perfil/), 'Consulta da Receita')
    await fireEvent.click(within(dialogo).getByRole('button', { name: 'Salvar' }))
    expect(await within(dialogo).findByText('Dê acesso a pelo menos um módulo ou tarefa.')).toBeInTheDocument()

    await fireEvent.click(within(dialogo).getByRole('radio', { name: 'Receita: Apenas consulta' }))
    await fireEvent.click(within(dialogo).getByRole('radio', { name: 'Exclusão de lançamentos: Apenas consulta' }))
    await fireEvent.click(within(dialogo).getByRole('radio', { name: 'Contratos: Consulta, inclusão e alteração' }))
    await fireEvent.click(within(dialogo).getByRole('button', { name: 'Salvar' }))
    await waitFor(() => {
      const envio = chamadas.find((c) => c.metodo === 'POST')
      expect(envio?.url).toBe('/api/v1/perfis')
      expect(envio?.corpo).toEqual({
        nome: 'Consulta da Receita',
        descricao: '',
        codigo: '',
        acessos: { receita: 'CONSULTA', 'receita.exclusao': 'CONSULTA', contratos: 'EDICAO' },
      })
    })
  })

  it('quem só consulta o módulo Perfis não vê botões de alterar', async () => {
    simularApi([], 'GESTOR')
    await renderizar(PerfisPage)
    expect(await screen.findByText('Operador de Contratos')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Novo perfil/ })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Excluir perfil/ })).not.toBeInTheDocument()
  })

  it('dá perfis a um usuário pelo login da rede', async () => {
    const chamadas: Chamada[] = []
    simularApi(chamadas)
    await renderizar(UsuariosPage)
    expect(await screen.findByText('João Silva')).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: /Novo usuário/ }))
    const dialogo = await screen.findByRole('dialog', { name: /Novo usuário/ })
    await fireEvent.click(within(dialogo).getByRole('button', { name: 'Salvar' }))
    expect(await within(dialogo).findByText('Escolha pelo menos um perfil')).toBeInTheDocument()
    expect(chamadas.some((c) => c.metodo === 'POST')).toBe(false)
  })

  it('usuário com o perfil Administrador Geral só é alterado por outro Administrador Geral', async () => {
    const geral = { id: 20, nome: 'Administrador Geral', descricao: null, codigo: null, acessoTotal: true, administradorGeral: true, acessos: {}, usuarios: 1 }
    const simular = (eGeral: boolean) =>
      vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) => {
        const u = String(url)
        if (u.endsWith('/usuario-atual')) return new Response(JSON.stringify(usuarioTeste('ADMINISTRADOR', 'a', { administradorGeral: eGeral })))
        if (u.endsWith('/perfis')) return new Response(JSON.stringify([...perfis, geral]))
        return new Response(JSON.stringify([...usuarios, { id: 8, login: 'chefe', nome: 'Chefe', ativo: true, perfis: [{ id: 20, nome: geral.nome }] }]))
      })
    simular(false)
    const comum = await renderizar(UsuariosPage)
    expect(await screen.findByRole('button', { name: 'Alterar usuário João Silva' })).toBeInTheDocument()
    await waitFor(() => expect(screen.queryByRole('button', { name: 'Alterar usuário Chefe' })).not.toBeInTheDocument())
    comum.unmount()
    simular(true)
    await renderizar(UsuariosPage)
    expect(await screen.findByRole('button', { name: 'Alterar usuário Chefe' })).toBeInTheDocument()
  })
})
