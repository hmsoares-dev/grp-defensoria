import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar, usuarioTeste } from '../../test/renderizar'
import AbaAtestes from './AbaAtestes.vue'
import AbaResponsaveis from './AbaResponsaveis.vue'
import AbaSancoes from './AbaSancoes.vue'
import { glosaDaFaixa, lerNumero } from './fiscalizacao'

const responsaveis = [
  {
    id: 1, papel: 'GESTOR', descricaoPapel: 'Gestor', substituto: false, nome: 'Ana Gestora', identificacao: '111',
    centroCusto: null, atoDesignacao: 'Portaria 1/2026', dataInicio: '2026-01-01', dataPublicacao: null, dataFim: '2026-05-31',
    vigente: false, alteradoEm: '2026-06-01T10:00:00Z', alteradoPor: 'op',
  },
  {
    id: 2, papel: 'GESTOR', descricaoPapel: 'Gestor', substituto: false, nome: 'Bruno Gestor', identificacao: '222',
    centroCusto: null, atoDesignacao: 'Portaria 9/2026', dataInicio: '2026-06-01', dataPublicacao: null, dataFim: null,
    vigente: true, alteradoEm: '2026-06-01T10:00:00Z', alteradoPor: 'op',
  },
]

const imr = {
  glosaMaximaPercentual: 5,
  descontoMultaFaturamento: true,
  indicadores: [
    { id: 7, nome: 'Postos cobertos', finalidade: null, meta: '≥ 95%', formaAfericao: null, unidadeMedida: '%', ativo: true,
      faixas: [{ de: 95, ate: null, percentualGlosa: 0 }, { de: 90, ate: 94.9999, percentualGlosa: 2 }, { de: null, ate: 89.9999, percentualGlosa: 5 }],
      alteradoEm: '2026-12-01T10:00:00Z', alteradoPor: 'op' },
    { id: 8, nome: 'Chamados no prazo', finalidade: null, meta: '≥ 95%', formaAfericao: null, unidadeMedida: '%', ativo: true,
      faixas: [{ de: 95, ate: null, percentualGlosa: 0 }, { de: null, ate: 94.9999, percentualGlosa: 4 }],
      alteradoEm: '2026-12-01T10:00:00Z', alteradoPor: 'op' },
  ],
}

const processoComMulta = {
  id: 30, processoAdministrativo: '2026/0012345', formaCobrancaMulta: 'DESCONTO_PAGAMENTO', valorMulta: 1200,
  valorDescontado: 700, saldoMulta: 500, situacaoMulta: 'A_RECOLHER',
}

function simular(posts: { url: string; corpo: unknown }[], perfil = 'OPERADOR', processos: unknown[] = []) {
  vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
    const u = String(url)
    if (init?.method === 'POST' || init?.method === 'PUT') {
      posts.push({ url: u, corpo: JSON.parse(String(init.body)) })
      return new Response(JSON.stringify({ id: 50 }), { status: 201 })
    }
    if (u.includes('usuario-atual')) return new Response(JSON.stringify(usuarioTeste(perfil, 'op')))
    if (u.includes('/responsaveis')) return new Response(JSON.stringify(responsaveis))
    if (u.includes('/imr')) return new Response(JSON.stringify(imr))
    if (u.includes('/processos-sancionatorios')) return new Response(JSON.stringify(processos))
    return new Response('[]')
  })
}

/** Abre a lista de um q-select sem pesquisa. */
async function abrirLista(campo: HTMLElement) {
  await fireEvent.click(campo.closest('.q-field')!.querySelector('.q-field__control')!)
}

