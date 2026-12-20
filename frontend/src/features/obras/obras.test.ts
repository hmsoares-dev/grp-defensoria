import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar } from '../../test/renderizar'
import { moduloDaRota } from '../inicio/modulos'
import AbaAudesp from './AbaAudesp.vue'
import AbaPlanilha from './AbaPlanilha.vue'
import AtualizacaoSemestralPage from './AtualizacaoSemestralPage.vue'
import FormularioObra from './FormularioObra.vue'
import ObrasPage from './ObrasPage.vue'
import {
  agruparPorEtapa,
  dadosDaObra,
  nomeDoArquivo,
  type Obra,
  parametrosObra,
  rotuloReferencia,
  situacaoEncerrada,
  situacaoParalisada,
  urlArquivoAudesp,
} from './obras'

const contrato = {
  id: 10,
  unidadeGestoraId: 1,
  unidadeGestoraCodigo: '420101',
  unidadeGestoraNome: 'DEFENSORIA GERAL',
  ugComCodigosAudesp: true,
  numeroAno: '3501/2026',
  processo: '2026/0014587',
  situacao: 'VIGENTE',
  objeto: 'Reforma da unidade Santana',
  formaContratacao: 'Licitação',
  numeroLicitacao: '12/2026',
  valorOriginal: 1_000_000,
  valorAtual: 1_200_000,
  dataAssinatura: '2026-03-10',
  dataInicioVigencia: '2026-03-10',
  dataFinal: '2027-03-09',
  dataFinalAtual: '2027-03-09',
  fornecedores: [{ tipoPessoa: 'JURIDICA' as const, documento: '11222333000181', nome: 'Construtora Exemplo Ltda' }],
}

const situacao = {
  id: 3,
  codigo: 39,
  descricao: 'Paralisada - deficiências/insuficiências do projeto básico',
  grupo: 'PARALISADA',
  dataSituacao: '2026-08-01',
  dataParalisacao: '2026-07-20',
  motivo: null,
  criadoEm: '2026-08-01T12:00:00Z',
  criadoPor: 'maria',
}

const obra: Obra = {
  id: 7,
  nome: 'Reforma da Unidade Santana',
  contrato,
  situacaoAtual: situacao as Obra['situacaoAtual'],
  grupo: 'PARALISADA',
  categoria: 7,
  tipoObjeto: 19,
  tipoContrato: 1,
  codigoContratoAudesp: '0123456789012320000152026',
  codigoEditalAudesp: '012345678901231000102026',
  itensLicitacao: '1',
  numeroParcelas: null,
  valorParcela: null,
  subcontratadaTipoPessoa: null,
  subcontratadaDocumento: null,
  subcontratadaNome: null,
  fonteRecursoAudesp: 1,
  areaAtuacao: null,
  tipoObraServico: 102,
  regimeExecucao: 1,
  remanescente: false,
  codigoEditalRemanescente: null,
  licencaAmbiental: false,
  dataInicioObra: '2026-04-01',
  prazoExecucaoDias: 180,
  dataPrevistaTermino: '2026-09-27',
  responsavelTecnico: null,
  artRrt: null,
  observacao: null,
  enderecos: [{ municipioAudesp: 7107, municipioNome: 'São Paulo', descricao: 'Rua Voluntários da Pátria, 1000', latitude: -23.5, longitude: -46.62 }],
  licencas: [],
  criadoEm: '2026-04-01T12:00:00Z',
  criadoPor: 'maria',
  alteradoEm: '2026-04-01T12:00:00Z',
  alteradoPor: 'maria',
}

const dominios = {
  categoria: [
    { codigo: 7, descricao: 'Obras' },
    { codigo: 9, descricao: 'Serviços de Engenharia' },
  ],
  tipoObjeto: [{ codigo: 19, descricao: 'Outras obras e serviços de engenharia' }],
  tipoContrato: [{ codigo: 1, descricao: 'Contrato (termo inicial)' }],
  regimeExecucao: [{ codigo: 1, descricao: 'Empreitada por preço unitário' }],
  areaAtuacao: [],
  tipoObraServico: [
    { codigo: 102, descricao: 'Obras - reforma' },
    { codigo: 201, descricao: 'Serviços de engenharia - manutenção' },
  ],
  situacaoObra: [{ codigo: 10, descricao: 'Em execução' }],
  fonteRecurso: [{ codigo: 1, descricao: 'Tesouro' }],
}

const resumo = {
  id: 7,
  nome: obra.nome,
  categoria: { codigo: 7, descricao: 'Obras' },
  tipoObraServico: { codigo: 102, descricao: 'Obras - reforma' },
  contrato,
  situacaoAtual: situacao,
  grupo: 'PARALISADA',
  local: 'Rua Voluntários da Pátria, 1000',
}

