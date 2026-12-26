import { fireEvent, screen, waitFor } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar, usuarioTeste } from '../../test/renderizar'
import AbaAndamento from './AbaAndamento.vue'

const processo = {
  resumo: { id: 3, fase: 'ENCERRADA', situacao: 'HOMOLOGADA' },
  sequencia: [
    { fase: 'PREPARATORIA', nome: 'Preparatória' },
    { fase: 'DIVULGACAO', nome: 'Divulgação' },
    { fase: 'HOMOLOGACAO', nome: 'Homologação' },
    { fase: 'ENCERRADA', nome: 'Encerrada' },
  ],
  proximasFases: [],
  historico: [],
  pendencias: [],
  foraDaMedia: 50,
  itens: [],
  versao: 'p:3:1',
}

describe('AbaAndamento', () => {
  afterEach(() => vi.restoreAllMocks())

  it('só o Administrador Geral reabre licitação encerrada', async () => {
    let geral = false
    const fetch = vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) =>
      String(url).endsWith('/usuario-atual')
        ? new Response(
            JSON.stringify({ ...usuarioTeste('ADMINISTRADOR', 'a', { administradorGeral: geral }), acessos: { licitacoes: 'COMPLETO' } }),
          )
        : new Response(JSON.stringify(processo)),
    )
    const comum = await renderizar(AbaAndamento, { props: { processo } })
    await waitFor(() => expect(fetch).toHaveBeenCalled())
    expect(screen.getByText('Homologada')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Reabrir processo/ })).not.toBeInTheDocument()
    comum.unmount()

    geral = true
    await renderizar(AbaAndamento, { props: { processo } })
    await fireEvent.click(await screen.findByRole('button', { name: /Reabrir processo/ }))
    const reabrir = await screen.findByRole('button', { name: 'Reabrir' })
    expect(reabrir).toBeDisabled()
    await fireEvent.update(screen.getByLabelText(/Motivo/), 'Recurso provido')
    await fireEvent.click(reabrir)
    await waitFor(() => {
      const envio = fetch.mock.calls.find(([u]) => String(u).endsWith('/processos/3/fase/volta'))
      expect(JSON.parse(String(envio?.[1]?.body))).toEqual({ fase: 'HOMOLOGACAO', observacao: 'Recurso provido' })
    })
  })
})
