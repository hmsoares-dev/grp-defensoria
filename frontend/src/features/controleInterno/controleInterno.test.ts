import { fireEvent, screen, waitFor } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar, usuarioTeste } from '../../test/renderizar'
import { moduloDaRota, telasDoModulo } from '../inicio/modulos'
import type { DetalhePrestacao, DetalheRegistro, Registro } from './controleInterno'
import { LISTAS_CONTROLE } from './listas'
import PrestacaoPage from './PrestacaoPage.vue'
import RegistroPage from './RegistroPage.vue'
import RegistrosPage from './RegistrosPage.vue'

afterEach(() => vi.restoreAllMocks())

function registro(id: number, titulo: string, extra: Partial<Registro> = {}): Registro {
  return {
    id, especie: 'APONTAMENTO', processoId: 1, processoNumero: 'TC-002036.989.24-2', exercicio: 2024, orgao: null, orgaoNome: null, titulo,
    descricao: 'Texto do Tribunal', tipo: 'RECOMENDACAO', tipoNome: 'Recomendação', assunto: 'PESSOAL', assuntoNome: 'Pessoal', documento: 'VOTO',
    documentoNome: 'Voto', numeroDocumento: null, dataDocumento: '2025-11-11', dataCiencia: null, prazo: null, situacaoPrazo: null, unidadeId: null,
    unidadeNome: null, responsavel: null, processoInterno: null, anteriorId: null, situacao: 'A_PROVIDENCIAR', providencias: 0, providenciasConcluidas: 0, ...extra,
  }
}
const TETO = registro(1, 'Pagamento acima do teto', { prazo: '2026-01-10', situacaoPrazo: 'VENCIDO' })
const CARGOS = registro(2, 'Cargos em comissão', { anteriorId: 9, situacao: 'EM_ANDAMENTO' })
const ANTIGO = registro(3, 'Já resolvido', { situacao: 'ATENDIDO' })

const listas = LISTAS_CONTROLE.map((l) => ({
  codigo: l.lista, modulo: 'Controle Interno', nome: l.rotulo, descricao: '', numerica: false,
  itens: [{ codigo: 'X', periodos: [{ id: 1, descricao: `Item de ${l.rotulo}`, inicio: '2000-01-01', fim: null, motivo: '', motivoFim: null, registradoPor: 'x' }] }],
}))

function api(perfil: string, respostas: Record<string, unknown>, recusa?: string) {
  const enviados: { url: string; metodo: string; corpo: unknown; versao: string | null }[] = []
  vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
    const u = String(url).replace('/api/v1', '')
    if (init?.method && init.method !== 'GET') {
      enviados.push({ url: u, metodo: init.method, corpo: JSON.parse(String(init.body ?? '{}')), versao: new Headers(init.headers).get('X-GRP-Versao') })
      return recusa ? new Response(JSON.stringify({ detail: recusa }), { status: 422 }) : new Response(JSON.stringify(Object.values(respostas)[0]))
    }
    if (u === '/usuario-atual') return new Response(JSON.stringify(usuarioTeste(perfil)))
    if (u === '/listas-sistema') return new Response(JSON.stringify({ podeAlterar: false, listas }))
    if (u === '/regras-sistema') return new Response(JSON.stringify({ podeAlterar: false, regras: [] }))
    return new Response(JSON.stringify(respostas[u] ?? []))
  })
  return enviados
}

describe('módulo Controle Interno', () => {
  it('tem as três áreas e as listas ficam em Tabelas', () => {
    expect(moduloDaRota('/controle-interno/registros/7')).toBe('controle-interno')
    expect(telasDoModulo('controle-interno').map((t) => t.rotulo)).toEqual(['Apontamentos', 'Pedidos extraordinários', 'Processos do Tribunal', 'Prestação de contas'])
    expect(telasDoModulo('tabelas').filter((t) => t.para.startsWith('/tabelas/tce-'))).toHaveLength(LISTAS_CONTROLE.length)
  })
})

