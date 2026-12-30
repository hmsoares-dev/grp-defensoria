import { fireEvent, screen, waitFor } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar, usuarioTeste } from '../../test/renderizar'
import { moduloDaRota, telasDoModulo } from '../inicio/modulos'
import AparelhoPage from './AparelhoPage.vue'
import AparelhosPage from './AparelhosPage.vue'
import { type Aparelho, type DetalheAparelho, type DetalheLicenca, type Entrega, formatarLinha } from './equipamentos'
import LicencaPage from './LicencaPage.vue'
import { LISTAS_EQUIPAMENTOS } from './listas'
import MeusTermosPage from './MeusTermosPage.vue'
import { type CampoTipo, exibirValor, itensDeTipos, naFrase, type PeriodoCampo, type TipoEquipamento } from './tipos'
import TiposEquipamentoPage from './TiposEquipamentoPage.vue'

afterEach(() => vi.restoreAllMocks())

const ENTREGA: Entrega = {
  id: 7, responsavel: 'Ana Lima', matricula: '123', cargo: null, unidadeId: 1, unidadeNome: 'Unidade Centro', dataEntrega: '2026-01-10', linha: '11912345678',
  acessorios: 'Carregador', estado: 'Novo', sei: null, observacao: null, termoRecebimento: 'TERMO DE RECEBIMENTO\nEu, Ana Lima', termoRecebimentoEstado: { situacao: 'A_ENVIAR', falta: 'ATRASADO', envio: null, podeEnviar: true }, desfecho: null,
  dataDevolucao: null, recebedor: null, acessoriosDevolvidos: null, estadoDevolucao: null, seiDevolucao: null, observacaoDevolucao: null,
  termoDevolucao: null, termoDevolucaoEstado: null, envios: [], registradoPor: 'rui', versao: 'EntregaAparelho:7:0',
}
function aparelho(id: number, modelo: string, extra: Partial<Aparelho> = {}): Aparelho {
  return {
    id, tipoId: 1, modelo, imei: `35000000000000${id}`, imei2: null, linha: null, operadora: null, operadoraNome: null, patrimonio: null, contrato: null,
    observacao: null, situacao: 'DISPONIVEL', motivoSituacao: null, atual: null, faltaTermo: null, valores: {}, ...extra,
  }
}
const EM_USO = aparelho(1, 'Galaxy A55', { situacao: 'EM_USO', linha: '11912345678', atual: ENTREGA, faltaTermo: 'ATRASADO' })
const LIVRE = aparelho(2, 'Moto G')
const BAIXADO = aparelho(3, 'Antigo', { situacao: 'BAIXADO' })

const listas = LISTAS_EQUIPAMENTOS.map((l) => ({
  codigo: l.lista, modulo: 'Licenças e equipamentos', nome: l.rotulo, descricao: '', numerica: false,
  itens: [{ codigo: 'X', periodos: [{ id: 1, descricao: `Item de ${l.rotulo}`, inicio: '2000-01-01', fim: null, motivo: '', motivoFim: null, registradoPor: 'x' }] }],
}))

const periodo = { id: 1, inicio: '2000-01-01', fim: null, motivo: 'x', motivoFim: null, registradoPor: 'migracao' }
const campo = (id: number, formato: CampoTipo['formato'], nome: string, extra: Partial<PeriodoCampo> = {}): CampoTipo => ({
  id, formato, usado: false, periodos: [{ ...periodo, nome, obrigatorio: false, unico: false, noTermo: true, ordem: id, opcoes: [], ...extra }],
})
const CELULAR: TipoEquipamento = { id: 1, usado: true, periodos: [{ ...periodo, nome: 'Telefone celular', plural: 'Celulares', usaImei: true, usaLinha: true }], campos: [] }
const NOTEBOOK: TipoEquipamento = {
  id: 3, usado: false, periodos: [{ ...periodo, nome: 'Notebook', plural: 'Notebooks', usaImei: false, usaLinha: false }],
  campos: [campo(12, 'NUMERO', 'Memória (GB)'), campo(11, 'TEXTO', 'Número de série', { obrigatorio: true, unico: true }), campo(13, 'TEXTO', 'Antigo', { fim: '2001-01-01' })],
}
const TIPOS = { podeAlterar: true, tipos: [CELULAR, NOTEBOOK] }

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
    if (u === '/tipos-equipamento') return new Response(JSON.stringify(TIPOS))
    return new Response(JSON.stringify(respostas[u] ?? []))
  })
  return enviados
}

