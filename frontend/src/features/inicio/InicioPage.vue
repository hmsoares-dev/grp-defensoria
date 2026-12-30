<script setup lang="ts">
import { computed, ref } from 'vue'
import { useMeusTermos } from '../equipamentos/meusTermos'
import { CARTOES } from './cartoes'
import DialogoPersonalizar from './DialogoPersonalizar.vue'
import { MODULOS } from './modulos'
import { atalhosDisponiveis, idsFixados, nomeModulo } from './personalizacao'
import { useSalvarTelaInicial, useUsuarioAtual } from './usuario'

const { data: usuario, isLoading, isError } = useUsuarioAtual()
const salvar = useSalvarTelaInicial()
const personalizando = ref(false)
const meusTermos = useMeusTermos()
const paraAssinar = computed(() => (meusTermos.data.value?.termos ?? []).filter((t) => t.situacao === 'AGUARDANDO').length)

const modulos = computed(() => (usuario.value?.modulos ?? []).map((m) => ({ chave: m.chave, ...MODULOS[m.chave] })))
const perfis = computed(() => (usuario.value?.perfis ?? []).join(', ') || 'nenhum')

const idsCartoes = computed(() => (usuario.value ? idsFixados(usuario.value, 'cartoes') : []))
const idsAtalhos = computed(() => (usuario.value ? idsFixados(usuario.value, 'atalhos') : []))
const cartoes = computed(() => idsCartoes.value.map((id) => CARTOES.find((c) => c.id === id)!))
const atalhos = computed(() => {
  const todos = atalhosDisponiveis(modulos.value.map((m) => m.chave))
  return idsAtalhos.value.map((id) => todos.find((a) => a.id === id)!)
})

/** Tira uma informação da tela inicial na hora, sem abrir o diálogo. */
function desafixar(id: string) {
  salvar.mutate({ cartoes: idsCartoes.value.filter((c) => c !== id), atalhos: idsAtalhos.value })
}
</script>

<template>
  <section class="inicio">
    <header class="row items-start q-col-gutter-md q-mb-lg">
      <div class="col">
        <p class="sobretitulo">Gestão de Recursos Públicos</p>
        <h1 class="titulo-pagina">Início</h1>
        <p v-if="usuario" class="texto-secundario q-mb-none">
          Olá, <strong>{{ usuario.login }}</strong>. Perfil: {{ perfis }}.
        </p>
      </div>
      <div v-if="usuario" class="col-auto">
        <q-btn
          outline
          no-caps
          color="primary"
          icon="sym_r_tune"
          label="Personalizar"
          @click="personalizando = true"
        />
      </div>
    </header>

    <div v-if="paraAssinar" class="aviso q-mb-lg" role="status">
      <q-icon name="sym_r_signature" />
      <span class="col">{{ meusTermos.data.value?.semLogin ? 'Há' : 'Você tem' }} {{ paraAssinar }} {{ paraAssinar === 1 ? 'termo de equipamento' : 'termos de equipamentos' }} para assinar.</span>
      <q-btn to="/meus-termos" unelevated dense no-caps color="primary" class="q-px-md" label="Ler e assinar" />
    </div>

    <p v-if="isLoading" class="texto-secundario">Carregando…</p>
    <p v-else-if="isError" class="aviso aviso--alerta" role="alert">
      Não foi possível carregar seus módulos. Verifique se o GRP está ligado e recarregue a página.
    </p>

    <template v-else-if="usuario">
      <section aria-labelledby="titulo-modulos" class="q-mb-xl">
        <h2 id="titulo-modulos" class="titulo-secao">Seus módulos</h2>
        <p v-if="modulos.length === 0" class="aviso">Seu perfil ainda não tem acesso a nenhum módulo.</p>
        <div class="grade grade--modulos">
          <router-link v-for="m in modulos" :key="m.chave" :to="m.inicio" class="modulo">
            <q-icon :name="m.icone" size="32px" class="icone-interface" />
            <span class="modulo__nome">{{ m.nome }}</span>
            <span class="modulo__descricao">{{ m.descricao }}</span>
            <span class="modulo__abrir">Abrir módulo <q-icon name="sym_r_arrow_forward" /></span>
          </router-link>
        </div>
      </section>

      <section aria-labelledby="titulo-atalhos" class="q-mb-xl">
        <h2 id="titulo-atalhos" class="titulo-secao">Atalhos</h2>
        <p v-if="atalhos.length === 0" class="texto-secundario">
          Nenhum atalho fixado. Use <strong>Personalizar</strong> para escolher as telas que você mais usa.
        </p>
        <nav v-else aria-label="Atalhos fixados" class="atalhos">
          <q-btn
            v-for="a in atalhos"
            :key="a.id"
            :to="a.para"
            outline
            no-caps
            color="primary"
            class="atalho"
          >
            <q-icon :name="a.icone" class="icone-interface q-mr-sm" />
            <span>{{ a.rotulo }}</span>
            <span class="atalho__modulo q-ml-sm">{{ nomeModulo(a.id) }}</span>
          </q-btn>
        </nav>
      </section>

      <section aria-labelledby="titulo-informacoes">
        <h2 id="titulo-informacoes" class="titulo-secao">Informações fixadas</h2>
        <p v-if="cartoes.length === 0" class="texto-secundario">
          Nenhuma informação fixada. Use <strong>Personalizar</strong> para escolher o que acompanhar aqui.
        </p>
        <div class="grade grade--cartoes">
          <q-card v-for="c in cartoes" :key="c.id" flat bordered class="cartao">
            <q-card-section class="cartao__topo">
              <q-icon :name="c.icone" size="22px" class="icone-interface" />
              <div class="col">
                <h3 class="cartao__titulo">{{ c.titulo }}</h3>
                <p class="sobretitulo">{{ nomeModulo(c.id) }}</p>
              </div>
              <q-btn
                flat
                round
                dense
                icon="sym_r_keep_off"
                color="primary"
                :aria-label="`Desafixar ${c.titulo}`"
                :disable="salvar.isPending.value"
                @click="desafixar(c.id)"
              >
                <q-tooltip>Desafixar da tela inicial</q-tooltip>
              </q-btn>
            </q-card-section>
            <q-card-section class="q-pt-none">
              <component :is="c.componente" />
            </q-card-section>
            <q-card-actions class="q-px-md q-pb-md q-pt-none">
              <router-link :to="c.para" class="cartao__link">Abrir <q-icon name="sym_r_arrow_forward" /></router-link>
            </q-card-actions>
          </q-card>
        </div>
      </section>

      <DialogoPersonalizar v-model="personalizando" :usuario="usuario" />
    </template>
  </section>