describe('fiscalização do contrato', () => {
  afterEach(() => vi.restoreAllMocks())

  it('lê números e acha a faixa do IMR', () => {
    expect(lerNumero('92,5')).toBe(92.5)
    expect(lerNumero('1.234,5678')).toBe(1234.5678)
    expect(lerNumero('abc')).toBeNaN()
    expect(glosaDaFaixa(imr.indicadores[0]!.faixas, 92)).toBe(2)
    expect(glosaDaFaixa(imr.indicadores[0]!.faixas, 99)).toBe(0)
  })

  it('separa os designados hoje do histórico e avisa a falta de fiscal', async () => {
    simular([])
    await renderizar(AbaResponsaveis, { props: { contratoId: 3 } })
    expect(await screen.findByText('Bruno Gestor')).toBeInTheDocument()
    expect(screen.queryByText('Ana Gestora')).not.toBeInTheDocument()
    expect(screen.getByText(/Sem fiscal designado hoje/)).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: /designações anteriores/ }))
    expect(await screen.findByText('Ana Gestora')).toBeInTheDocument()
    expect(screen.getByText('01/01/2026 a 31/05/2026')).toBeInTheDocument()
  })

  it('calcula a glosa do IMR com o limite e envia o ateste', async () => {
    const posts: { url: string; corpo: unknown }[] = []
    simular(posts)
    await renderizar(AbaAtestes, { props: { contratoId: 3 } })
    await fireEvent.click(await screen.findByRole('button', { name: /Atestar fatura/ }))
    const dialogo = await screen.findByRole('dialog', { name: /Atestar fatura/ })
    await fireEvent.update(within(dialogo).getByLabelText('Mês do serviço *'), '11/2026')
    await fireEvent.update(within(dialogo).getByLabelText('Número *'), 'NF 881')
    await fireEvent.update(within(dialogo).getByLabelText('Valor do documento (R$) *'), '10.000,00')
    const resultados = within(dialogo).getAllByLabelText('Resultado (%)')
    await fireEvent.update(resultados[0]!, '92')
    await fireEvent.update(resultados[1]!, '80')
    // 2% + 4% = 6%, limitado a 5% => R$ 500,00
    expect(await within(dialogo).findByText(/limitada à glosa máxima/)).toBeInTheDocument()
    expect(within(dialogo).getByText('R$ 9.500,00')).toBeInTheDocument()
    await fireEvent.click(within(dialogo).getByRole('button', { name: 'Salvar rascunho' }))
    await waitFor(() => expect(posts).toHaveLength(1))
    expect(posts[0]!.url).toContain('/contratos/3/atestes')
    expect(posts[0]!.corpo).toMatchObject({
      competencia: '2026-11-01', numeroDocumento: 'NF 881', valorDocumento: 10000, glosaAdicional: 0,
      resultados: [{ indicadorId: 7, resultado: 92 }, { indicadorId: 8, resultado: 80 }],
    })
  })

  it('lança o desconto da multa e deixa a Direção atestar sem designação', async () => {
    const posts: { url: string; corpo: unknown }[] = []
    simular(posts, 'DIRETOR_CONTRATOS', [processoComMulta])
    await renderizar(AbaAtestes, { props: { contratoId: 3 } })
    await fireEvent.click(await screen.findByRole('button', { name: /Atestar fatura/ }))
    const dialogo = await screen.findByRole('dialog', { name: /Atestar fatura/ })
    expect(await within(dialogo).findByText(/falta lançar/)).toBeInTheDocument()
    await fireEvent.update(within(dialogo).getByLabelText('Mês do serviço *'), '12/2026')
    await fireEvent.update(within(dialogo).getByLabelText('Número *'), 'NF 950')
    await fireEvent.update(within(dialogo).getByLabelText('Valor do documento (R$) *'), '10.000,00')
    const desconto = within(dialogo).getByLabelText('Descontar (R$)')
    await fireEvent.update(desconto, '600,00')
    await fireEvent.click(within(dialogo).getByRole('button', { name: 'Salvar rascunho' }))
    expect(await within(dialogo).findByText('Saldo da multa: R$ 500,00')).toBeInTheDocument()
    await fireEvent.update(desconto, '500,00')
    expect(await within(dialogo).findByText('R$ 9.500,00')).toBeInTheDocument()
    // Escolhe "Eu, pela Direção" em quem atesta
    await abrirLista(within(dialogo).getByLabelText('Atestado por'))
    await fireEvent.click(await screen.findByText(/Eu, pela Direção/))
    await fireEvent.click(within(dialogo).getByRole('button', { name: 'Salvar rascunho' }))
    await waitFor(() => expect(posts).toHaveLength(1))
    expect(posts[0]!.corpo).toMatchObject({
      responsavelId: null, pelaDirecao: true, descontosMulta: [{ processoId: 30, valor: 500 }],
    })
  })

  it('não oferece "sem designação" a quem não é da Direção', async () => {
    simular([], 'OPERADOR')
    await renderizar(AbaAtestes, { props: { contratoId: 3 } })
    await fireEvent.click(await screen.findByRole('button', { name: /Atestar fatura/ }))
    const dialogo = await screen.findByRole('dialog', { name: /Atestar fatura/ })
    await abrirLista(within(dialogo).getByLabelText('Atestado por'))
    expect(await screen.findByText(/Bruno Gestor/)).toBeInTheDocument()
    expect(screen.queryByText(/Eu, pela Direção/)).not.toBeInTheDocument()
  })

  it('grava a previsão contratual de desconto da multa', async () => {
    const posts: { url: string; corpo: unknown }[] = []
    simular(posts)
    const contrato = { id: 3, valorOriginal: 120000, fornecedores: [] }
    await renderizar(AbaSancoes, { props: { contrato } })
    const caixa = await screen.findByRole('checkbox', { name: /prevê desconto da multa/ })
    await waitFor(() => expect(caixa).toHaveAttribute('aria-checked', 'true'))
    await fireEvent.click(caixa)
    await waitFor(() => expect(posts).toHaveLength(1))
    expect(posts[0]).toMatchObject({ url: expect.stringContaining('/contratos/3/desconto-multa'), corpo: { previsto: false } })
  })

  it('não deixa aplicar sanção sem notificar e confere o limite da multa', async () => {
    const posts: { url: string; corpo: unknown }[] = []
    simular(posts)
    const contrato = { id: 3, valorOriginal: 120000, fornecedores: [{ id: 4, documento: '73194826000102', nome: 'Limpa Tudo Ltda' }] }
    await renderizar(AbaSancoes, { props: { contrato } })
    await fireEvent.click(await screen.findByRole('button', { name: /Abrir processo/ }))
    const dialogo = await screen.findByRole('dialog', { name: /Abrir processo/ })
    await fireEvent.update(within(dialogo).getByLabelText('Fatos *'), 'Atrasos reiterados.')
    await fireEvent.click(within(dialogo).getByRole('radio', { name: 'Sanção aplicada' }))
    await fireEvent.click(within(dialogo).getByRole('button', { name: 'Salvar' }))
    expect(await within(dialogo).findByText('Notifique a contratada antes de aplicar a sanção')).toBeInTheDocument()
    expect(within(dialogo).getByText('Escolha a infração')).toBeInTheDocument()
    expect(posts).toHaveLength(0)
  })
})
