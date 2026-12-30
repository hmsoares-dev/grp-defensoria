import { fireEvent, screen, waitFor } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar, usuarioTeste } from '../../test/renderizar'
import { moduloDaRota, telasDoModulo } from '../inicio/modulos'
import AparelhoPage from './AparelhoPage.vue'
import AparelhosPage from './AparelhosPage.vue'
import { type Aparelho, type DetalheAparelho, type DetalheLicenca, type Entrega, formatarLinha } from './equipamentos'
import LicencaPage from './LicencaPage.vue'
import { LISTAS_EQUIPAMENTOS } from './listas'

afterEach(() => vi.restoreAllMocks())

const ENTREGA: Entrega = {
  id: 7, responsavel: 'Ana Lima', matricula: '123', cargo: null, unidadeId: 1, unidadeNome: 'Unidade Centro', dataEntrega: '2026-01-10', linha: '11912345678',
  acessorios: 'Carregador', estado: 'Novo', sei: null, faltaSei: 'ATRASADO', observacao: null, termoRecebimento: 'TERMO DE RECEBIMENTO\nEu, Ana Lima', desfecho: null,
  dataDevolucao: null, recebedor: null, acessoriosDevolvidos: null, estadoDevolucao: null, seiDevolucao: null, faltaSeiDevolucao: null, observacaoDevolucao: null,
  termoDevolucao: null, registradoPor: 'rui', versao: 'EntregaAparelho:7:0',
}
function aparelho(id: number, modelo: string, extra: Partial<Aparelho> = {}): Aparelho {
  return {
    id, especie: 'CELULAR', modelo, imei: `35000000000000${id}`, imei2: null, linha: null, operadora: null, operadoraNome: null, patrimonio: null, contrato: null,
    observacao: null, situacao: 'DISPONIVEL', motivoSituacao: null, atual: null, faltaSei: null, ...extra,
  }
}
const EM_USO = aparelho(1, 'Galaxy A55', { situacao: 'EM_USO', linha: '11912345678', atual: ENTREGA, faltaSei: 'ATRASADO' })
const LIVRE = aparelho(2, 'Moto G')
const BAIXADO = aparelho(3, 'Antigo', { situacao: 'BAIXADO' })

const listas = LISTAS_EQUIPAMENTOS.map((l) => ({
  codigo: l.lista, modulo: 'Licenças e equipamentos', nome: l.rotulo, descricao: '', numerica: false,
  itens: [{ codigo: 'X', periodos: [{ id: 1, descricao: `Item de ${l.rotulo}`, inicio: '2000-01-01', fim: null, motivo: '', motivoFim: null, registradoPor: 'x' }] }],
}))

function api(perfil: string, respostas: Record<string, unknown>, gravado?: unknown) {
  const enviados: { url: string; metodo: string; corpo: Record<string, unknown>; versao: string | null }[] = []
  vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
    const u = String(url).replace('/api/v1', '')
    if (init?.method && init.method !== 'GET') {
      enviados.push({ url: u, metodo: init.method, corpo: JSON.parse(String(init.body ?? '{}')), versao: new Headers(init.headers).get('X-GRP-Versao') })
      return new Response(JSON.stringify(gravado ?? Object.values(respostas)[0]))
    }
    if (u === '/usuario-atual') return new Response(JSON.stringify(usuarioTeste(perfil)))
    if (u === '/listas-sistema') return new Response(JSON.stringify({ podeAlterar: false, listas }))
    return new Response(JSON.stringify(respostas[u] ?? []))
  })
  return enviados
}

describe('módulo Licenças e equipamentos', () => {
  it('tem as três telas, e as listas ficam em Tabelas', () => {
    expect(moduloDaRota('/equipamentos/celulares/7')).toBe('equipamentos')
    expect(telasDoModulo('equipamentos').map((t) => t.rotulo)).toEqual(['Licenças', 'Celulares', 'Modems'])
    expect(telasDoModulo('tabelas').filter((t) => LISTAS_EQUIPAMENTOS.some((l) => t.para === `/tabelas/${l.rota}`))).toHaveLength(LISTAS_EQUIPAMENTOS.length)
  })
  it('escreve o número da linha', () => {
    expect(formatarLinha('11912345678')).toBe('(11) 91234-5678')
    expect(formatarLinha('1133334444')).toBe('(11) 3333-4444')
    expect(formatarLinha('5511912345678')).toBe('5511912345678')
    expect(formatarLinha(null)).toBe('')
  })
})

describe('lista de celulares', () => {
  const LISTA = { '/equipamentos/aparelhos?especie=CELULAR': [EM_USO, LIVRE, BAIXADO] }

  it('acha pela linha digitada de qualquer jeito e filtra pelo termo que falta', async () => {
    api('CONSULTA', LISTA)
    await renderizar(AparelhosPage, { props: { especie: 'CELULAR' } })
    expect(await screen.findByText('Moto G')).toBeInTheDocument()
    expect(screen.queryByText('Antigo')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Novo celular/ })).not.toBeInTheDocument()
    await fireEvent.update(screen.getByLabelText('Pesquisar'), '(11) 91234')
    await waitFor(() => expect(screen.queryByText('Moto G')).not.toBeInTheDocument())
    expect(screen.getByText('Galaxy A55')).toBeInTheDocument()
    await fireEvent.update(screen.getByLabelText('Pesquisar'), '')
    await fireEvent.click(screen.getByRole('button', { name: /1\s*Termo sem nº do SEI/ }))
    await waitFor(() => expect(screen.queryByText('Moto G')).not.toBeInTheDocument())
    expect(screen.getByText('Atrasado')).toBeInTheDocument()
  })

  it('o formulário diz o que falta antes de enviar', async () => {
    const enviados = api('GESTOR', LISTA)
    await renderizar(AparelhosPage, { props: { especie: 'CELULAR' } })
    await fireEvent.click(await screen.findByRole('button', { name: /Novo celular/ }))
    await fireEvent.click(await screen.findByRole('button', { name: 'Salvar' }))
    expect(await screen.findByText('Informe o modelo e o IMEI.')).toBeInTheDocument()
    expect(enviados).toHaveLength(0)
  })
})

