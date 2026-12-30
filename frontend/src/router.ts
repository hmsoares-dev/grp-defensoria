import { LISTAS_CONTROLE } from './features/controleInterno/listas'
import { LISTAS_EQUIPAMENTOS } from './features/equipamentos/listas'
import { rotaEquipamento, rotaTipo, TIPO_CELULAR, TIPO_MODEM } from './features/equipamentos/tipos'
import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import { TIPOS_APOIO, type TipoItemApoio } from './features/contratos/contratos'
import { TIPOS_DESPESA, type TipoClassificacaoDespesa } from './features/orcamento/orcamento'
import { TIPOS_APOIO as TIPOS_APOIO_IMOVEIS, type TipoApoio as TipoApoioImovel } from './features/imoveis/imoveis'
import { TIPOS_TABELA, type TipoTabela } from './features/tabelas/tabelas'
import { MODULOS, moduloDaRota } from './features/inicio/modulos'
import type { Nivel } from './features/inicio/usuario'

export const rotas: RouteRecordRaw[] = [
  { path: '/', name: 'inicio', component: () => import('./features/inicio/InicioPage.vue') },
  { path: '/perfis', name: 'perfis', component: () => import('./features/perfis/PerfisPage.vue') },
  { path: '/perfis/usuarios', name: 'usuarios', component: () => import('./features/perfis/UsuariosPage.vue') },
  { path: '/auditoria', name: 'auditoria', component: () => import('./features/auditoria/AuditoriaPage.vue') },
  { path: '/receita', name: 'painel', component: () => import('./features/receita/PainelReceitaPage.vue') },
  {
    path: '/receitas',
    name: 'receitas',
    component: () => import('./features/receita/ReceitasPage.vue'),
    props: (r) => ({ salvo: r.query.salvo === '1' }),
  },
  {
    path: '/receitas/exclusoes',
    name: 'exclusoes',
    component: () => import('./features/receita/ExclusoesPage.vue'),
  },
  { path: '/previsoes', name: 'previsoes', component: () => import('./features/previsao/PrevisoesPage.vue') },
  {
    path: '/previsoes/cadastro',
    name: 'cadastro-previsao',
    component: () => import('./features/previsao/CadastroPrevisaoPage.vue'),
    // a API só aceita previsão de quem tem acesso completo à Receita
    meta: { nivel: 'COMPLETO' },
  },
  {
    path: '/cadastros/fechamento-meses',
    name: 'fechamento-meses',
    component: () => import('./features/previsao/FechamentoMesesPage.vue'),
  },
  {
    path: '/previsoes/comparativo',
    name: 'comparativo',
    component: () => import('./features/previsao/ComparativoPage.vue'),
  },
  {
    path: '/receitas/nova',
    name: 'nova-receita',
    component: () => import('./features/receita/NovaReceitaPage.vue'),
    meta: { nivel: 'EDICAO' },
  },
]

