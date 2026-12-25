import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { afterEach, expect, it, vi } from 'vitest'
import { renderizar, usuarioTeste } from '../../test/renderizar'
import AbaAtestesDespesa from './AbaAtestesDespesa.vue'

afterEach(() => vi.restoreAllMocks())

it('atesta a fatura da despesa com o nome e o cargo de quem atesta', async () => {
  const posts: { url: string; corpo: unknown }[] = []
  vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
    const u = String(url)
    if (init?.method === 'POST') {
      posts.push({ url: u, corpo: JSON.parse(String(init.body)) })
      return new Response(JSON.stringify({ id: 5, versao: 'Ateste:5:0' }), { status: u.endsWith('/atestes') ? 201 : 200 })
    }
    if (u.includes('usuario-atual')) return new Response(JSON.stringify(usuarioTeste('OPERADOR', 'op')))
    if (u.endsWith('/execucao')) return new Response(JSON.stringify({ faturas: [] }))
    return new Response('[]')
  })
  await renderizar(AbaAtestesDespesa, { props: { base: '/despesas-sem-contrato/3' } })
  await fireEvent.click(await screen.findByRole('button', { name: /Atestar fatura/ }))
  const d = within(await screen.findByRole('dialog', { name: 'Atestar fatura' }))
  await fireEvent.update(d.getByLabelText('Mês *'), '01/2026')
  await fireEvent.update(d.getByLabelText('Número *'), '77')
  await fireEvent.update(d.getByLabelText(/Valor do documento/), '800,00')
  await fireEvent.update(d.getByLabelText('Glosa (R$)'), '50,00')
  await fireEvent.click(d.getByRole('button', { name: 'Salvar e atestar' }))
  expect(await d.findByText('Informe quem atesta')).toBeInTheDocument()
  expect(d.getByText('Informe o motivo')).toBeInTheDocument()
  expect(d.getByText(/750,00/)).toBeInTheDocument()
  expect(posts).toHaveLength(0)

  await fireEvent.update(d.getByLabelText(/Atestado por/), 'Rosa Dias, Diretora')
  await fireEvent.update(d.getByLabelText(/Motivo da glosa/), 'Entrega parcial')
  await fireEvent.click(d.getByRole('button', { name: 'Salvar e atestar' }))
  await waitFor(() => expect(posts).toHaveLength(2))
  expect(posts[0]).toMatchObject({
    url: '/api/v1/despesas-sem-contrato/3/atestes',
    corpo: { competencia: '2026-01-01', valorDocumento: 800, glosaAdicional: 50, atestante: 'Rosa Dias, Diretora' },
  })
  expect(posts[1].url).toBe('/api/v1/despesas-sem-contrato/3/atestes/5/atestado')
})