describe('lista de apontamentos', () => {
  const LISTA = { '/controle-interno/registros?especie=APONTAMENTO': [TETO, CARGOS, ANTIGO] }

  it('mostra os em aberto e filtra pelos cartões', async () => {
    api('CONSULTA', LISTA)
    await renderizar(RegistrosPage, { props: { especie: 'APONTAMENTO' } })
    expect(await screen.findByText('Pagamento acima do teto')).toBeInTheDocument()
    expect(screen.queryByText('Já resolvido')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Novo apontamento' })).not.toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: /1\s*Repetem apontamento anterior/ }))
    await waitFor(() => expect(screen.queryByText('Pagamento acima do teto')).not.toBeInTheDocument())
    expect(screen.getByText('Cargos em comissão')).toBeInTheDocument()
  })

  it('o formulário diz o que falta antes de enviar', async () => {
    const enviados = api('AUDITORIA', LISTA)
    await renderizar(RegistrosPage, { props: { especie: 'APONTAMENTO' } })
    await fireEvent.click(await screen.findByRole('button', { name: /Novo apontamento/ }))
    await fireEvent.click(await screen.findByRole('button', { name: 'Salvar' }))
    expect(await screen.findByText(/^Informe o processo, o título, o que o Tribunal apontou/)).toBeInTheDocument()
    expect(enviados).toHaveLength(0)
  })
})

describe('página do apontamento', () => {
  const detalhe: DetalheRegistro = {
    registro: CARGOS, repete: registro(9, 'Cargos em 2023', { exercicio: 2023 }), repetidoPor: [],
    providencias: [{ id: 5, descricao: 'Enviar projeto de lei', responsavel: 'Gabinete', prazo: null, concluidaEm: null, situacaoPrazo: null, versao: 'Providencia:5:0' }],
    historico: [{ id: 1, situacao: 'A_PROVIDENCIAR', data: '2025-12-01', observacao: 'Cadastrado no GRP.', criadoPor: 'ana' }],
    arquivos: [], versao: 'RegistroTce:2:4',
  }
  const RESPOSTA = { '/controle-interno/registros/2': detalhe }

  it('avisa da repetição e manda a versão ao mudar a situação', async () => {
    const enviados = api('ADMINISTRADOR', RESPOSTA)
    await renderizar(RegistroPage, { props: { id: 2 } })
    expect(await screen.findByRole('link', { name: 'Cargos em 2023' })).toHaveAttribute('href', '/controle-interno/registros/9')
    await fireEvent.click(screen.getByRole('button', { name: 'Mudar a situação' }))
    await fireEvent.click(await screen.findByRole('combobox', { name: 'Nova situação *' }))
    await fireEvent.click(await screen.findByRole('option', { name: 'Atendido' }))
    await fireEvent.update(await screen.findByLabelText('Como foi resolvido? *'), 'Lei publicada')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))
    await waitFor(() => expect(enviados).toHaveLength(1))
    expect(enviados[0]).toMatchObject({
      url: '/controle-interno/registros/2/situacao', metodo: 'PUT', versao: 'RegistroTce:2:4', corpo: { situacao: 'ATENDIDO', observacao: 'Lei publicada' },
    })
  })

  it('quem só consulta não vê os botões', async () => {
    api('GESTOR', RESPOSTA)
    await renderizar(RegistroPage, { props: { id: 2 } })
    expect(await screen.findByText('Enviar projeto de lei')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Alterar|Excluir|Mudar|Anexar/ })).not.toBeInTheDocument()
  })
})

describe('prestação de contas', () => {
  const detalhe: DetalhePrestacao = {
    prestacao: {
      id: 4, exercicio: 2026, unidadeGestoraId: 1, unidadeGestora: '420001 - Defensoria', prazo: '2027-01-31', situacaoPrazo: 'VENCENDO', processoId: null,
      processoNumero: null, responsavel: null, observacao: null, enviadaEm: null, protocolo: null, motivoReabertura: null, documentos: 2, resolvidos: 1,
    },
    itens: [
      { id: 7, nome: 'Balanços', daLista: true, situacao: 'PENDENTE', responsavel: null, prazo: null, situacaoPrazo: null, observacao: null, arquivos: [], versao: 'ItemPrestacao:7:0' },
      { id: 8, nome: 'Restos a pagar', daLista: true, situacao: 'PRONTO', responsavel: 'DOF', prazo: null, situacaoPrazo: null, observacao: null, arquivos: [], versao: 'ItemPrestacao:8:1' },
    ],
    versao: 'PrestacaoContas:4:2',
  }

  it('altera o documento e mostra a recusa do envio incompleto', async () => {
    const enviados = api('ADMINISTRADOR', { '/controle-interno/prestacoes/4': detalhe }, 'Falta 1 documento.')
    await renderizar(PrestacaoPage, { props: { id: 4 } })
    expect(await screen.findByText(/Documentos resolvidos: 1 de 2/)).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: 'Registrar o envio' }))
    await fireEvent.update(await screen.findByLabelText('Protocolo ou recibo *'), 'R-1')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))
    expect(await screen.findByText('Falta 1 documento.')).toBeInTheDocument()
    expect(enviados[0]).toMatchObject({ url: '/controle-interno/prestacoes/4/envio', versao: 'PrestacaoContas:4:2', corpo: { protocolo: 'R-1' } })
  })

  it('depois de enviada, só anexa e reabre', async () => {
    api('ADMINISTRADOR', { '/controle-interno/prestacoes/4': { ...detalhe, prestacao: { ...detalhe.prestacao, enviadaEm: '2027-01-20', protocolo: 'R-1' } } })
    await renderizar(PrestacaoPage, { props: { id: 4 } })
    expect(await screen.findByText('Enviada em 20/01/2027')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Reabrir' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Registrar o envio|Excluir/ })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Anexar em Balanços' })).toBeInTheDocument()
  })
})
