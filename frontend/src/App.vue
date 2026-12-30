<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import SeletorTema from './componentes/SeletorTema.vue'
import { useMeusTermos } from './features/equipamentos/meusTermos'
import { itensDeTipos, useTipos } from './features/equipamentos/tipos'
import { MODULOS, moduloDaRota, SECAO_TIPOS, type ChaveModulo } from './features/inicio/modulos'
import { simularPerfil } from './api/cliente'
import { temNivel, useUsuarioAtual } from './features/inicio/usuario'
import { useAvisosCopia } from './features/tabelas/copias'
import { aplicarLetra } from './tema/letras'
import { aplicarTema, type NomeTema } from './tema/temas'

const route = useRoute()
const usuario = useUsuarioAtual()

/** Tema escolhido pelo usuário, com as cores e a letra em vigor. Troca também quando o Administrador as muda em Tabelas. */
watch(
  () => usuario.data.value?.aparencia,
  (a) => {
    if (!a) return
    const coresDe = (tema: NomeTema) => a.temas.find((t) => t.codigo === tema)?.cores
    aplicarTema(a.tema, coresDe(a.tema), coresDe('CLARO'))
    aplicarLetra(a.letra)
  },
  { immediate: true },
)

/** Só os módulos que o perfil do usuário enxerga (vêm da API). */
const modulosAcessiveis = computed(() => (usuario.data.value?.modulos ?? []).map((m) => m.chave as ChaveModulo))
const moduloAtual = computed(() => moduloDaRota(route.path))
const modulo = computed(() => (moduloAtual.value ? MODULOS[moduloAtual.value] : null))
const semAcesso = computed(
  () => !!moduloAtual.value && !!usuario.data.value && !modulosAcessiveis.value.includes(moduloAtual.value),
)
/** Tela de inclusão que pede um nível que o perfil não tem no módulo (ex.: "Nova receita" para quem só consulta). */
const semNivel = computed(() => {
  const exigido = route.meta.nivel
  return !!exigido && !!moduloAtual.value && !!usuario.data.value && !temNivel(usuario.data.value, moduloAtual.value, exigido)
})

/** Menu do módulo; no módulo Receita, quem tem a tarefa "Exclusão de lançamentos" também vê o Histórico de exclusões. */
const veExclusoes = computed(() => temNivel(usuario.data.value, 'receita.exclusao', 'CONSULTA'))
/** No módulo Licenças e equipamentos, cada tipo de Tabelas tem um item. */
const tipos = useTipos(() => moduloAtual.value === 'equipamentos' && modulosAcessiveis.value.includes('equipamentos'))
const meusTermos = useMeusTermos()
const termosParaAssinar = computed(() => (meusTermos.data.value?.termos ?? []).filter((t) => t.situacao === 'AGUARDANDO').length)
const secoesMenu = computed(() => {
  if (!modulo.value) return []
  if (moduloAtual.value === 'equipamentos' && tipos.data.value) {
    const itens = itensDeTipos(tipos.data.value.tipos)
    return modulo.value.secoes.map((s) => (s.titulo === SECAO_TIPOS ? { ...s, itens } : s))
  }
  if (moduloAtual.value !== 'receita' || !veExclusoes.value) return modulo.value.secoes
  return [
    ...modulo.value.secoes,
    {
      titulo: 'Administração',
      itens: [{ id: 'receita.exclusoes', para: '/receitas/exclusoes', rotulo: 'Histórico de exclusões', icone: 'sym_r_history' }],
    },
  ]
})

const menuAberto = ref(false)

/** Cópia de segurança com problema: o Administrador vê em qualquer tela. */
const avisosCopia = useAvisosCopia()

