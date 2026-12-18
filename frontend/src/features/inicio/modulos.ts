import { TIPOS_APOIO } from '../contratos/contratos'
import { TIPOS_DESPESA } from '../orcamento/orcamento'

export type ChaveModulo = 'receita' | 'orcamento' | 'contratos' | 'tabelas'

export interface ItemMenu {
  /** Identificador do atalho na tela inicial: "<módulo>.<item>". */
  id: string
  para: string
  rotulo: string
  icone: string
}

export interface Modulo {
  nome: string
  descricao: string
  icone: string
  inicio: string
  secoes: { titulo: string; itens: ItemMenu[] }[]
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
          { id: 'receita.naturezas', para: '/cadastros/naturezas', rotulo: 'Naturezas de receita', icone: 'sym_r_category' },
          { id: 'receita.fontes', para: '/cadastros/fontes', rotulo: 'Fontes de recurso', icone: 'sym_r_account_balance' },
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
    descricao: 'Lei Orçamentária Anual: despesa fixada, receita estimada e publicação.',
    icone: 'sym_r_gavel',
    inicio: '/orcamento/loa',
    secoes: [
      {
        titulo: 'Lei Orçamentária',
        itens: [{ id: 'orcamento.loa', para: '/orcamento/loa', rotulo: 'LOA', icone: 'sym_r_gavel' }],
      },
      {
        titulo: 'Cadastros',
        itens: [
          { id: 'orcamento.funcoes', para: TIPOS_DESPESA.FUNCAO.rota, rotulo: 'Funções', icone: 'sym_r_account_tree' },
          { id: 'orcamento.subfuncoes', para: TIPOS_DESPESA.SUBFUNCAO.rota, rotulo: 'Subfunções', icone: 'sym_r_lan' },
          { id: 'orcamento.programas', para: TIPOS_DESPESA.PROGRAMA.rota, rotulo: 'Programas', icone: 'sym_r_flag' },
          { id: 'orcamento.acoes', para: TIPOS_DESPESA.ACAO.rota, rotulo: 'Ações', icone: 'sym_r_task_alt' },
          {
            id: 'orcamento.naturezas-despesa',
            para: TIPOS_DESPESA.NATUREZA.rota,
            rotulo: 'Naturezas de despesa',
            icone: 'sym_r_category',
          },
        ],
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
          ...(Object.entries(TIPOS_APOIO) as [string, (typeof TIPOS_APOIO)[keyof typeof TIPOS_APOIO]][]).map(([tipo, c]) => ({
            id: `contratos.apoio-${tipo.toLowerCase().replaceAll('_', '-')}`,
            para: c.rota,
            rotulo: c.titulo,
            icone: c.icone,
          })),
        ],
      },
    ],
  },
  tabelas: {
    nome: 'Tabelas',
    descricao: 'Tabelas usadas pelos outros módulos, como as Unidades Gestoras.',
    icone: 'sym_r_table_chart',
    inicio: '/tabelas/unidades-gestoras',
    secoes: [
      {
        titulo: 'Tabelas',
        itens: [
          {
            id: 'tabelas.unidades-gestoras',
            para: '/tabelas/unidades-gestoras',
            rotulo: 'Unidades Gestoras',
            icone: 'sym_r_corporate_fare',
          },
        ],
      },
    ],
  },
}

const PREFIXOS_RECEITA = ['/receita', '/receitas', '/previsoes', '/cadastros']

/** Módulo a que pertence uma rota; null na tela inicial. */
export function moduloDaRota(caminho: string): ChaveModulo | null {
  if (caminho === '/orcamento' || caminho.startsWith('/orcamento/')) return 'orcamento'
  if (caminho === '/contratos' || caminho.startsWith('/contratos/')) return 'contratos'
  if (caminho === '/tabelas' || caminho.startsWith('/tabelas/')) return 'tabelas'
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
