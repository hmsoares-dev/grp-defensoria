<script setup lang="ts">
import { ref } from 'vue'

const secoes = [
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
]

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
          <span class="cabecalho__nome">Gestão de Recursos Públicos · Receita</span>
        </div>
        <q-space />
        <span class="cabecalho__orgao gt-sm">Defensoria Pública do Estado de São Paulo</span>
      </q-toolbar>
    </q-header>

    <q-drawer v-model="menuAberto" show-if-above :width="260" class="bg-creme menu" bordered>
      <nav aria-label="Menu principal">
        <q-list>
          <template v-for="s in secoes" :key="s.titulo">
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