// ---------- Módulo de Orçamento ----------
rotas.push(
  { path: '/orcamento', redirect: '/orcamento/loa' },
  { path: '/orcamento/loa', name: 'loas', component: () => import('./features/orcamento/LoasPage.vue') },
  {
    path: '/orcamento/loa/importar',
    name: 'importar-loa',
    component: () => import('./features/orcamento/ImportarLoaPage.vue'),
  },
  {
    path: '/orcamento/loa/:exercicio(\\d{4})',
    name: 'loa',
    component: () => import('./features/orcamento/LoaPage.vue'),
    props: (r) => ({ exercicio: Number(r.params.exercicio) }),
  },
  // Cadastro da POS (proposta da Defensoria) e da PLOA (projeto do Governo), cada uma na sua tela
  ...(['pos', 'ploa'] as const).map((etapa) => ({
    path: `/orcamento/${etapa}`,
    name: etapa,
    component: () => import('./features/orcamento/EtapaPage.vue'),
    props: (r: { query: Record<string, unknown> }) => ({
      etapa,
      exercicioInicial: r.query.exercicio ? Number(r.query.exercicio) : undefined,
    }),
  })),
  // Importação da POS (PDF ou Excel) e da PLOA (PDF)
  ...(['pos', 'ploa'] as const).map((etapa) => ({
    path: `/orcamento/${etapa}/importar`,
    name: `importar-${etapa}`,
    component: () => import('./features/orcamento/ImportarPropostaPage.vue'),
    props: (r: { query: Record<string, unknown> }) => ({
      etapa,
      exercicioInicial: r.query.exercicio ? Number(r.query.exercicio) : undefined,
    }),
  })),
  // POS (proposta da Defensoria) e PLOA (projeto do Governo) comparadas com a LOA aprovada
  {
    path: '/orcamento/propostas',
    name: 'propostas',
    component: () => import('./features/orcamento/PropostasPage.vue'),
    props: (r) => ({ exercicioInicial: r.query.exercicio ? Number(r.query.exercicio) : undefined }),
  },
  // Execução orçamentária: saldo das dotações, créditos adicionais e remanejamentos
  { path: '/orcamento/saldos', name: 'saldos-dotacoes', component: () => import('./features/orcamento/SaldoDotacoesPage.vue') },
  { path: '/orcamento/alteracoes', name: 'alteracoes', component: () => import('./features/orcamento/AlteracoesPage.vue') },
  {
    path: '/orcamento/alteracoes/nova',
    name: 'nova-alteracao',
    component: () => import('./features/orcamento/AlteracaoPage.vue'),
    props: (r) => ({ exercicioNovo: r.query.exercicio ? Number(r.query.exercicio) : undefined }),

    meta: { nivel: 'EDICAO' },
  },
  {
    path: '/orcamento/alteracoes/:id(\\d+)',
    name: 'alteracao',
    component: () => import('./features/orcamento/AlteracaoPage.vue'),
    props: (r) => ({ id: Number(r.params.id) }),
  },
  ...(Object.entries(TIPOS_DESPESA) as [TipoClassificacaoDespesa, (typeof TIPOS_DESPESA)[TipoClassificacaoDespesa]][]).map(
    ([tipo, c]) => ({
      path: c.rota,
      component: () => import('./features/orcamento/TabelaClassificacaoDespesa.vue'),
      props: { tipo },
    }),
  ),
)

// ---------- Módulo Plano de Contratações Anual ----------
rotas.push(
  { path: '/pca/demandas', name: 'demandas', component: () => import('./features/pca/DemandasPage.vue') },
  // Sem meta.nivel: quem só registra demandas (perfil Requisitante) também usa esta tela.
  { path: '/pca/demandas/nova', name: 'nova-demanda', component: () => import('./features/pca/DemandaPage.vue') },
  {
    path: '/pca/demandas/:id(\\d+)',
    name: 'demanda',
    component: () => import('./features/pca/DemandaPage.vue'),
    props: (r) => ({ id: Number(r.params.id) }),
  },
  { path: '/pca', name: 'pcas', component: () => import('./features/pca/PcasPage.vue') },
  {
    path: '/pca/planos/:id(\\d+)',
    name: 'pca',
    component: () => import('./features/pca/PcaPage.vue'),
    props: (r) => ({ id: Number(r.params.id) }),
  },
)

// ---------- Módulo Licitações ----------
rotas.push(
  { path: '/licitacoes', name: 'licitacoes', component: () => import('./features/licitacoes/PainelLicitacoesPage.vue') },
  { path: '/licitacoes/processos', name: 'processos', component: () => import('./features/licitacoes/ProcessosPage.vue') },
  {
    path: '/licitacoes/processos/novo',
    name: 'novo-processo',
    component: () => import('./features/licitacoes/ProcessoPage.vue'),
    meta: { nivel: 'EDICAO' },
  },
  {
    path: '/licitacoes/processos/:id(\\d+)',
    name: 'processo',
    component: () => import('./features/licitacoes/ProcessoPage.vue'),
    props: (r) => ({ id: Number(r.params.id) }),
  },
  { path: '/licitacoes/pncp', name: 'pncp', component: () => import('./features/licitacoes/PncpPage.vue') },
)

// ---------- Módulo de Contratos ----------
rotas.push(
  { path: '/contratos', name: 'contratos', component: () => import('./features/contratos/ContratosPage.vue') },
  { path: '/contratos/novo', name: 'novo-contrato', component: () => import('./features/contratos/ContratoPage.vue'), meta: { nivel: 'EDICAO' } },
  {
    path: '/contratos/:id(\\d+)',
    name: 'contrato',
    component: () => import('./features/contratos/ContratoPage.vue'),
    props: (r) => ({ id: Number(r.params.id) }),
  },
  {
    path: '/contratos/:id(\\d+)/atestes/:atesteId(\\d+)/historico',
    name: 'historico-ateste',
    component: () => import('./features/contratos/HistoricoAtestePage.vue'),
    props: (r) => ({ id: Number(r.params.id), atesteId: Number(r.params.atesteId) }),
  },
  {
    path: '/contratos/fornecedores',
    name: 'fornecedores',
    component: () => import('./features/contratos/FornecedoresPage.vue'),
  },
  ...(Object.entries(TIPOS_APOIO) as [TipoItemApoio, (typeof TIPOS_APOIO)[TipoItemApoio]][]).map(([tipo, c]) => ({
    path: c.rota,
    component: () => import('./features/contratos/TabelaApoio.vue'),
    props: { tipo },
  })),
)