</template>

<style scoped>
.titulo-secao { font-size: 1.1rem; line-height: 1.5rem; margin: 0 0 0.75rem; }
.grade { display: grid; gap: 1rem; }
.grade--modulos { grid-template-columns: repeat(auto-fill, minmax(240px, 1fr)); }
.grade--cartoes { grid-template-columns: repeat(auto-fill, minmax(300px, 1fr)); align-items: start; }
.modulo {
  display: flex;
  flex-direction: column;
  gap: 0.35rem;
  padding: 1.1rem 1.25rem;
  border: 1px solid var(--grp-borda);
  border-left: 4px solid var(--grp-interface);
  border-radius: 8px;
  background: var(--grp-fundo-creme);
  color: var(--grp-texto);
  text-decoration: none;
  transition: border-color 0.15s, box-shadow 0.15s;
}
.modulo:hover { border-color: var(--grp-interface); box-shadow: 0 2px 8px color-mix(in srgb, var(--grp-primario) 12%, transparent); }
.modulo__nome { color: var(--grp-primario); font-weight: 700; font-size: 1.15rem; }
.modulo__descricao { color: var(--grp-texto-secundario); font-size: 0.9rem; }
.modulo__abrir { color: var(--grp-texto-verde); font-weight: 600; font-size: 0.9rem; margin-top: 0.25rem; }
.atalhos { display: flex; flex-wrap: wrap; gap: 0.5rem; }
.atalho__modulo { color: var(--grp-texto-secundario); font-weight: 400; font-size: 0.8rem; }
.cartao { border-radius: 8px; border-color: var(--grp-borda); }
.cartao__topo { display: flex; align-items: flex-start; gap: 0.6rem; }
.cartao__titulo { font-size: 1rem; line-height: 1.4rem; margin: 0; }
.cartao__link { font-weight: 600; text-decoration: none; }
.cartao__link:hover { text-decoration: underline; }
.cartao :deep(.numeros) { display: grid; grid-template-columns: 1fr 1fr; gap: 0.5rem; margin: 0.25rem 0 0.75rem; }
.cartao :deep(.numeros dt) { font-size: 0.8rem; color: var(--grp-texto-secundario); }
.cartao :deep(.numeros dd) { margin: 0; font-weight: 700; font-variant-numeric: tabular-nums; }
</style>