describe('módulo Licenças e equipamentos', () => {
  it('tem licenças, termos e um item por tipo, e as listas ficam em Tabelas', () => {
    expect(moduloDaRota('/equipamentos/tipos/3')).toBe('equipamentos')
    expect(telasDoModulo('equipamentos').map((t) => t.rotulo)).toEqual(['Licenças', 'Termos', 'Celulares', 'Modems'])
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
  const LISTA = { '/equipamentos/aparelhos?tipo=1': [EM_USO, LIVRE, BAIXADO] }

  it('acha pela linha digitada de qualquer jeito e filtra pelo termo que falta', async () => {
    api('CONSULTA', LISTA)
    await renderizar(AparelhosPage, { props: { tipoId: 1 } })
    expect(await screen.findByText('Moto G')).toBeInTheDocument()
    expect(screen.queryByText('Antigo')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Incluir telefone celular/ })).not.toBeInTheDocument()
    await fireEvent.update(screen.getByLabelText('Pesquisar'), '(11) 91234')
    await waitFor(() => expect(screen.queryByText('Moto G')).not.toBeInTheDocument())
    expect(screen.getByText('Galaxy A55')).toBeInTheDocument()
    await fireEvent.update(screen.getByLabelText('Pesquisar'), '')
    await fireEvent.click(screen.getByRole('button', { name: /1\s*Termo a assinar/ }))
    await waitFor(() => expect(screen.queryByText('Moto G')).not.toBeInTheDocument())
    expect(screen.getByText('Atrasado')).toBeInTheDocument()
  })

  it('o formulário diz o que falta antes de enviar', async () => {
    const enviados = api('GESTOR', LISTA)
    await renderizar(AparelhosPage, { props: { tipoId: 1 } })
    await fireEvent.click(await screen.findByRole('button', { name: /Incluir telefone celular/ }))
    await fireEvent.click(await screen.findByRole('button', { name: 'Salvar' }))
    expect(await screen.findByText('Preencha: modelo, IMEI.')).toBeInTheDocument()
    expect(enviados).toHaveLength(0)
  })
})

describe('página do celular', () => {
  const comAna: DetalheAparelho = { aparelho: EM_USO, entregas: [ENTREGA], versao: 'Aparelho:1:3' }

  it('ao entregar, mostra o termo pronto', async () => {
    const enviados = api('GESTOR', { '/equipamentos/aparelhos/1': { aparelho: aparelho(1, 'Galaxy A55'), entregas: [], versao: 'Aparelho:1:0' } }, comAna)
    await renderizar(AparelhoPage, { props: { id: 1 } })
    await fireEvent.click(await screen.findByRole('button', { name: 'Entregar' }))
    await fireEvent.update(await screen.findByLabelText('Responsável *'), 'Ana Lima')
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
    await renderizar(AparelhoPage, { props: { id: 1 } })
    await fireEvent.click(await screen.findByRole('button', { name: 'Registrar a devolução' }))
    await fireEvent.click(await screen.findByRole('button', { name: 'Salvar' }))
    expect(await screen.findByText('Informe quem recebeu o equipamento.')).toBeInTheDocument()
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
    await renderizar(AparelhoPage, { props: { id: 1 } })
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

describe('tipos de equipamento', () => {
  it('cada tipo em uso vira um item do menu', () => {
    const fora: TipoEquipamento = { ...NOTEBOOK, id: 4, periodos: [{ ...NOTEBOOK.periodos[0], fim: '2020-01-01' }] }
    expect(itensDeTipos([CELULAR, NOTEBOOK, fora]).map((i) => i.rotulo)).toEqual(['Celulares', 'Notebooks'])
    // encerrado, mas ainda com equipamento: continua à vista
    expect(itensDeTipos([{ ...fora, usado: true }])).toHaveLength(1)
    expect([naFrase('Telefone celular'), naFrase('TV')]).toEqual(['telefone celular', 'TV'])
    expect([exibirValor('NUMERO', '1024.5'), exibirValor('DATA', '2028-01-31'), exibirValor('SIM_NAO', 'NAO')]).toEqual(['1024,5', '31/01/2028', 'Não'])
  })

  it('o formulário mostra os campos do tipo, na ordem, e não pede IMEI', async () => {
    const enviados = api('GESTOR', { '/equipamentos/aparelhos?tipo=3': [] }, { aparelho: { id: 9 } })
    await renderizar(AparelhosPage, { props: { tipoId: 3 } })
    await fireEvent.click(await screen.findByRole('button', { name: /Incluir notebook/ }))
    expect(await screen.findByLabelText('Memória (GB)')).toBeInTheDocument()
    expect(screen.queryByLabelText('IMEI *')).not.toBeInTheDocument()
    expect(screen.queryByLabelText('Antigo')).not.toBeInTheDocument()
    await fireEvent.update(screen.getByLabelText('Modelo *'), 'Latitude')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))
    expect(await screen.findByText('Preencha: Número de série.')).toBeInTheDocument()
    await fireEvent.update(screen.getByLabelText('Número de série *'), 'S1')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))
    await waitFor(() => expect(enviados[0]).toMatchObject({ corpo: { tipoId: 3, modelo: 'Latitude', valores: { 11: 'S1', 12: null } } }))
  })

  it('em Tabelas, inclui um campo na próxima posição do tipo escolhido', async () => {
    const enviados = api('ADMINISTRADOR', {}, NOTEBOOK)
    await renderizar(TiposEquipamentoPage)
    await fireEvent.click(await screen.findByRole('button', { name: 'Ver campos: Notebook' }))
    expect(await screen.findByText('Obrigatório, Não pode repetir, Aparece no termo')).toBeInTheDocument()
    // já usado por algum equipamento: não oferece excluir
    expect(screen.queryByRole('button', { name: 'Excluir: Telefone celular' })).not.toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: 'Incluir campo' }))
    await fireEvent.update(await screen.findByLabelText('Nome *'), 'Cor')
    await fireEvent.update(screen.getByLabelText('Motivo *'), 'Pedido da área')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))
    await waitFor(() => expect(enviados[0]).toMatchObject({ url: '/tipos-equipamento/3/campos', corpo: { formato: 'TEXTO', nome: 'Cor', ordem: 14, noTermo: true } }))
  })
})