// ---------- Módulo de Atas de Registro de Preço ----------
rotas.push(
  { path: '/atas', name: 'atas', component: () => import('./features/atas/AtasPage.vue') },
  { path: '/atas/nova', name: 'nova-ata', component: () => import('./features/atas/AtaPage.vue'), meta: { nivel: 'EDICAO' } },
  {
    path: '/atas/:id(\\d+)',
    name: 'ata',
    component: () => import('./features/atas/AtaPage.vue'),
    props: (r) => ({ id: Number(r.params.id) }),
  },
)

// ---------- Módulo Despesa sem contrato ----------
rotas.push(
  { path: '/despesas', name: 'despesas', component: () => import('./features/despesas/DespesasPage.vue') },
  { path: '/despesas/nova', name: 'nova-despesa', component: () => import('./features/despesas/DespesaPage.vue'), meta: { nivel: 'EDICAO' } },
  {
    path: '/despesas/:id(\\d+)',
    name: 'despesa',
    component: () => import('./features/despesas/DespesaPage.vue'),
    props: (r) => ({ id: Number(r.params.id) }),
  },
)

// ---------- Módulo de Frota ----------
rotas.push(
  { path: '/frota', name: 'painel-frota', component: () => import('./features/frota/PainelFrotaPage.vue') },
  { path: '/frota/atestados', name: 'atestados-frota', component: () => import('./features/frota/AtestadosPage.vue') },
  {
    path: '/frota/atestados/:id(\\d+)',
    name: 'atestado-frota',
    component: () => import('./features/frota/AtestadoPage.vue'),
    props: (r) => ({ id: Number(r.params.id) }),
  },
  { path: '/frota/veiculos', name: 'veiculos-frota', component: () => import('./features/frota/VeiculosPage.vue') },
  { path: '/frota/manutencoes', name: 'manutencoes-frota', component: () => import('./features/frota/ManutencoesPage.vue') },
  { path: '/frota/unidades', name: 'unidades-frota', component: () => import('./features/frota/UnidadesPage.vue') },
  { path: '/frota/empresas', name: 'empresas-frota', component: () => import('./features/frota/EmpresasPage.vue') },
)

// ---------- Módulo de Obras ----------
rotas.push(
  { path: '/obras', name: 'obras', component: () => import('./features/obras/ObrasPage.vue') },
  { path: '/obras/nova', name: 'nova-obra', component: () => import('./features/obras/ObraPage.vue'), meta: { nivel: 'EDICAO' } },
  { path: '/obras/painel', name: 'painel-obras', component: () => import('./features/obras/PainelObrasPage.vue') },
  {
    path: '/obras/:id(\\d+)',
    name: 'obra',
    component: () => import('./features/obras/ObraPage.vue'),
    props: (r) => ({ id: Number(r.params.id) }),
  },
  {
    path: '/obras/atualizacao-semestral',
    name: 'atualizacao-semestral',
    component: () => import('./features/obras/AtualizacaoSemestralPage.vue'),
  },
)

// ---------- Módulo Unidades da Defensoria ----------
rotas.push(
  { path: '/unidades', component: () => import('./features/unidades/UnidadesPage.vue') },
  { path: '/unidades/regionais', component: () => import('./features/unidades/UnidadesPage.vue'), props: { regionais: true } },
  {
    path: '/unidades/:id(\\d+)',
    component: () => import('./features/unidades/UnidadePage.vue'),
    props: (r) => ({ id: Number(r.params.id) }),
  },
)

