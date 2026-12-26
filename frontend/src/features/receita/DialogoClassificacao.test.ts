import { fireEvent, screen, waitFor } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar, respostaAdministrador, usuarioTeste } from '../../test/renderizar'
import TabelaClassificacao from './TabelaClassificacao.vue'

const fontes = [{ id: 1, codigo: '001.001.001', descricao: 'TESOURO DO ESTADO GERAL' }]
const props = { titulo: 'Fontes de recurso', caminho: '/fontes-recurso', tipo: 'fonte' }

describe('Adicionar na tabela de classificação', () => {
  afterEach(() => vi.restoreAllMocks())

  it('abre o pop-up, valida o código e salva a nova fonte', async () => {
    const fetch = vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
      const admin = respostaAdministrador(url)
      if (admin) return admin
      if (init?.method === 'POST') {
        return new Response(JSON.stringify({ id: 2, codigo: '999.888.777', descricao: 'CONVÊNIO X' }), { status: 201 })
      }
      return new Response(JSON.stringify(fontes))
    })
    await renderizar(TabelaClassificacao, { props })
    await screen.findByText('001.001.001')

    await fireEvent.click(screen.getByRole('button', { name: /Adicionar/ }))
    expect(await screen.findByText('Adicionar fonte de recurso')).toBeInTheDocument()

    await fireEvent.update(screen.getByLabelText(/Código/), '99')
    await fireEvent.update(screen.getByLabelText(/Descrição/), 'Convênio X')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))
    expect(await screen.findByText('Use o formato 0.000.00')).toBeInTheDocument()

    await fireEvent.update(screen.getByLabelText(/Código/), '999.888.777')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByText('Código 999.888.777 incluído com sucesso.')).toBeInTheDocument()
    const post = fetch.mock.calls.find(([, init]) => init?.method === 'POST')
    expect(JSON.parse(String(post?.[1]?.body))).toEqual({ codigo: '999.888.777', descricao: 'Convênio X', ativa: true })
  })

  it('altera uma fonte existente, com os dados já preenchidos', async () => {
    const fetch = vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
      const admin = respostaAdministrador(url)
      if (admin) return admin
      if (init?.method === 'PUT') return new Response(JSON.stringify({ ...fontes[0], descricao: 'TESOURO' }))
      return new Response(JSON.stringify(fontes))
    })
    await renderizar(TabelaClassificacao, { props })

    await fireEvent.click(await screen.findByRole('button', { name: 'Alterar 001.001.001' }))
    expect(await screen.findByText('Alterar fonte de recurso')).toBeInTheDocument()
    expect(screen.getByLabelText(/Código/)).toHaveValue('001.001.001')
    expect(screen.queryByLabelText(/Vale a partir de/)).not.toBeInTheDocument()
    await fireEvent.update(screen.getByLabelText(/Descrição/), 'TESOURO')
    await fireEvent.click(screen.getByRole('checkbox', { name: /Ativa/ }))
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))
    expect(await screen.findByText('Informe o motivo')).toBeInTheDocument()
    await fireEvent.update(screen.getByLabelText(/Vale a partir de/), '2099-01-01')
    await fireEvent.update(screen.getByLabelText(/Motivo ou norma/), 'Portaria 1')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByText('Código 001.001.001 alterado com sucesso.')).toBeInTheDocument()
    const put = fetch.mock.calls.find(([, init]) => init?.method === 'PUT')
    expect(put?.[0]).toBe('/api/v1/fontes-recurso/1')
    expect(JSON.parse(String(put?.[1]?.body))).toEqual({ codigo: '001.001.001', descricao: 'TESOURO', ativa: false, aPartirDe: '2099-01-01', motivo: 'Portaria 1' })
  })

  it('pede confirmação para excluir e mostra o motivo quando o registro está em uso', async () => {
    const motivo = 'A fonte 001.001.001 não pode ser excluída, porque já é usada em: lançamentos de receita.'
    const fetch = vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
      const admin = respostaAdministrador(url)
      if (admin) return admin
      if (init?.method === 'DELETE') return new Response(JSON.stringify({ detail: motivo }), { status: 422 })
      return new Response(JSON.stringify(fontes))
    })
    await renderizar(TabelaClassificacao, { props })

    await fireEvent.click(await screen.findByRole('button', { name: 'Excluir 001.001.001' }))
    await screen.findByText('Excluir a fonte 001.001.001?')
    expect(fetch.mock.calls.some(([, init]) => init?.method === 'DELETE')).toBe(false)
    await fireEvent.click(screen.getByRole('button', { name: 'Excluir' }))
    expect(await screen.findByText(motivo)).toBeInTheDocument()
  })

  it('mostra o histórico de nomes e cancela a mudança marcada', async () => {
    const periodo = { motivo: 'Portaria.', registradoPor: 'ana' }
    const comHistorico = [
      {
        id: 1,
        codigo: '1.500.10',
        descricao: 'Recursos não Vinculados de Impostos',
        nomenclaturas: [
          { id: 3, codigo: '1.500.11', descricao: 'Nome futuro', inicio: '2099-01-01', fim: null, ...periodo },
          { id: 2, codigo: '1.500.10', descricao: 'Recursos não Vinculados de Impostos', inicio: '2026-01-01', fim: '2098-12-31', ...periodo },
          { id: 1, codigo: '150.010.001', descricao: 'TESOURO - GERAL', inicio: '2000-01-01', fim: '2025-12-31', ...periodo },
        ],
      },
    ]
    const fetch = vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) =>
      respostaAdministrador(url) ?? new Response(JSON.stringify(init?.method === 'DELETE' ? comHistorico[0] : comHistorico)),
    )
    await renderizar(TabelaClassificacao, { props })
    expect(await screen.findByText('Ativa. Muda para 1.500.11 em 01/01/2099')).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: 'Histórico 1.500.10' }))
    expect(await screen.findByText('01/01/2000 a 31/12/2025')).toBeInTheDocument()
    expect(screen.getByText('150.010.001')).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: 'Cancelar mudança' }))
    await waitFor(() =>
      expect(fetch.mock.calls.find(([, init]) => init?.method === 'DELETE')?.[0]).toBe('/api/v1/fontes-recurso/1/mudanca-marcada'),
    )
  })

  it('quem só consulta não vê Alterar nem Excluir', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) =>
      String(url).endsWith('/usuario-atual')
        ? new Response(JSON.stringify(usuarioTeste('AUDITORIA')))
        : new Response(JSON.stringify(fontes)),
    )
    await renderizar(TabelaClassificacao, { props })
    await screen.findByText('001.001.001')
    expect(screen.queryByRole('button', { name: /Alterar|Excluir|Adicionar/ })).not.toBeInTheDocument()
  })

  it('mostra a mensagem do servidor quando o código já existe', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
      const admin = respostaAdministrador(url)
      if (admin) return admin
      if (init?.method === 'POST') {
        return new Response(JSON.stringify({ detail: 'Já existe fonte de recurso com o código 001.001.001.' }), {
          status: 422,
        })
      }
      return new Response(JSON.stringify(fontes))
    })
    await renderizar(TabelaClassificacao, { props })
    await screen.findByText('001.001.001')

    await fireEvent.click(screen.getByRole('button', { name: /Adicionar/ }))
    await screen.findByText('Adicionar fonte de recurso')
    await fireEvent.update(screen.getByLabelText(/Código/), '001.001.001')
    await fireEvent.update(screen.getByLabelText(/Descrição/), 'Repetida')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))

    await waitFor(() =>
      expect(screen.getByRole('alert')).toHaveTextContent('Já existe fonte de recurso com o código 001.001.001.'),
    )
    expect(screen.getByText('Adicionar fonte de recurso')).toBeInTheDocument()
  })
})
