import { defineAsyncComponent, type Component } from 'vue'
import type { ChaveModulo } from './modulos'

/** Informação que o usuário pode fixar na tela inicial. O id começa pelo módulo ("<módulo>.<item>"). */
export interface CartaoInicio {
  id: string
  modulo: ChaveModulo
  titulo: string
  descricao: string
  icone: string
  /** Tela que o link "Abrir" do cartão mostra. */
  para: string
  componente: Component
}

export const CARTOES: CartaoInicio[] = [
  {
    id: 'receita.previsto-realizado',
    modulo: 'receita',
    titulo: 'Previsto x realizado',
    descricao: 'Quanto da receita prevista no exercício já foi arrecadado.',
    icone: 'sym_r_compare_arrows',
    para: '/previsoes/comparativo',
    componente: defineAsyncComponent(() => import('./cartoes/CartaoPrevistoRealizado.vue')),
  },
  {
    id: 'receita.ultimas-receitas',
    modulo: 'receita',
    titulo: 'Últimas receitas lançadas',
    descricao: 'As 5 receitas arrecadadas mais recentes.',
    icone: 'sym_r_receipt_long',
    para: '/receitas',
    componente: defineAsyncComponent(() => import('./cartoes/CartaoUltimasReceitas.vue')),
  },
  {
    id: 'receita.meses',
    modulo: 'receita',
    titulo: 'Meses abertos e fechados',
    descricao: 'Situação de cada mês do exercício na receita.',
    icone: 'sym_r_lock_clock',
    para: '/cadastros/fechamento-meses',
    componente: defineAsyncComponent(() => import('./cartoes/CartaoMesesReceita.vue')),
  },
  {
    id: 'orcamento.loa-exercicio',
    modulo: 'orcamento',
    titulo: 'LOA do exercício',
    descricao: 'Situação da Lei Orçamentária e despesa fixada.',
    icone: 'sym_r_gavel',
    para: '/orcamento/loa',
    componente: defineAsyncComponent(() => import('./cartoes/CartaoLoaExercicio.vue')),
  },
  {
    id: 'contratos.vencimentos',
    modulo: 'contratos',
    titulo: 'Contratos a vencer',
    descricao: 'Contratos em execução que estão perto de vencer.',
    icone: 'sym_r_event_busy',
    para: '/contratos',
    componente: defineAsyncComponent(() => import('./cartoes/CartaoVencimentos.vue')),
  },
  {
    id: 'contratos.garantias',
    modulo: 'contratos',
    titulo: 'Garantias a vencer',
    descricao: 'Garantias dos contratos em execução que venceram ou estão perto de vencer.',
    icone: 'sym_r_verified_user',
    para: '/contratos',
    componente: defineAsyncComponent(() => import('./cartoes/CartaoGarantias.vue')),
  },
  {
    id: 'atas.vencimentos',
    modulo: 'atas',
    titulo: 'ARPs a vencer',
    descricao: 'Atas de Registro de Preço em execução que estão perto de vencer.',
    icone: 'sym_r_inventory_2',
    para: '/atas',
    componente: defineAsyncComponent(() => import('./cartoes/CartaoVencimentosAtas.vue')),
  },
]

/** O que aparece para quem ainda não personalizou a tela (filtrado pelos módulos do perfil). */
export const PADRAO = {
  cartoes: ['receita.previsto-realizado', 'orcamento.loa-exercicio', 'contratos.vencimentos', 'contratos.garantias', 'receita.ultimas-receitas'],
  atalhos: ['receita.nova-receita', 'receita.receitas', 'orcamento.loa', 'contratos.pesquisa'],
}