// ---------- Módulo Licenças e equipamentos ----------
rotas.push(
  { path: '/equipamentos', component: () => import('./features/equipamentos/LicencasPage.vue') },
  {
    path: '/equipamentos/licencas/:id(\\d+)',
    component: () => import('./features/equipamentos/LicencaPage.vue'),
    props: (r) => ({ id: Number(r.params.id) }),
  },
  { path: '/equipamentos/termos', component: () => import('./features/equipamentos/TermosPage.vue') },
  {
    path: '/equipamentos/tipos/:id(\\d+)',
    component: () => import('./features/equipamentos/AparelhosPage.vue'),
    props: (r) => ({ tipoId: Number(r.params.id) }),
  },
  {
    path: '/equipamentos/aparelhos/:id(\\d+)',
    component: () => import('./features/equipamentos/AparelhoPage.vue'),
    props: (r) => ({ id: Number(r.params.id) }),
  },
  // endereços antigos (antes dos tipos em Tabelas)
  { path: '/equipamentos/celulares', redirect: rotaTipo(TIPO_CELULAR) },
  { path: '/equipamentos/modems', redirect: rotaTipo(TIPO_MODEM) },
  { path: '/equipamentos/:antigo(celulares|modems)/:id(\\d+)', redirect: (r) => rotaEquipamento(Number(r.params.id)) },
  // fora de módulo: quem recebe um termo pode não ter perfil no GRP
  { path: '/meus-termos', component: () => import('./features/equipamentos/MeusTermosPage.vue') },
)

// ---------- Módulo Controle Interno ----------
rotas.push(
  { path: '/controle-interno', component: () => import('./features/controleInterno/RegistrosPage.vue'), props: { especie: 'APONTAMENTO' } },
  { path: '/controle-interno/pedidos', component: () => import('./features/controleInterno/RegistrosPage.vue'), props: { especie: 'PEDIDO' } },
  {
    path: '/controle-interno/registros/:id(\\d+)',
    component: () => import('./features/controleInterno/RegistroPage.vue'),
    props: (r) => ({ id: Number(r.params.id) }),
  },
  { path: '/controle-interno/processos', component: () => import('./features/controleInterno/ProcessosPage.vue') },
  {
    path: '/controle-interno/processos/:id(\\d+)',
    component: () => import('./features/controleInterno/ProcessoPage.vue'),
    props: (r) => ({ id: Number(r.params.id) }),
  },
  { path: '/controle-interno/prestacao-contas', component: () => import('./features/controleInterno/PrestacoesPage.vue') },
  {
    path: '/controle-interno/prestacao-contas/:id(\\d+)',
    component: () => import('./features/controleInterno/PrestacaoPage.vue'),
    props: (r) => ({ id: Number(r.params.id) }),
  },
)

// ---------- Módulo de Imóveis ----------
rotas.push(
  { path: '/portal-fornecedor', component: () => import('./features/portalFornecedor/EnviosRecebidosPage.vue') },
  { path: '/portal-fornecedor/documentos', component: () => import('./features/portalFornecedor/DocumentosContratosPage.vue') },
  { path: '/portal-fornecedor/acessos', component: () => import('./features/portalFornecedor/AcessosPage.vue') },
  { path: '/imoveis', name: 'painel-imoveis', component: () => import('./features/imoveis/PainelImoveisPage.vue') },
  { path: '/imoveis/pesquisa', name: 'imoveis', component: () => import('./features/imoveis/ImoveisPage.vue') },
  { path: '/imoveis/novo', name: 'novo-imovel', component: () => import('./features/imoveis/ImovelPage.vue'), meta: { nivel: 'EDICAO' } },
  {
    path: '/imoveis/:id(\\d+)',
    name: 'imovel',
    component: () => import('./features/imoveis/ImovelPage.vue'),
    props: (r) => ({ id: Number(r.params.id) }),
  },
  ...(Object.entries(TIPOS_APOIO_IMOVEIS) as [TipoApoioImovel, (typeof TIPOS_APOIO_IMOVEIS)[TipoApoioImovel]][]).map(([tipo, c]) => ({
    path: c.rota,
    component: () => import('./features/imoveis/ApoioImoveisPage.vue'),
    props: { tipo },
  })),
)

