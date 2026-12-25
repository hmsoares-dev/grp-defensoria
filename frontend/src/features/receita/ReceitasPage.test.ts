import { fireEvent, screen, waitFor } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar, usuarioTeste } from '../../test/renderizar'
import ReceitasPage from './ReceitasPage.vue'

const ref = (id: number, codigo: string) => ({ id, codigo, descricao: `DESC ${codigo}` })
const receita = {
  id: 7,
  unidadeGestora: ref(1, '420101'),
  exercicio: 2026,
  competencia: 11,
  dataCredito: '2026-11-10',
  natureza: ref(1, '1122.01.11'),
  fonte: ref(2, '002.001.055'),
  valor: 1234.56,
  tipoDocumento: 'PIX',
  numeroDocumento: 'D1',
  historico: null,
  origem: 'MANUAL',
  situacao: 'REGISTRADA',
  estornadoEm: null,
  estornadoPor: null,
  motivoEstorno: null,
  criadoEm: '2026-11-10T10:00:00',
  criadoPor: 'teste',
}

describe('ReceitasPage', () => {
  afterEach(() => vi.restoreAllMocks())

  it('lista as receitas e estorna com motivo', async () => {
    const fetch = vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
      const u = String(url)
      if (u.startsWith('/api/v1/arrecadacoes?')) {
        return new Response(JSON.stringify({ itens: [receita], total: 1, pagina: 0, tamanho: 20, totalValor: 1234.56 }))
      }
      if (u === '/api/v1/arrecadacoes/7/estorno' && init?.method === 'POST') {
        return new Response(JSON.stringify({ ...receita, situacao: 'ESTORNADA' }))
      }
      if (u === '/api/v1/usuario-atual') return new Response(JSON.stringify(usuarioTeste('OPERADOR', 'op')))
      return new Response('[]')
    })
    await renderizar(ReceitasPage, { props: { salvo: true }, rota: '/receitas' })

    expect(screen.getByText('Receita salva.')).toBeInTheDocument()
    expect(await screen.findByText('10/11/2026')).toBeInTheDocument()
    expect(screen.getByText('PIX D1')).toBeInTheDocument()
    expect(screen.getByText('1 receita(s) encontrada(s)')).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: /Estornar/ }))
    const confirmar = await screen.findByRole('button', { name: 'Confirmar estorno' })
    expect(confirmar).toBeDisabled()
    await fireEvent.update(screen.getByLabelText(/Motivo do estorno/), 'Lançado em duplicidade')
    await fireEvent.click(confirmar)

    await waitFor(() => {
      const envio = fetch.mock.calls.find(([url]) => String(url) === '/api/v1/arrecadacoes/7/estorno')
      expect(JSON.parse(String(envio?.[1]?.body))).toEqual({ motivo: 'Lançado em duplicidade' })
    })
  })

  it('não mostra Excluir para quem não é administrador', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) => {
      const u = String(url)
      if (u.startsWith('/api/v1/arrecadacoes?')) {
        return new Response(JSON.stringify({ itens: [receita], total: 1, pagina: 0, tamanho: 20, totalValor: 1234.56 }))
      }
      if (u === '/api/v1/usuario-atual') return new Response(JSON.stringify(usuarioTeste('GESTOR', 'g')))
      return new Response('[]')
    })
    await renderizar(ReceitasPage, { rota: '/receitas' })
    expect(await screen.findByText('10/11/2026')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /Estornar/ })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Excluir/ })).not.toBeInTheDocument()
  })

  it('administrador exclui com motivo e o lançamento vai para o histórico', async () => {
    const fetch = vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
      const u = String(url)
      if (u.startsWith('/api/v1/arrecadacoes?')) {
        return new Response(JSON.stringify({ itens: [receita], total: 1, pagina: 0, tamanho: 20, totalValor: 1234.56 }))
      }
      if (u === '/api/v1/usuario-atual') return new Response(JSON.stringify(usuarioTeste('ADMINISTRADOR', 'adm')))
      if (u === '/api/v1/arrecadacoes/7/exclusao' && init?.method === 'POST') return new Response(null, { status: 204 })
      return new Response('[]')
    })
    await renderizar(ReceitasPage, { rota: '/receitas' })

    await fireEvent.click(await screen.findByRole('button', { name: /Excluir/ }))
    const confirmar = await screen.findByRole('button', { name: 'Confirmar exclusão' })
    expect(confirmar).toBeDisabled()
    await fireEvent.update(screen.getByLabelText(/Motivo da exclusão/), 'Lançamento de teste')
    await fireEvent.click(confirmar)

    await waitFor(() => {
      const envio = fetch.mock.calls.find(([url]) => String(url) === '/api/v1/arrecadacoes/7/exclusao')
      expect(JSON.parse(String(envio?.[1]?.body))).toEqual({ motivo: 'Lançamento de teste' })
    })
    expect(await screen.findByText(/Lançamento excluído/)).toBeInTheDocument()
  })

  it('quem só consulta não vê Nova receita nem Estornar, e estornada não pode ser excluída', async () => {
    let perfil = 'CONSULTA'
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) => {
      const u = String(url)
      if (u.startsWith('/api/v1/arrecadacoes?')) {
        const item = { ...receita, situacao: perfil === 'CONSULTA' ? 'REGISTRADA' : 'ESTORNADA' }
        return new Response(JSON.stringify({ itens: [item], total: 1, pagina: 0, tamanho: 20, totalValor: 0 }))
      }
      if (u === '/api/v1/usuario-atual') return new Response(JSON.stringify(usuarioTeste(perfil, 'u')))
      return new Response('[]')
    })
    const consulta = await renderizar(ReceitasPage, { rota: '/receitas' })
    expect(await screen.findByText('10/11/2026')).toBeInTheDocument()
    expect(screen.queryByText('Nova receita')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Estornar/ })).not.toBeInTheDocument()
    consulta.unmount()

    perfil = 'ADMINISTRADOR'
    await renderizar(ReceitasPage, { rota: '/receitas' })
    expect(await screen.findByText('10/11/2026')).toBeInTheDocument()
    expect(await screen.findByText('Nova receita')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Excluir/ })).not.toBeInTheDocument()
  })

  it('só o Administrador Geral altera receita lançada, com justificativa', async () => {
    let geral = false
    const envios: RequestInit[] = []
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
      const u = String(url)
      if (u.startsWith('/api/v1/arrecadacoes?')) {
        return new Response(JSON.stringify({ itens: [{ ...receita, versao: 'Arrecadacao:7:3' }], total: 1, pagina: 0, tamanho: 20, totalValor: 0 }))
      }
      if (u === '/api/v1/usuario-atual') return new Response(JSON.stringify(usuarioTeste('ADMINISTRADOR', 'a', { administradorGeral: geral })))
      if (u === '/api/v1/arrecadacoes/7' && init?.method === 'PUT') {
        envios.push(init)
        return (init.headers as Record<string, string>)['X-GRP-Liberar']
          ? new Response(JSON.stringify(receita))
          : new Response(JSON.stringify({ detail: 'Esta receita já foi lançada.', liberar: 'RECEITA_LANCADA', regra: 'Alteração de receita já lançada' }), { status: 422 })
      }
      return new Response('[]')
    })
    const comum = await renderizar(ReceitasPage, { rota: '/receitas' })
    expect(await screen.findByRole('button', { name: /Excluir/ })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Alterar/ })).not.toBeInTheDocument()
    comum.unmount()

    geral = true
    await renderizar(ReceitasPage, { rota: '/receitas' })
    await fireEvent.click(await screen.findByRole('button', { name: /Alterar/ }))
    const valor = await screen.findByLabelText(/Valor \(R\$\)/)
    expect(valor).toHaveValue('1.234,56')
    await fireEvent.update(valor, '1.300,00')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar alteração' }))
    await fireEvent.update(await screen.findByLabelText(/Justificativa/), 'Valor digitado errado')
    await fireEvent.click(screen.getByRole('button', { name: /Liberar/ }))
    expect(await screen.findByText('Receita alterada.')).toBeInTheDocument()
    expect(envios).toHaveLength(2)
    expect(JSON.parse(String(envios[1]?.body))).toMatchObject({ valor: 1300, competencia: 11, numeroDocumento: 'D1' })
    expect(envios[1]?.headers).toMatchObject({ 'X-GRP-Versao': 'Arrecadacao:7:3', 'X-GRP-Liberar': 'RECEITA_LANCADA' })
  })
})