describe('assinatura do termo', () => {
  it('a área gestora envia para a pessoa, já escolhida pelo nome', async () => {
    const enviado = { ...ENTREGA, termoRecebimentoEstado: { situacao: 'AGUARDANDO', falta: 'PENDENTE', podeEnviar: false, envio: { nome: 'Ana Lima', login: 'ana.lima', enviadoEm: '2026-01-10T12:00:00Z' } } }
    const enviados = api('GESTOR', {
      '/equipamentos/aparelhos/1': { aparelho: EM_USO, entregas: [ENTREGA], versao: 'Aparelho:1:3' },
      '/equipamentos/destinatarios': [{ login: 'ana.lima', nome: 'Ana Lima' }, { login: 'rui', nome: 'Rui' }],
    }, { aparelho: EM_USO, entregas: [enviado], versao: 'Aparelho:1:3' })
    await renderizar(AparelhoPage, { props: { id: 1 } })
    await fireEvent.click(await screen.findByRole('button', { name: 'Termo de recebimento' }))
    const enviar = await screen.findByRole('button', { name: 'Enviar para assinatura' })
    await waitFor(() => expect(enviar).toBeEnabled())
    await fireEvent.click(enviar)
    await fireEvent.click(await screen.findByRole('button', { name: 'Enviar' }))
    await waitFor(() => expect(enviados[0]).toMatchObject({ url: '/equipamentos/entregas/7/termos/RECEBIMENTO/envio', corpo: { login: 'ana.lima' } }))
    expect(await screen.findByText(/Enviado para Ana Lima \(ana.lima\)/)).toBeInTheDocument()
  })

  it('a pessoa só assina depois de marcar que leu', async () => {
    const termo = {
      id: 5, termo: 'RECEBIMENTO', nome: 'Ana Lima', login: 'ana.lima', equipamento: 'notebook Latitude', texto: 'TERMO\nEu, Ana Lima', situacao: 'AGUARDANDO',
      enviadoEm: '2026-01-10T12:00:00Z', enviadoPor: 'rui', respondidoEm: null, motivo: null, assinatura: null,
    }
    const enviados = api('NENHUM', { '/meus-termos': { semLogin: false, termos: [termo] } })
    await renderizar(MeusTermosPage)
    await fireEvent.click(await screen.findByRole('button', { name: 'Ler e assinar: notebook Latitude' }))
    await fireEvent.click(await screen.findByRole('button', { name: 'Assinar' }))
    expect(await screen.findByText(/marque que leu e concorda/)).toBeInTheDocument()
    expect(enviados).toHaveLength(0)
    await fireEvent.click(screen.getByRole('checkbox', { name: 'Li o termo e concordo com ele.' }))
    await fireEvent.click(screen.getByRole('button', { name: 'Assinar' }))
    await waitFor(() => expect(enviados[0]).toMatchObject({ url: '/meus-termos/5/assinatura', corpo: { concordo: true } }))
  })
})