// ---------- Módulo Tabelas (só Administrador) ----------
// Naturezas, fontes, classificações do orçamento e listas de apoio de contratos também ficam aqui.
rotas.push(
  { path: '/tabelas', redirect: '/tabelas/unidades-gestoras' },
  {
    path: '/tabelas/unidades-gestoras',
    name: 'unidades-gestoras',
    component: () => import('./features/tabelas/UnidadesGestorasPage.vue'),
  },
  {
    path: '/tabelas/naturezas-receita',
    component: () => import('./features/receita/TabelaClassificacao.vue'),
    props: { titulo: 'Naturezas de receita', caminho: '/naturezas-receita', tipo: 'natureza' },
  },
  {
    path: '/tabelas/fontes-recurso',
    component: () => import('./features/receita/TabelaClassificacao.vue'),
    props: { titulo: 'Fontes de recurso', caminho: '/fontes-recurso', tipo: 'fonte' },
  },
  { path: '/tabelas/filtros-receita', component: () => import('./features/tabelas/FiltrosReceitaPage.vue') },
  { path: '/tabelas/plano-contas', component: () => import('./features/tabelas/ContasPage.vue') },
  { path: '/tabelas/periodos-vigencia', component: () => import('./features/tabelas/PeriodosVigenciaPage.vue') },
  { path: '/tabelas/dias-sem-expediente', component: () => import('./features/tabelas/DiasSemExpedientePage.vue') },
  { path: '/tabelas/retencao-impostos', component: () => import('./features/tabelas/RetencaoImpostosPage.vue') },
  { path: '/tabelas/copia-seguranca', component: () => import('./features/tabelas/CopiaSegurancaPage.vue') },
  { path: '/tabelas/regras-sistema', component: () => import('./features/tabelas/RegrasSistemaPage.vue') },
  { path: '/tabelas/listas-sistema', component: () => import('./features/tabelas/ListasSistemaPage.vue') },
  {
    path: '/tabelas/tipos-documento-pagamento',
    component: () => import('./features/tabelas/ListasSistemaPage.vue'),
    props: { lista: 'DOCUMENTO_PAGAMENTO' },
  },
  {
    path: '/tabelas/tipos-unidade',
    component: () => import('./features/tabelas/ListasSistemaPage.vue'),
    props: { lista: 'TIPO_UNIDADE' },
  },
  {
    path: '/tabelas/documentos-portal',
    component: () => import('./features/tabelas/ListasSistemaPage.vue'),
    props: { lista: 'DOCUMENTO_PORTAL' },
  },
  ...[...LISTAS_CONTROLE, ...LISTAS_EQUIPAMENTOS].map((l) => ({
    path: `/tabelas/${l.rota}`,
    component: () => import('./features/tabelas/ListasSistemaPage.vue'),
    props: { lista: l.lista },
  })),
  { path: '/tabelas/tipos-equipamento', component: () => import('./features/equipamentos/TiposEquipamentoPage.vue') },
  { path: '/tabelas/assinatura-ar', component: () => import('./features/tabelas/AssinantesArPage.vue') },
  { path: '/tabelas/substituicao-ar', component: () => import('./features/tabelas/SubstituicoesArPage.vue') },
  ...(Object.entries(TIPOS_TABELA) as [TipoTabela, (typeof TIPOS_TABELA)[TipoTabela]][]).map(([tipo, c]) => ({
    path: c.rota,
    component: () => import('./features/tabelas/TabelaSimplesPage.vue'),
    props: { tipo },
  })),
  // as Unidades e as regionais dos imóveis foram para o módulo Unidades da Defensoria
  { path: '/tabelas/unidades-defensoria', redirect: '/unidades' },
  { path: '/tabelas/imoveis/regionais', redirect: '/unidades/regionais' },
  // endereços antigos (antes de as tabelas irem para o módulo Tabelas)
  { path: '/cadastros/naturezas', redirect: '/tabelas/naturezas-receita' },
  { path: '/cadastros/fontes', redirect: '/tabelas/fontes-recurso' },
  { path: '/orcamento/cadastros/:tabela', redirect: (r) => `/tabelas/${r.params.tabela}` },
  {
    path: '/contratos/cadastros/:tabela',
    redirect: (r) => `/tabelas/${r.params.tabela}`,
  },
)

// ---------- Endereço que não existe (sempre a última rota) ----------
rotas.push({
  path: '/:pathMatch(.*)*',
  name: 'nao-encontrada',
  component: () => import('./paginas/NaoEncontradaPage.vue'),
  meta: { titulo: 'Página não encontrada' },
})

declare module 'vue-router' {
  interface RouteMeta {
    /** Título da aba do navegador; sem ele, vale o nome do módulo da rota. */
    titulo?: string
    /**
     * Nível mínimo no módulo da rota para abrir a tela (telas de inclusão). Sem ele, basta ver o módulo.
     * Quem não tem o nível vê "Acesso não permitido" (App.vue); a API confere de novo.
     */
    nivel?: Nivel
  }
}

/** Título da aba: "<tela ou módulo> · GRP". */
export function tituloDaRota(caminho: string, titulo?: string): string {
  const modulo = moduloDaRota(caminho)
  const nome = titulo ?? (modulo ? MODULOS[modulo].nome : caminho === '/' ? 'Início' : null)
  return nome ? `${nome} · GRP` : 'GRP · Defensoria Pública de SP'
}

export const router = createRouter({ history: createWebHistory(), routes: rotas })

router.afterEach((to) => {
  document.title = tituloDaRota(to.path, to.meta.titulo)
})