/** Sai da simulação de perfil (computador local) e volta a ver o GRP como Administrador. */
function pararSimulacao() {
  simularPerfil(null)
  window.location.assign('/perfis')
}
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
            v-if="meusTermos.data.value?.termos?.length"
            to="/meus-termos"
            flat
            no-caps
            label="Meus termos"
            class="modulos__item"
            :class="{ 'modulos__item--ativo': route.path === '/meus-termos' }"
            :aria-current="route.path === '/meus-termos' ? 'page' : undefined"
          >
            <q-badge v-if="termosParaAssinar" color="negative" class="q-ml-xs" :label="termosParaAssinar" :aria-label="`${termosParaAssinar} para assinar`" />
          </q-btn>
          <q-btn
            v-for="chave in modulosAcessiveis"
            :key="chave"
            :to="MODULOS[chave].inicio"
            flat
            no-caps
            :label="MODULOS[chave].curto ?? MODULOS[chave].nome"
            class="modulos__item"
            :class="{ 'modulos__item--ativo': chave === moduloAtual }"
            :aria-current="chave === moduloAtual ? 'page' : undefined"
            :title="MODULOS[chave].nome"
          />
        </nav>
        <q-space />
        <span class="cabecalho__orgao gt-lg">Defensoria Pública do Estado de São Paulo</span>
        <SeletorTema v-if="usuario.data.value?.aparencia" :aparencia="usuario.data.value.aparencia" />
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
        <div v-if="usuario.data.value?.simulacao" class="simulacao row items-center q-gutter-sm q-mb-md" role="status">
          <q-icon name="sym_r_preview" size="sm" class="icone-interface" />
          <span>Você está vendo o GRP como o perfil <strong>{{ usuario.data.value.simulacao }}</strong>.</span>
          <q-btn outline dense no-caps color="primary" label="Voltar a ver como Administrador" @click="pararSimulacao" />
        </div>
        <div v-if="avisosCopia.length && route.path !== '/tabelas/copia-seguranca'" class="aviso aviso--alerta q-mb-md" role="alert">
          <q-icon name="sym_r_error" />
          <span class="col">{{ avisosCopia.join(' ') }}</span>
          <q-btn to="/tabelas/copia-seguranca" outline dense no-caps color="primary" label="Ver cópia de segurança" />
        </div>
        <section v-if="semAcesso || semNivel" class="q-gutter-y-md">
          <h1 class="titulo-pagina">Acesso não permitido</h1>
          <p v-if="semAcesso" class="aviso aviso--alerta" role="alert">
            Seu perfil não tem acesso ao módulo {{ MODULOS[moduloAtual!].nome }}.
          </p>
          <p v-else class="aviso aviso--alerta" role="alert">
            Seu perfil não permite incluir nesta tela do módulo {{ MODULOS[moduloAtual!].nome }}. Peça ao Administrador
            o nível necessário, se precisar.
          </p>
          <q-btn v-if="semAcesso" to="/" unelevated no-caps color="primary" icon="sym_r_home" label="Voltar para o início" />
          <q-btn v-else :to="MODULOS[moduloAtual!].inicio" unelevated no-caps color="primary" icon="sym_r_arrow_back" :label="`Voltar para ${MODULOS[moduloAtual!].nome}`" />
        </section>
        <router-view v-else />
      </q-page>
    </q-page-container>
  </q-layout>
</template>

<style scoped>
.simulacao { border: 2px solid var(--grp-interface); background: var(--grp-fundo-creme); border-radius: 8px; padding: 8px 12px; }
.cabecalho {
  background: var(--grp-fundo);
  color: var(--grp-texto);
  border-bottom: 3px solid var(--grp-interface);
}
.cabecalho__menu { color: var(--grp-primario); }
.cabecalho__marca { display: flex; align-items: baseline; gap: 0.75rem; padding-left: 0.5rem; }
.cabecalho__sigla { color: var(--grp-primario); font-weight: 800; font-size: 1.35rem; }
.cabecalho__nome { color: var(--grp-primario); font-weight: 600; }
/* se os módulos não couberem, rolam aqui dentro: o botão de aparência continua à vista */
.modulos { display: flex; gap: 0; min-width: 0; overflow-x: auto; }
.modulos__item {
  color: var(--grp-texto);
  padding: 4px 7px;
  white-space: nowrap;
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
