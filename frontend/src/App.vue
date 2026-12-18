<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute } from 'vue-router'
import { MODULOS, moduloDaRota, type ChaveModulo } from './features/inicio/modulos'
import { useUsuarioAtual } from './features/inicio/usuario'

const route = useRoute()
const usuario = useUsuarioAtual()

/** Só os módulos que o perfil do usuário enxerga (vêm da API). */
const modulosAcessiveis = computed(() => (usuario.data.value?.modulos ?? []).map((m) => m.chave as ChaveModulo))
const moduloAtual = computed(() => moduloDaRota(route.path))
const modulo = computed(() => (moduloAtual.value ? MODULOS[moduloAtual.value] : null))
const semAcesso = computed(
  () => !!moduloAtual.value && !!usuario.data.value && !modulosAcessiveis.value.includes(moduloAtual.value),
)

/** Menu do módulo; no módulo Receita o Administrador também vê o Histórico de exclusões. */
const ehAdministrador = computed(() => usuario.data.value?.perfis.includes('ADMINISTRADOR') ?? false)
const secoesMenu = computed(() => {
  if (!modulo.value) return []
  if (moduloAtual.value !== 'receita' || !ehAdministrador.value) return modulo.value.secoes
  return [
    ...modulo.value.secoes,
    {
      titulo: 'Administração',
      itens: [{ id: 'receita.exclusoes', para: '/receitas/exclusoes', rotulo: 'Histórico de exclusões', icone: 'sym_r_history' }],
    },
  ]
})

const menuAberto = ref(false)
</script>

<template>
  <q-layout view="hHh LpR fFf">
    <q-header class="cabecalho">
      <q-toolbar>
        <q-btn
          v-if="modulo"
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
            to="/"
            flat
            no-caps
            icon="sym_r_home"
            label="Início"
            class="modulos__item"
            :class="{ 'modulos__item--ativo': route.path === '/' }"
            :aria-current="route.path === '/' ? 'page' : undefined"
          />
          <q-btn
            v-for="chave in modulosAcessiveis"
            :key="chave"
            :to="MODULOS[chave].inicio"
            flat
            no-caps
            :label="MODULOS[chave].nome"
            class="modulos__item"
            :class="{ 'modulos__item--ativo': chave === moduloAtual }"
            :aria-current="chave === moduloAtual ? 'page' : undefined"
          />
        </nav>
        <q-space />
        <span class="cabecalho__orgao gt-sm">Defensoria Pública do Estado de São Paulo</span>
      </q-toolbar>
    </q-header>

    <q-drawer v-if="modulo && !semAcesso" v-model="menuAberto" show-if-above :width="260" class="bg-creme menu" bordered>
      <nav aria-label="Menu principal">
        <q-list>
          <template v-for="s in secoesMenu" :key="s.titulo">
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
        <section v-if="semAcesso" class="q-gutter-y-md">
          <h1 class="titulo-pagina">Acesso não permitido</h1>
          <p class="aviso aviso--alerta" role="alert">
            Seu perfil não tem acesso ao módulo {{ MODULOS[moduloAtual!].nome }}.
          </p>
          <q-btn to="/" unelevated no-caps color="primary" icon="sym_r_home" label="Voltar para o início" />
        </section>
        <router-view v-else />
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
