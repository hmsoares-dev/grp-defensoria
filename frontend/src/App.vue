<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute } from 'vue-router'
import { TIPOS_DESPESA } from './features/orcamento/orcamento'

const modulos = {
  receita: {
    nome: 'Receita',
    inicio: '/',
    secoes: [
      { titulo: 'Início', itens: [{ para: '/', rotulo: 'Painel da receita', icone: 'sym_r_dashboard' }] },
      {
        titulo: 'Planejamento',
        itens: [
          { para: '/previsoes', rotulo: 'Previsões do exercício', icone: 'sym_r_event_note' },
          { para: '/previsoes/comparativo', rotulo: 'Previsto x realizado', icone: 'sym_r_compare_arrows' },
        ],
      },
      {
        titulo: 'Execução',
        itens: [
          { para: '/receitas', rotulo: 'Receitas arrecadadas', icone: 'sym_r_payments' },
          { para: '/receitas/nova', rotulo: 'Nova receita', icone: 'sym_r_add_circle' },
        ],
      },
      {
        titulo: 'Cadastros',
        itens: [
          { para: '/previsoes/cadastro', rotulo: 'Previsão de Receita', icone: 'sym_r_edit_calendar' },
          { para: '/cadastros/naturezas', rotulo: 'Naturezas de receita', icone: 'sym_r_category' },
          { para: '/cadastros/fontes', rotulo: 'Fontes de recurso', icone: 'sym_r_account_balance' },
          { para: '/cadastros/fechamento-meses', rotulo: 'Fechamento de meses', icone: 'sym_r_lock_clock' },
        ],
      },
    ],
  },
  orcamento: {
    nome: 'Orçamento',
    inicio: '/orcamento/loa',
    secoes: [
      {
        titulo: 'Lei Orçamentária',
        itens: [{ para: '/orcamento/loa', rotulo: 'LOA', icone: 'sym_r_gavel' }],
      },
      {
        titulo: 'Cadastros',
        itens: [
          { para: TIPOS_DESPESA.FUNCAO.rota, rotulo: 'Funções', icone: 'sym_r_account_tree' },
          { para: TIPOS_DESPESA.SUBFUNCAO.rota, rotulo: 'Subfunções', icone: 'sym_r_lan' },
          { para: TIPOS_DESPESA.PROGRAMA.rota, rotulo: 'Programas', icone: 'sym_r_flag' },
          { para: TIPOS_DESPESA.ACAO.rota, rotulo: 'Ações', icone: 'sym_r_task_alt' },
          { para: TIPOS_DESPESA.NATUREZA.rota, rotulo: 'Naturezas de despesa', icone: 'sym_r_category' },
        ],
      },
    ],
  },
} as const

const route = useRoute()
const moduloAtual = computed(() => (route.path.startsWith('/orcamento') ? 'orcamento' : 'receita'))
const modulo = computed(() => modulos[moduloAtual.value])

const menuAberto = ref(false)
</script>

<template>
  <q-layout view="hHh LpR fFf">
    <q-header class="cabecalho">
      <q-toolbar>
        <q-btn
          flat
          round
          dense
          icon="sym_r_menu"
          class="lt-md cabecalho__menu"
          aria-label="Abrir menu"
          @click="menuAberto = !menuAberto"
        />
        <div class="cabecalho__marca">
          <span class="cabecalho__sigla">GRP</span>
          <span class="cabecalho__nome gt-xs">Gestão de Recursos Públicos</span>
        </div>
        <nav aria-label="Módulos" class="modulos q-ml-lg">
          <q-btn
            v-for="(m, chave) in modulos"
            :key="chave"
            :to="m.inicio"
            flat
            no-caps
            :label="m.nome"
            class="modulos__item"
            :class="{ 'modulos__item--ativo': chave === moduloAtual }"
            :aria-current="chave === moduloAtual ? 'page' : undefined"
          />
        </nav>
        <q-space />
        <span class="cabecalho__orgao gt-sm">Defensoria Pública do Estado de São Paulo</span>
      </q-toolbar>
    </q-header>

    <q-drawer v-model="menuAberto" show-if-above :width="260" class="bg-creme menu" bordered>
      <nav aria-label="Menu principal">
        <q-list>
          <template v-for="s in modulo.secoes" :key="s.titulo">
            <q-item-label header class="menu__secao">{{ s.titulo }}</q-item-label>
            <q-item
              v-for="m in s.itens"
              :key="m.para"
              :to="m.para"
              exact
              clickable
              active-class="menu__item--ativo"
              class="menu__item"
            >
              <q-item-section avatar>
                <q-icon :name="m.icone" class="icone-interface" />
              </q-item-section>
              <q-item-section>{{ m.rotulo }}</q-item-section>
            </q-item>
          </template>
        </q-list>
      </nav>
    </q-drawer>

    <q-page-container>
      <q-page padding class="pagina">
        <router-view />
      </q-page>
    </q-page-container>
  </q-layout>
</template>

<style scoped>
.cabecalho {
  background: var(--grp-fundo);
  color: var(--grp-texto);
  border-bottom: 3px solid var(--grp-interface);
}
.cabecalho__menu { color: var(--grp-primario); }
.cabecalho__marca { display: flex; align-items: baseline; gap: 0.75rem; padding-left: 0.5rem; }
.cabecalho__sigla { color: var(--grp-primario); font-weight: 800; font-size: 1.35rem; }
.cabecalho__nome { color: var(--grp-primario); font-weight: 600; }
.modulos { display: flex; gap: 0.25rem; }
.modulos__item {
  color: var(--grp-texto);
  border-bottom: 3px solid transparent;
  border-radius: 0;
}
.modulos__item--ativo {
  color: var(--grp-primario);
  font-weight: 700;
  border-bottom-color: var(--grp-interface);
}
.cabecalho__orgao { color: var(--grp-texto-secundario); font-size: 0.85rem; }
.menu__secao {
  color: var(--grp-texto-secundario);
  font-size: 0.75rem;
  font-weight: 600;
  text-transform: uppercase;
  letter-spacing: 0.04em;
}
.menu__item { color: var(--grp-texto); border-left: 4px solid transparent; }
.menu__item--ativo {
  color: var(--grp-primario);
  font-weight: 700;
  background: var(--grp-fundo);
  border-left-color: var(--grp-interface);
}
.pagina { max-width: 1280px; }
</style>
