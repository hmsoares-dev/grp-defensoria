import { fireEvent, screen, waitFor } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar, respostaAdministrador } from '../../test/renderizar'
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
    expect(await screen.findByText('Use o formato 000.000.000')).toBeInTheDocument()

    await fireEvent.update(screen.getByLabelText(/Código/), '999.888.777')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByText('Código 999.888.777 incluído com sucesso.')).toBeInTheDocument()
    const post = fetch.mock.calls.find(([, init]) => init?.method === 'POST')
    expect(JSON.parse(String(post?.[1]?.body))).toEqual({ codigo: '999.888.777', descricao: 'Convênio X' })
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