describe('página do celular', () => {
  const comAna: DetalheAparelho = { aparelho: EM_USO, entregas: [ENTREGA], versao: 'Aparelho:1:3' }

  it('ao entregar, mostra o termo pronto', async () => {
    const enviados = api('GESTOR', { '/equipamentos/aparelhos/1': { aparelho: aparelho(1, 'Galaxy A55'), entregas: [], versao: 'Aparelho:1:0' } }, comAna)
    await renderizar(AparelhoPage, { props: { id: 1, especie: 'CELULAR' } })
    await fireEvent.click(await screen.findByRole('button', { name: 'Entregar' }))
    await fireEvent.update(await screen.findByLabelText('Responsável pela linha *'), 'Ana Lima')
    await fireEvent.click(await screen.findByRole('button', { name: 'Item de Acessórios' }))
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))
    expect(await screen.findByText(/Eu, Ana Lima/)).toBeInTheDocument()
    expect(enviados[0]).toMatchObject({ url: '/equipamentos/aparelhos/1/entregas', metodo: 'POST', corpo: { responsavel: 'Ana Lima', acessorios: 'Item de Acessórios' } })
    const copiado = vi.fn().mockResolvedValue(undefined)
    vi.stubGlobal('navigator', Object.assign(Object.create(navigator), { clipboard: { writeText: copiado } }))
    await fireEvent.click(screen.getByRole('button', { name: 'Copiar texto' }))
    await waitFor(() => expect(copiado).toHaveBeenCalledWith(ENTREGA.termoRecebimento))
    vi.unstubAllGlobals()
  })

  it('o extravio pede a explicação e não o recebedor', async () => {
    const enviados = api('GESTOR', { '/equipamentos/aparelhos/1': comAna })
    await renderizar(AparelhoPage, { props: { id: 1, especie: 'CELULAR' } })
    await fireEvent.click(await screen.findByRole('button', { name: 'Registrar a devolução' }))
    await fireEvent.click(await screen.findByRole('button', { name: 'Salvar' }))
    expect(await screen.findByText('Informe quem recebeu o aparelho.')).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('radio', { name: 'Foi perdido, furtado ou roubado' }))
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))
    expect(await screen.findByText('Informe o que aconteceu.')).toBeInTheDocument()
    await fireEvent.update(screen.getByLabelText(/boletim de ocorrência/), 'BO 1')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))
    await waitFor(() => expect(enviados).toHaveLength(1))
    expect(enviados[0]).toMatchObject({ url: '/equipamentos/entregas/7/devolucao', metodo: 'POST', corpo: { desfecho: 'EXTRAVIADO', observacao: 'BO 1' } })
  })

  it('quem só consulta vê o termo, mas não os botões de alterar', async () => {
    api('CONSULTA', { '/equipamentos/aparelhos/1': comAna })
    await renderizar(AparelhoPage, { props: { id: 1, especie: 'CELULAR' } })
    expect(await screen.findByRole('button', { name: 'Termo de recebimento' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Alterar|Excluir|Entregar|Registrar/ })).not.toBeInTheDocument()
  })
})

describe('página da licença', () => {
  const detalhe: DetalheLicenca = {
    licenca: {
      id: 4, produto: 'Pacote de escritório', fabricante: null, tipo: 'X', tipoNome: 'Assinatura', quantidade: 3, distribuidas: 1, saldo: 2, inicio: null, fim: '2026-02-01',
      validade: 'VENCENDO', contrato: null, sei: null, observacao: null, com: ['Ana Lima'],
    },
    distribuicoes: [{
      id: 9, responsavel: 'Ana Lima', matricula: null, cargo: null, unidadeId: null, unidadeNome: null, dataEntrega: '2026-01-05', quantidade: 1, conta: 'ana@exemplo',
      sei: null, observacao: null, dataRetirada: null, motivoRetirada: null, registradoPor: 'rui', versao: 'DistribuicaoLicenca:9:0',
    }],
    versao: 'Licenca:4:1',
  }
  it('mostra o saldo e retira com a versão', async () => {
    const enviados = api('ADMINISTRADOR', { '/equipamentos/licencas/4': detalhe })
    await renderizar(LicencaPage, { props: { id: 4 } })
    expect(await screen.findByText(/de 3 contratadas/)).toBeInTheDocument()
    expect(screen.getByText('Vencendo')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Excluir' })).not.toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: 'Retirar de Ana Lima' }))
    await fireEvent.update(await screen.findByLabelText('Retirada em *'), '2026-01-20')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))
    await waitFor(() => expect(enviados).toHaveLength(1))
    expect(enviados[0]).toMatchObject({ url: '/equipamentos/licencas/distribuicoes/9/retirada', metodo: 'PUT', versao: 'DistribuicaoLicenca:9:0', corpo: { data: '2026-01-20' } })
  })
})
