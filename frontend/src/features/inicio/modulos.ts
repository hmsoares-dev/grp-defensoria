import { LISTAS_CONTROLE } from '../controleInterno/listas'
import { LISTAS_EQUIPAMENTOS } from '../equipamentos/listas'
import { TIPOS_APOIO } from '../contratos/contratos'
import { TIPOS_APOIO as TIPOS_APOIO_IMOVEIS } from '../imoveis/imoveis'
import { TIPOS_DESPESA } from '../orcamento/orcamento'
import { TIPOS_TABELA, type TipoTabela } from '../tabelas/tabelas'

export type ChaveModulo = 'receita' | 'orcamento' | 'pca' | 'licitacoes' | 'contratos' | 'atas' | 'despesas' | 'obras' | 'frota' | 'imoveis' | 'unidades' | 'portal' | 'equipamentos' | 'controle-interno' | 'tabelas' | 'perfis' | 'auditoria'

export interface ItemMenu {
  /** Identificador do atalho na tela inicial: "<módulo>.<item>". */
  id: string
  para: string
  rotulo: string
  icone: string
}

export interface Modulo {
  nome: string
  /** Nome curto na barra de módulos, quando o nome é longo. */
  curto?: string
  descricao: string
  icone: string
  inicio: string
  secoes: { titulo: string; itens: ItemMenu[] }[]
}

/** Seção do menu de Licenças e equipamentos com um item para cada tipo. */
export const SECAO_TIPOS = 'Equipamentos'

const ICONES_DESPESA: Record<string, string> = {
  FUNCAO: 'sym_r_account_tree',
  SUBFUNCAO: 'sym_r_lan',
  PROGRAMA: 'sym_r_flag',
  ACAO: 'sym_r_task_alt',
  NATUREZA: 'sym_r_category',
}

/** Item de menu de uma tabela simples do módulo Tabelas. Id do atalho: "tabelas.<rota>". */
function itemTabela(tipo: TipoTabela): ItemMenu {
  const c = TIPOS_TABELA[tipo]
  return { id: `tabelas.${c.rota.slice('/tabelas/'.length)}`, para: c.rota, rotulo: c.titulo, icone: c.icone }
}