function usuario(perfil: string) {
  return new Response(JSON.stringify({ login: 'x', perfis: [perfil], modulos: [], telaInicial: {} }))
}

describe('Obras', () => {
  afterEach(() => vi.restoreAllMocks())

  it('regras simples: filtros, semestre, situações e nome do arquivo', () => {
    expect(parametrosObra({ texto: ' santana ', situacao: 'PARALISADA', unidadeGestoraId: null })).toBe(
      '?texto=santana&situacao=PARALISADA',
    )
    expect(rotuloReferencia('2026-06')).toBe('1º semestre de 2026')
    expect(rotuloReferencia('2026-12')).toBe('2º semestre de 2026')
    expect(situacaoParalisada(39)).toBe(true)
    expect(situacaoParalisada(20)).toBe(false)
    expect(situacaoEncerrada(90)).toBe(true)
    expect(urlArquivoAudesp(7, 'AJUSTE', '')).toBe('/obras/7/audesp/arquivo?documento=AJUSTE')
    expect(urlArquivoAudesp(7, 'ATUALIZACAO_SEMESTRAL', '2026-12')).toBe(
      '/obras/7/audesp/arquivo?documento=ATUALIZACAO_SEMESTRAL&referencia=2026-12',
    )
    expect(nomeDoArquivo("attachment; filename*=UTF-8''audesp-ajuste.json")).toBe('audesp-ajuste.json')
    expect(nomeDoArquivo('attachment; filename="a.zip"')).toBe('a.zip')
    expect(moduloDaRota('/obras/7')).toBe('obras')
    expect(dadosDaObra(obra).enderecos[0]?.latitude).toBe(-23.5)
  })

  it('lista as obras com a situação atual e pesquisa', async () => {
    const urls: string[] = []
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) => {
      const u = String(url)
      urls.push(u)
      if (u.startsWith('/api/v1/obras')) return new Response(JSON.stringify([resumo]))
      return new Response('[]')
    })
    await renderizar(ObrasPage)

    expect(await screen.findByText('Reforma da Unidade Santana')).toBeInTheDocument()
    expect(screen.getByText('3501/2026')).toBeInTheDocument()
    expect(screen.getByText('Construtora Exemplo Ltda')).toBeInTheDocument()
    expect(screen.getAllByText('Paralisada').length).toBeGreaterThan(0)

    await fireEvent.update(screen.getByLabelText('Obra, contrato, processo ou contratada'), 'santana')
    await fireEvent.click(screen.getByRole('button', { name: /Pesquisar/ }))
    await waitFor(() => expect(urls.some((u) => u.includes('texto=santana'))).toBe(true))
  })

  it('nova obra: escolhe o contrato e envia os dados do Audesp', async () => {
    const chamadas: { url: string; metodo: string; corpo: unknown }[] = []
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
      const u = String(url)
      const metodo = init?.method ?? 'GET'
      chamadas.push({ url: u, metodo, corpo: init?.body ? JSON.parse(String(init.body)) : null })
      if (u.startsWith('/api/v1/obras/dominios')) return new Response(JSON.stringify(dominios))
      if (u.startsWith('/api/v1/obras/contratos-disponiveis')) return new Response(JSON.stringify([contrato]))
      if (u === '/api/v1/obras' && metodo === 'POST') return new Response(JSON.stringify(obra), { status: 201 })
      return new Response('[]')
    })
    const r = await renderizar(FormularioObra)

    await fireEvent.click(await screen.findByRole('button', { name: 'Escolher contrato 3501/2026' }))
    expect(screen.getByLabelText(/Nome da obra/)).toHaveValue('Reforma da unidade Santana')

    await fireEvent.update(screen.getByLabelText(/Endereço ou descrição do local/), 'Rua Voluntários da Pátria, 1000')
    // Coordenadas coladas juntas do mapa, no campo da latitude
    await fireEvent.update(screen.getByLabelText('Latitude'), '-23.5, -46.62')
    expect(screen.getByLabelText('Longitude')).toHaveValue('-46.62')
    await fireEvent.update(screen.getByLabelText('Código do contrato no Audesp'), '0123456789012320000152026')

    // Sem tipo e regime, a tela avisa antes de enviar
    await fireEvent.click(screen.getByRole('button', { name: 'Cadastrar obra' }))
    expect(await screen.findByText('Confira os campos destacados.')).toBeInTheDocument()
    expect(chamadas.some((c) => c.metodo === 'POST')).toBe(false)
    expect(r.emitted('salvo')).toBeUndefined()
  })

  it('envio ao TCE-SP: mostra pendências e libera o arquivo dos documentos prontos', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) => {
      const u = String(url)
      if (u.endsWith('/usuario-atual')) return usuario('OPERADOR')
      if (u === '/api/v1/obras/7/audesp')
        return new Response(
          JSON.stringify([
            { documento: 'AJUSTE', referencia: '', titulo: 'Ajuste (contrato 3501/2026)', pendencias: [], avisos: [], ultimoEnvio: null },
            {
              documento: 'EMPENHO',
              referencia: '2035NE00123',
              titulo: 'Empenho 2035NE00123',
              pendencias: ['Cadastre a data de assinatura do contrato.'],
              avisos: [],
              ultimoEnvio: null,
            },
          ]),
        )
      return new Response('[]')
    })
    await renderizar(AbaAudesp, { props: { obra } })

    expect(await screen.findByText('Cadastre a data de assinatura do contrato.')).toBeInTheDocument()
    expect(screen.getByText(/1/, { selector: 'strong' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Gerar arquivo: Ajuste (contrato 3501/2026)' })).toBeEnabled()
    expect(screen.getByRole('button', { name: 'Gerar arquivo: Empenho 2035NE00123' })).toBeDisabled()

    await fireEvent.click(await screen.findByRole('button', { name: 'Registrar envio: Ajuste (contrato 3501/2026)' }))
    const dialogo = await screen.findByRole('dialog', { name: /Registrar envio/ })
    expect(within(dialogo).getByLabelText(/Protocolo/)).toBeInTheDocument()
  })

  it('atualização semestral: lista as obras do semestre e registra o envio das selecionadas', async () => {
    const chamadas: { url: string; metodo: string; corpo: unknown }[] = []
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
      const u = String(url)
      const metodo = init?.method ?? 'GET'
      chamadas.push({ url: u, metodo, corpo: init?.body ? JSON.parse(String(init.body)) : null })
      if (u.endsWith('/usuario-atual')) return usuario('OPERADOR')
      if (u.startsWith('/api/v1/obras/atualizacao-semestral/envios'))
        return new Response(JSON.stringify([{ id: 1 }]))
      if (u.startsWith('/api/v1/obras/atualizacao-semestral'))
        return new Response(
          JSON.stringify([
            { obra: resumo, situacao, dataSituacao: '2026-08-01', pendencias: [], envio: null },
            {
              obra: { ...resumo, id: 8, nome: 'Obra sem código' },
              situacao: null,
              dataSituacao: '2026-12-20',
              pendencias: ['Informe o código do contrato no Audesp.'],
              envio: null,
            },
          ]),
        )
      return new Response('[]')
    })
    await renderizar(AtualizacaoSemestralPage)

    expect(await screen.findByText('Informe o código do contrato no Audesp.')).toBeInTheDocument()
    expect(chamadas.some((c) => /ano=\d{4}&mes=(6|12)/.test(c.url))).toBe(true)
    expect(screen.getByRole('checkbox', { name: 'Selecionar Obra sem código' })).toHaveAttribute('aria-disabled', 'true')

    await fireEvent.click(screen.getByRole('checkbox', { name: 'Selecionar Reforma da Unidade Santana' }))
    await fireEvent.click(screen.getByRole('button', { name: /Registrar envio \(1\)/ }))
    const dialogo = await screen.findByRole('dialog', { name: /Registrar envio/ })
    await fireEvent.update(within(dialogo).getByLabelText(/Protocolo/), 'P-123')
    await fireEvent.click(within(dialogo).getByRole('button', { name: 'Registrar' }))

    await waitFor(() => expect(chamadas.some((c) => c.metodo === 'POST')).toBe(true))
    const post = chamadas.find((c) => c.metodo === 'POST')!
    expect(post.corpo).toMatchObject({ obraIds: [7], protocolo: 'P-123' })
    expect(await screen.findByText('Envio registrado para 1 obra(s).')).toBeInTheDocument()
  })

  it('planilha orçamentária: agrupa por etapa, mostra totais e avisos e importa o arquivo', async () => {
    const item = {
      fonte: 'CPOS',
      dataBase: '2026/03',
      etapa: '1 - Serviços preliminares',
      subetapa: '1.1 - Demolições',
      codigo: '03.01.020',
      descricao: 'Demolição manual de alvenaria',
      unidade: 'm3',
      quantidade: 100,
      custoUnitario: 1000,
      custoTotal: 100000,
      bdi: 25,
      precoUnitario: 1250,
      precoTotal: 125000,
    }
    const item2 = { ...item, etapa: '2 - Estrutura', codigo: '94965', descricao: 'Concreto', custoTotal: 1500000, precoTotal: 1875000 }
    expect(agruparPorEtapa([item, item2, { ...item, codigo: 'X' }]).map((g) => [g.etapa, g.itens.length, g.precoTotal])).toEqual([
      ['1 - Serviços preliminares', 2, 250000],
      ['2 - Estrutura', 1, 1875000],
    ])

    const chamadas: { url: string; metodo: string; corpo: unknown }[] = []
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
      const u = String(url)
      const metodo = init?.method ?? 'GET'
      chamadas.push({ url: u, metodo, corpo: init?.body ?? null })
      if (u.endsWith('/usuario-atual')) return usuario('OPERADOR')
      if (u === '/api/v1/obras/7/planilha')
        return new Response(
          JSON.stringify({
            itens: [item, item2],
            custoTotal: 1600000,
            precoTotal: 2000000,
            avisos: ['O preço total da planilha (R$ 2.000.000,00) é diferente do valor inicial do contrato (R$ 1.000.000,00).'],
            exigeFaro: true,
            arquivo: 'orcamento.xlsx',
            importadaEm: '2026-12-20T06:00:00Z',
            importadaPor: 'maria',
          }),
        )
      return new Response('[]')
    })
    await renderizar(AbaPlanilha, { props: { obra } })

    expect(await screen.findByText('Demolição manual de alvenaria')).toBeInTheDocument()
    expect(screen.getByText('2 - Estrutura')).toBeInTheDocument()
    expect(screen.getByText(/o TCE-SP exige a planilha no FARO/)).toBeInTheDocument()
    expect(screen.getByText(/é diferente do valor inicial do contrato/)).toBeInTheDocument()
    expect(screen.getAllByText(/2\.000\.000,00/).length).toBeGreaterThan(0)
    expect(screen.getByRole('link', { name: /Baixar modelo/ })).toHaveAttribute('href', '/api/v1/obras/planilha-modelo')
    // Operador não exclui a planilha
    expect(screen.queryByRole('button', { name: /Excluir planilha/ })).toBeNull()
  })

  it('termo aditivo: abre os dados do termo e grava o código do Audesp', async () => {
    const chamadas: { url: string; metodo: string; corpo: unknown }[] = []
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
      const u = String(url)
      const metodo = init?.method ?? 'GET'
      chamadas.push({ url: u, metodo, corpo: init?.body ? JSON.parse(String(init.body)) : null })
      if (u.endsWith('/usuario-atual')) return usuario('OPERADOR')
      if (u === '/api/v1/obras/7/audesp')
        return new Response(
          JSON.stringify([
            {
              documento: 'TERMO_ADITIVO',
              referencia: '55',
              titulo: 'Termo aditivo 1 (1º Termo Aditivo)',
              pendencias: ['Informe o código do termo aditivo no Audesp/PNCP (botão Dados do termo).'],
              avisos: [],
              ultimoEnvio: null,
            },
          ]),
        )
      if (u === '/api/v1/obras/7/termos' && metodo === 'GET')
        return new Response(
          JSON.stringify([
            {
              aditivoId: 55,
              sequencia: 1,
              nome: '1º Termo Aditivo',
              tipo: null,
              valor: 500000,
              dataAssinatura: '2026-11-10',
              dataFinal: '2027-09-09',
              codigoTermoAudesp: null,
              numeroTermo: null,
              alteraFornecedor: false,
              alteraValorUnitario: false,
              fundamentoLegal: null,
            },
          ]),
        )
      if (u === '/api/v1/obras/7/termos/55') return new Response(JSON.stringify({ aditivoId: 55 }))
      return new Response('[]')
    })
    await renderizar(AbaAudesp, { props: { obra } })

    await fireEvent.click(await screen.findByRole('button', { name: 'Dados do termo: Termo aditivo 1 (1º Termo Aditivo)' }))
    const dialogo = await screen.findByRole('dialog', { name: /Dados do termo aditivo/ })
    expect(within(dialogo).getByLabelText('Número do termo')).toHaveValue('1')
    await fireEvent.update(within(dialogo).getByLabelText(/Código do termo/), '012345678901232000018202601')
    await fireEvent.click(within(dialogo).getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(chamadas.some((c) => c.metodo === 'PUT')).toBe(true))
    expect(chamadas.find((c) => c.metodo === 'PUT')!.corpo).toMatchObject({
      codigoTermoAudesp: '012345678901232000018202601',
      numeroTermo: '1',
      alteraFornecedor: false,
    })
  })
})
