import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar, usuarioTeste } from '../../test/renderizar'
import AbaAditivos from './AbaAditivos.vue'

const contrato = {
  id: 9,
  situacao: 'EM_EXECUCAO',
  valorOriginal: 100000,
  valorAtual: 130000,
  dataFinal: '2026-12-31',
  dataFinalAtual: '2027-12-31',
  indiceReajuste: { id: 21, descricao: 'IPCA/IBGE' },
}

const aditivos = {
  valorOriginal: 100000,
  acrescimos: 30000,
  supressoes: 0,
  reajustes: 0,
  valorAtual: 130000,
  percentualAcrescimos: 30,
  percentualSupressoes: 0,
  limiteAcrescimo: 25,
  acimaDoLimite: true,
  dataFinal: '2026-12-31',
  dataFinalAtual: '2027-12-31',
  itens: [
    {
      id: 1, especie: 'ADITIVO', nome: '1º Termo Aditivo', tipoAditivo: { id: 5, descricao: 'Prorrogação do prazo contratual' },
      indiceReajuste: null, percentualIndice: null, valor: 30000, percentualSobreOriginal: 30, dataAssinatura: '2026-12-10',
      dataPublicacao: null, dataInicioVigencia: '2027-01-01', prazoVigencia: 12, unidadePrazo: 'MESES', dataFinal: '2027-12-31',
      comGarantia: false, garantiaPercentual: null, garantiaValor: null, garantiaModalidade: null,
      garantiaDataRecebimento: null, garantiaDataDevolucao: null, observacao: null,
      alteradoEm: '2026-12-18T10:00:00Z', alteradoPor: 'operador',
    },
  ],
}

describe('AbaAditivos', () => {
  afterEach(() => vi.restoreAllMocks())

  function simular(posts: unknown[]) {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
      const u = String(url)
      if (init?.method === 'POST') {
        posts.push(JSON.parse(String(init.body)))
        return new Response(JSON.stringify({ id: 2 }), { status: 201 })
      }
      if (u.includes('/aditivos')) return new Response(JSON.stringify(aditivos))
      if (u.includes('tipo=TIPO_ADITIVO')) return new Response(JSON.stringify([{ id: 5, tipo: 'TIPO_ADITIVO', descricao: 'Supressão de valor', ativo: true }]))
      if (u.includes('tipo=INDICE_REAJUSTE')) return new Response(JSON.stringify([{ id: 21, tipo: 'INDICE_REAJUSTE', descricao: 'IPCA/IBGE', ativo: true }]))
      if (u.includes('usuario-atual')) return new Response(JSON.stringify(usuarioTeste('OPERADOR', 'op')))
      return new Response('[]')
    })
  }

  it('mostra o resumo, o aviso dos 25% e sugere o valor do reajuste', async () => {
    const posts: unknown[] = []
    simular(posts)
    await renderizar(AbaAditivos, { props: { contrato } })

    expect(await screen.findByText('1º Termo Aditivo')).toBeInTheDocument()
    expect(screen.getByText(/acima do limite de 25%/)).toBeInTheDocument()
    expect(screen.getByText('01/01/2027 a 31/12/2027')).toBeInTheDocument()
    // Operador não exclui
    expect(screen.queryByRole('button', { name: /Excluir/ })).not.toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: /Incluir reajuste/ }))
    const dialogo = await screen.findByRole('dialog', { name: /Incluir/ })
    expect(within(dialogo).getByLabelText('Nome *')).toHaveValue('1º Reajuste')
    await fireEvent.update(within(dialogo).getByLabelText('Percentual (%) *'), '4,5')
    expect(await within(dialogo).findByText('R$ 5.850,00')).toBeInTheDocument()
    await fireEvent.click(within(dialogo).getByRole('button', { name: 'Usar este valor' }))
    await fireEvent.click(within(dialogo).getByRole('button', { name: 'Salvar' }))
    await waitFor(() => expect(posts).toHaveLength(1))
    expect(posts[0]).toMatchObject({ especie: 'REAJUSTE', indiceReajusteId: 21, percentualIndice: 4.5, valor: 5850, prazoVigencia: null })
  })

  it('envia supressão com valor negativo e sugere o início da prorrogação', async () => {
    const posts: unknown[] = []
    simular(posts)
    await renderizar(AbaAditivos, { props: { contrato } })
    await screen.findByText('1º Termo Aditivo')

    await fireEvent.click(screen.getByRole('button', { name: /Incluir aditivo/ }))
    const dialogo = await screen.findByRole('dialog', { name: /Incluir/ })
    expect(within(dialogo).getByLabelText('Nome *')).toHaveValue('2º Termo Aditivo')
    await fireEvent.click(within(dialogo).getByRole('button', { name: 'Salvar' }))
    expect(await within(dialogo).findByText('Informe o tipo do aditivo')).toBeInTheDocument()

    const tipo = within(dialogo).getByLabelText('Tipo do aditivo *') as HTMLInputElement
    tipo.focus()
    await fireEvent.focus(tipo)
    await fireEvent.update(tipo, 'Supres')
    await fireEvent.click(await screen.findByRole('option', { name: 'Supressão de valor' }))
    await waitFor(() => expect(screen.queryByRole('listbox')).not.toBeInTheDocument())
    await fireEvent.click(within(dialogo).getByLabelText('Supressão'))
    await fireEvent.update(within(dialogo).getByLabelText('Valor suprimido (R$) *'), '5.000,00')
    expect(within(dialogo).getByText(/5% do valor original/)).toBeInTheDocument()
    await fireEvent.click(within(dialogo).getByLabelText(/Prorroga a vigência/))
    await waitFor(() => expect(within(dialogo).getByLabelText('Início *')).toHaveValue('2028-01-01'))
    await fireEvent.update(within(dialogo).getByLabelText('Prazo *'), '6')
    expect(await within(dialogo).findByText('30/06/2028')).toBeInTheDocument()

    await fireEvent.click(within(dialogo).getByRole('button', { name: 'Salvar' }))
    await waitFor(() => expect(posts).toHaveLength(1))
    expect(posts[0]).toMatchObject({
      especie: 'ADITIVO', tipoAditivoId: 5, valor: -5000, dataInicioVigencia: '2028-01-01', prazoVigencia: 6, unidadePrazo: 'MESES',
    })
  })
})