/** Módulos do GRP, com o menu lateral de cada um. Quem enxerga cada módulo vem da API (/usuario-atual). */
export const MODULOS: Record<ChaveModulo, Modulo> = {
  receita: {
    nome: 'Receita',
    descricao: 'Previsão, arrecadação, previsto x realizado e fechamento dos meses.',
    icone: 'sym_r_payments',
    inicio: '/receita',
    secoes: [
      {
        titulo: 'Início',
        itens: [{ id: 'receita.painel', para: '/receita', rotulo: 'Painel da receita', icone: 'sym_r_dashboard' }],
      },
      {
        titulo: 'Planejamento',
        itens: [
          { id: 'receita.previsoes', para: '/previsoes', rotulo: 'Previsões do exercício', icone: 'sym_r_event_note' },
          {
            id: 'receita.comparativo',
            para: '/previsoes/comparativo',
            rotulo: 'Previsto x realizado',
            icone: 'sym_r_compare_arrows',
          },
        ],
      },
      {
        titulo: 'Execução',
        itens: [
          { id: 'receita.receitas', para: '/receitas', rotulo: 'Receitas arrecadadas', icone: 'sym_r_payments' },
          { id: 'receita.nova-receita', para: '/receitas/nova', rotulo: 'Nova receita', icone: 'sym_r_add_circle' },
        ],
      },
      {
        titulo: 'Cadastros',
        itens: [
          {
            id: 'receita.previsao',
            para: '/previsoes/cadastro',
            rotulo: 'Previsão de Receita',
            icone: 'sym_r_edit_calendar',
          },
          {
            id: 'receita.fechamento',
            para: '/cadastros/fechamento-meses',
            rotulo: 'Fechamento de meses',
            icone: 'sym_r_lock_clock',
          },
        ],
      },
    ],
  },
  orcamento: {
    nome: 'Orçamento',
    descricao: 'LOA, comparação POS/PLOA/LOA, créditos adicionais, remanejamentos e saldo das dotações.',
    icone: 'sym_r_gavel',
    inicio: '/orcamento/loa',
    secoes: [
      {
        titulo: 'Lei Orçamentária',
        itens: [
          { id: 'orcamento.loa', para: '/orcamento/loa', rotulo: 'LOA', icone: 'sym_r_gavel' },
          { id: 'orcamento.pos', para: '/orcamento/pos', rotulo: 'POS', icone: 'sym_r_request_quote' },
          { id: 'orcamento.ploa', para: '/orcamento/ploa', rotulo: 'PLOA', icone: 'sym_r_assignment' },
          { id: 'orcamento.propostas', para: '/orcamento/propostas', rotulo: 'POS, PLOA e LOA', icone: 'sym_r_compare' },
        ],
      },
      {
        titulo: 'Execução orçamentária',
        itens: [
          { id: 'orcamento.saldos', para: '/orcamento/saldos', rotulo: 'Saldo das dotações', icone: 'sym_r_account_balance_wallet' },
          {
            id: 'orcamento.alteracoes',
            para: '/orcamento/alteracoes',
            rotulo: 'Créditos e remanejamentos',
            icone: 'sym_r_swap_horiz',
          },
        ],
      },
    ],
  },
  pca: {
    nome: 'Plano de Contratações Anual',
    curto: 'PCA',
    descricao: 'Demandas das áreas e Unidades (DFD), elaboração, aprovação e publicação do PCA no PNCP.',
    icone: 'sym_r_event_note',
    inicio: '/pca',
    secoes: [
      {
        titulo: 'Plano',
        itens: [{ id: 'pca.planos', para: '/pca', rotulo: 'Planos de contratações (PCA)', icone: 'sym_r_event_note' }],
      },
      {
        titulo: 'Demandas',
        itens: [
          { id: 'pca.demandas', para: '/pca/demandas', rotulo: 'Demandas das áreas (DFD)', icone: 'sym_r_assignment' },
          { id: 'pca.nova-demanda', para: '/pca/demandas/nova', rotulo: 'Novo DFD', icone: 'sym_r_add_circle' },
        ],
      },
    ],
  },
  licitacoes: {
    nome: 'Licitações',
    descricao: 'Processos de contratação, ETP/TR, pesquisa de preços, fases da licitação e publicação no PNCP.',
    icone: 'sym_r_gavel',
    inicio: '/licitacoes',
    secoes: [
      {
        titulo: 'Início',
        itens: [{ id: 'licitacoes.painel', para: '/licitacoes', rotulo: 'Painel de contratações', icone: 'sym_r_dashboard' }],
      },
      {
        titulo: 'Contratação',
        itens: [
          { id: 'licitacoes.processos', para: '/licitacoes/processos', rotulo: 'Processos de contratação', icone: 'sym_r_gavel' },
          { id: 'licitacoes.novo-processo', para: '/licitacoes/processos/novo', rotulo: 'Novo processo', icone: 'sym_r_add_circle' },
        ],
      },
      {
        titulo: 'PNCP',
        itens: [{ id: 'licitacoes.pncp', para: '/licitacoes/pncp', rotulo: 'Integração com o PNCP', icone: 'sym_r_cloud_sync' }],
      },
    ],
  },
  contratos: {
    nome: 'Contratos',
    descricao: 'Contratos, fornecedores, gestores/fiscais, anexos e aviso de vencimento.',
    icone: 'sym_r_contract',
    inicio: '/contratos',
    secoes: [
      {
        titulo: 'Contratos',
        itens: [
          { id: 'contratos.pesquisa', para: '/contratos', rotulo: 'Pesquisa de contratos', icone: 'sym_r_search' },
          { id: 'contratos.novo', para: '/contratos/novo', rotulo: 'Novo contrato', icone: 'sym_r_add_circle' },
        ],
      },
      {
        titulo: 'Cadastros',
        itens: [
          { id: 'contratos.fornecedores', para: '/contratos/fornecedores', rotulo: 'Fornecedores', icone: 'sym_r_storefront' },
        ],
      },
    ],
  },
  atas: {
    nome: 'Atas de Registro de Preço',
    curto: 'Atas',
    descricao: 'ARPs, itens e preços registrados, consumo (pedidos) e contratos assinados a partir delas.',
    icone: 'sym_r_inventory_2',
    inicio: '/atas',
    secoes: [
      {
        titulo: 'Atas de Registro de Preço',
        itens: [
          { id: 'atas.pesquisa', para: '/atas', rotulo: 'Pesquisa de ARPs', icone: 'sym_r_search' },
          { id: 'atas.nova', para: '/atas/nova', rotulo: 'Nova ARP', icone: 'sym_r_add_circle' },
        ],
      },
    ],
  },
  despesas: {
    nome: 'Despesa sem contrato',
    curto: 'Despesas',
    descricao: 'Despesas por processo administrativo, sem contrato: empenhos, liquidação, pagamentos e anexos.',
    icone: 'sym_r_receipt_long',
    inicio: '/despesas',
    secoes: [
      {
        titulo: 'Despesa sem contrato',
        itens: [
          { id: 'despesas.pesquisa', para: '/despesas', rotulo: 'Pesquisa de despesas', icone: 'sym_r_search' },
          { id: 'despesas.nova', para: '/despesas/nova', rotulo: 'Nova despesa', icone: 'sym_r_add_circle' },
        ],
      },
    ],
  },
  obras: {
    nome: 'Obras',
    descricao: 'Obras e serviços de engenharia: cadastro, execução, recebimento e arquivos de envio ao TCE-SP (Audesp).',
    icone: 'sym_r_construction',
    inicio: '/obras',
    secoes: [
      {
        titulo: 'Obras',
        itens: [
          { id: 'obras.painel', para: '/obras/painel', rotulo: 'Painel de obras', icone: 'sym_r_dashboard' },
          { id: 'obras.pesquisa', para: '/obras', rotulo: 'Pesquisa de obras', icone: 'sym_r_search' },
          { id: 'obras.nova', para: '/obras/nova', rotulo: 'Nova obra', icone: 'sym_r_add_circle' },
        ],
      },
      {
        titulo: 'TCE-SP (Audesp)',
        itens: [
          {
            id: 'obras.atualizacao-semestral',
            para: '/obras/atualizacao-semestral',
            rotulo: 'Atualização semestral',
            icone: 'sym_r_event_repeat',
          },
        ],
      },
    ],
  },
  frota: {
    nome: 'Frota',
    descricao: 'Transporte: veículos próprios e locados, aplicativo, cartão combustível, atestados das Unidades e gastos.',
    icone: 'sym_r_directions_car',
    inicio: '/frota',
    secoes: [
      {
        titulo: 'Acompanhamento',
        itens: [
          { id: 'frota.painel', para: '/frota', rotulo: 'Painel da frota', icone: 'sym_r_dashboard' },
          { id: 'frota.atestados', para: '/frota/atestados', rotulo: 'Atestados', icone: 'sym_r_fact_check' },
          { id: 'frota.manutencoes', para: '/frota/manutencoes', rotulo: 'Revisões e reparos', icone: 'sym_r_build' },
        ],
      },
      {
        titulo: 'Cadastros',
        itens: [
          { id: 'frota.unidades', para: '/frota/unidades', rotulo: 'Unidades e serviços', icone: 'sym_r_apartment' },
          { id: 'frota.veiculos', para: '/frota/veiculos', rotulo: 'Veículos', icone: 'sym_r_directions_car' },
          { id: 'frota.empresas', para: '/frota/empresas', rotulo: 'Empresas contratadas', icone: 'sym_r_handshake' },
        ],
      },
    ],
  },
  imoveis: {
    nome: 'Imóveis',
    descricao: 'Imóveis próprios, cedidos e alugados por regional: contratos, obras, contas, AVCB, vistorias e quanto custa cada Unidade.',
    icone: 'sym_r_apartment',
    inicio: '/imoveis',
    secoes: [
      {
        titulo: 'Imóveis',
        itens: [
          { id: 'imoveis.painel', para: '/imoveis', rotulo: 'Painel de imóveis', icone: 'sym_r_dashboard' },
          { id: 'imoveis.pesquisa', para: '/imoveis/pesquisa', rotulo: 'Pesquisa de imóveis', icone: 'sym_r_search' },
          { id: 'imoveis.novo', para: '/imoveis/novo', rotulo: 'Novo imóvel', icone: 'sym_r_add_circle' },
        ],
      },
    ],
  },
  unidades: {
    nome: 'Unidades da Defensoria',
    curto: 'Unidades',
    descricao: 'Cadastro das Unidades e das Regionais: endereço, Regional, Unidades que ficam dentro de outra e histórico.',
    icone: 'sym_r_location_city',
    inicio: '/unidades',
    secoes: [
      {
        titulo: 'Unidades da Defensoria',
        itens: [
          { id: 'unidades.lista', para: '/unidades', rotulo: 'Unidades', icone: 'sym_r_location_city' },
          { id: 'unidades.regionais', para: '/unidades/regionais', rotulo: 'Regionais', icone: 'sym_r_map' },
        ],
      },
    ],
  },
  portal: {
    nome: 'Portal do fornecedor',
    curto: 'Portal',
    descricao: 'Notas fiscais e documentos enviados pelos fornecedores, e quem pode usar o portal.',
    icone: 'sym_r_storefront',
    inicio: '/portal-fornecedor',
    secoes: [
      {
        titulo: 'Portal do fornecedor',
        itens: [
          { id: 'portal.envios', para: '/portal-fornecedor', rotulo: 'Documentos recebidos', icone: 'sym_r_inbox' },
          { id: 'portal.documentos', para: '/portal-fornecedor/documentos', rotulo: 'Documentos por contrato', icone: 'sym_r_checklist' },
          { id: 'portal.acessos', para: '/portal-fornecedor/acessos', rotulo: 'Acesso dos fornecedores', icone: 'sym_r_key' },
        ],
      },
    ],
  },
  equipamentos: {
    nome: 'Licenças e equipamentos',
    curto: 'Equipamentos',
    descricao: 'Licenças de software, celulares, modems e outros equipamentos: com quem está cada um e os termos.',
    icone: 'sym_r_devices',
    inicio: '/equipamentos',
    secoes: [
      {
        titulo: 'Licenças e equipamentos',
        itens: [
          { id: 'equipamentos.licencas', para: '/equipamentos', rotulo: 'Licenças', icone: 'sym_r_license' },
          { id: 'equipamentos.termos', para: '/equipamentos/termos', rotulo: 'Termos', icone: 'sym_r_signature' },
        ],
      },
      {
        // o menu troca estes pelos tipos que estão em Tabelas (App.vue); aqui ficam os que já vêm com o GRP, para os atalhos
        titulo: SECAO_TIPOS,
        itens: [
          { id: 'equipamentos.celulares', para: '/equipamentos/tipos/1', rotulo: 'Celulares', icone: 'sym_r_smartphone' },
          { id: 'equipamentos.modems', para: '/equipamentos/tipos/2', rotulo: 'Modems', icone: 'sym_r_router' },
        ],
      },
    ],
  },
  'controle-interno': {
    nome: 'Controle Interno',
    curto: 'Controle',
    descricao: 'Apontamentos do TCE-SP, pedidos extraordinários e prestação de contas anual.',
    icone: 'sym_r_assured_workload',
    inicio: '/controle-interno',
    secoes: [
      {
        titulo: 'TCE-SP',
        itens: [
          { id: 'controle-interno.apontamentos', para: '/controle-interno', rotulo: 'Apontamentos', icone: 'sym_r_report' },
          { id: 'controle-interno.pedidos', para: '/controle-interno/pedidos', rotulo: 'Pedidos extraordinários', icone: 'sym_r_mark_email_unread' },
          { id: 'controle-interno.processos', para: '/controle-interno/processos', rotulo: 'Processos do Tribunal', icone: 'sym_r_folder_open' },
        ],
      },
      {
        titulo: 'Contas anuais',
        itens: [
          { id: 'controle-interno.prestacoes', para: '/controle-interno/prestacao-contas', rotulo: 'Prestação de contas', icone: 'sym_r_fact_check' },
        ],
      },
    ],
  },
  tabelas: {
    nome: 'Tabelas',
    descricao: 'Tabelas usadas pelos outros módulos: UGs, classificações, listas de contratos e outras.',
    icone: 'sym_r_table_chart',
    inicio: '/tabelas/unidades-gestoras',
    secoes: [
      {
        titulo: 'Gerais',
        itens: [
          {
            id: 'tabelas.unidades-gestoras',
            para: '/tabelas/unidades-gestoras',
            rotulo: 'Unidades Gestoras',
            icone: 'sym_r_corporate_fare',
          },
          itemTabela('MODULO'),
          itemTabela('STATUS'),
          { id: 'tabelas.periodos-vigencia', para: '/tabelas/periodos-vigencia', rotulo: 'Períodos de vigência', icone: 'sym_r_notifications_active' },
          { id: 'tabelas.regras-sistema', para: '/tabelas/regras-sistema', rotulo: 'Regras do sistema', icone: 'sym_r_rule_settings' },
          { id: 'tabelas.listas-sistema', para: '/tabelas/listas-sistema', rotulo: 'Listas do sistema', icone: 'sym_r_list_alt' },
          { id: 'tabelas.dias-sem-expediente', para: '/tabelas/dias-sem-expediente', rotulo: 'Dias sem expediente', icone: 'sym_r_event_busy' },
          { id: 'tabelas.copia-seguranca', para: '/tabelas/copia-seguranca', rotulo: 'Cópia de segurança', icone: 'sym_r_backup' },
        ],
      },
      {
        titulo: 'Receita',
        itens: [
          { id: 'tabelas.naturezas-receita', para: '/tabelas/naturezas-receita', rotulo: 'Naturezas de receita', icone: 'sym_r_category' },
          { id: 'tabelas.fontes-recurso', para: '/tabelas/fontes-recurso', rotulo: 'Fontes de recurso', icone: 'sym_r_account_balance' },
          { id: 'tabelas.filtros-receita', para: '/tabelas/filtros-receita', rotulo: 'Filtros de receita', icone: 'sym_r_filter_alt' },
        ],
      },
      {
        titulo: 'Orçamento e contas',
        itens: [
          ...(Object.entries(TIPOS_DESPESA) as [string, (typeof TIPOS_DESPESA)[keyof typeof TIPOS_DESPESA]][]).map(([tipo, c]) => ({
            id: `tabelas.${c.rota.slice('/tabelas/'.length)}`,
            para: c.rota,
            rotulo: c.titulo,
            icone: ICONES_DESPESA[tipo] ?? 'sym_r_category',
          })),
          { id: 'tabelas.plano-contas', para: '/tabelas/plano-contas', rotulo: 'Plano de contas', icone: 'sym_r_account_tree' },
          itemTabela('TIPO_CONTA'),
        ],
      },
      {
        titulo: 'Contratos',
        itens: [
          ...(Object.entries(TIPOS_APOIO) as [string, (typeof TIPOS_APOIO)[keyof typeof TIPOS_APOIO]][]).map(([tipo, c]) => ({
            id: `tabelas.${tipo.toLowerCase().replaceAll('_', '-')}`,
            para: c.rota,
            rotulo: c.titulo,
            icone: c.icone,
          })),
          itemTabela('TIPO_CENTRO_CUSTO'),
          itemTabela('TIPO_CERTIDAO_FORNECEDOR'),
          itemTabela('TIPO_ASSUNTO_CONTATO'),
        ],
      },
      {
        titulo: 'Execução e pagamento',
        itens: [
          { id: 'tabelas.assinatura-ar', para: '/tabelas/assinatura-ar', rotulo: 'AR: assinatura', icone: 'sym_r_signature' },
          { id: 'tabelas.substituicao-ar', para: '/tabelas/substituicao-ar', rotulo: 'AR: substituição', icone: 'sym_r_swap_horiz' },
          { id: 'tabelas.retencao-impostos', para: '/tabelas/retencao-impostos', rotulo: 'Retenção de impostos', icone: 'sym_r_percent' },
          itemTabela('EVENTO_PAGAMENTO'),
          {
            id: 'tabelas.tipos-documento-pagamento',
            para: '/tabelas/tipos-documento-pagamento',
            rotulo: 'Tipos de documento de pagamento',
            icone: 'sym_r_receipt_long',
          },
        ],
      },
      {
        titulo: 'Imóveis',
        itens: (Object.entries(TIPOS_APOIO_IMOVEIS) as [string, (typeof TIPOS_APOIO_IMOVEIS)[keyof typeof TIPOS_APOIO_IMOVEIS]][]).map(
          ([, c]) => ({ id: `tabelas.imoveis-${c.rota.split('/').pop()}`, para: c.rota, rotulo: c.titulo, icone: c.icone }),
        ),
      },
      {
        titulo: 'Unidades da Defensoria',
        itens: [{ id: 'tabelas.tipos-unidade', para: '/tabelas/tipos-unidade', rotulo: 'Tipos de Unidade', icone: 'sym_r_category' }],
      },
      {
        titulo: 'Portal do fornecedor',
        itens: [
          { id: 'tabelas.documentos-portal', para: '/tabelas/documentos-portal', rotulo: 'Tipos de documento do portal', icone: 'sym_r_verified' },
        ],
      },
      {
        titulo: 'Licenças e equipamentos',
        itens: [
          { id: 'tabelas.tipos-equipamento', para: '/tabelas/tipos-equipamento', rotulo: 'Tipos de equipamento', icone: 'sym_r_devices_other' },
          ...LISTAS_EQUIPAMENTOS.map((l) => ({ id: `tabelas.${l.rota}`, para: `/tabelas/${l.rota}`, rotulo: l.rotulo, icone: l.icone })),
        ],
      },
      {
        titulo: 'Controle Interno',
        itens: LISTAS_CONTROLE.map((l) => ({ id: `tabelas.${l.rota}`, para: `/tabelas/${l.rota}`, rotulo: l.rotulo, icone: l.icone })),
      },
      {
        titulo: 'Parcerias',
        itens: [itemTabela('CATEGORIA_PARCERIA'), itemTabela('SETOR_PARCERIA')],
      },
    ],
  },
  perfis: {
    nome: 'Perfis',
    descricao: 'Perfis com o nível de acesso em cada módulo e tarefa, e os usuários de cada perfil.',
    icone: 'sym_r_admin_panel_settings',
    inicio: '/perfis',
    secoes: [
      {
        titulo: 'Perfis de acesso',
        itens: [
          { id: 'perfis.perfis', para: '/perfis', rotulo: 'Perfis', icone: 'sym_r_badge' },
          { id: 'perfis.usuarios', para: '/perfis/usuarios', rotulo: 'Usuários', icone: 'sym_r_group' },
        ],
      },
    ],
  },
  auditoria: {
    nome: 'Auditoria',
    descricao: 'Painel de Auditoria Unificada: alterações, estornos, exclusões e mudanças de perfil de todos os módulos.',
    icone: 'sym_r_policy',
    inicio: '/auditoria',
    secoes: [
      {
        titulo: 'Controle Interno e Corregedoria',
        itens: [{ id: 'auditoria.painel', para: '/auditoria', rotulo: 'Painel de Auditoria', icone: 'sym_r_manage_search' }],
      },
    ],
  },
}

const PREFIXOS_RECEITA = ['/receita', '/receitas', '/previsoes', '/cadastros']

/** Módulo a que pertence uma rota; null na tela inicial. */
export function moduloDaRota(caminho: string): ChaveModulo | null {
  if (caminho === '/orcamento' || caminho.startsWith('/orcamento/')) return 'orcamento'
  if (caminho === '/pca' || caminho.startsWith('/pca/')) return 'pca'
  if (caminho === '/licitacoes' || caminho.startsWith('/licitacoes/')) return 'licitacoes'
  if (caminho === '/contratos' || caminho.startsWith('/contratos/')) return 'contratos'
  if (caminho === '/atas' || caminho.startsWith('/atas/')) return 'atas'
  if (caminho === '/despesas' || caminho.startsWith('/despesas/')) return 'despesas'
  if (caminho === '/obras' || caminho.startsWith('/obras/')) return 'obras'
  if (caminho === '/frota' || caminho.startsWith('/frota/')) return 'frota'
  if (caminho === '/imoveis' || caminho.startsWith('/imoveis/')) return 'imoveis'
  if (caminho === '/unidades' || caminho.startsWith('/unidades/')) return 'unidades'
  if (caminho === '/portal-fornecedor' || caminho.startsWith('/portal-fornecedor/')) return 'portal'
  if (caminho === '/equipamentos' || caminho.startsWith('/equipamentos/')) return 'equipamentos'
  if (caminho === '/controle-interno' || caminho.startsWith('/controle-interno/')) return 'controle-interno'
  if (caminho === '/tabelas' || caminho.startsWith('/tabelas/')) return 'tabelas'
  if (caminho === '/perfis' || caminho.startsWith('/perfis/')) return 'perfis'
  if (caminho === '/auditoria' || caminho.startsWith('/auditoria/')) return 'auditoria'
  if (PREFIXOS_RECEITA.some((p) => caminho === p || caminho.startsWith(`${p}/`))) return 'receita'
  return null
}

/** Todas as telas que podem virar atalho, de todos os módulos. */
export function telasDoModulo(chave: ChaveModulo): ItemMenu[] {
  return MODULOS[chave].secoes.flatMap((s) => s.itens)
}

export function moduloDoItem(id: string): ChaveModulo {
  return id.slice(0, id.indexOf('.')) as ChaveModulo
}
