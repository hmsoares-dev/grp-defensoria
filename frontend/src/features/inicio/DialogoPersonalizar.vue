<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ErroApi } from '../../api/cliente'
import { PADRAO } from './cartoes'
import type { ChaveModulo } from './modulos'
import { atalhosDisponiveis, cartoesDisponiveis, idsFixados, nomeModulo } from './personalizacao'
import { useSalvarTelaInicial, type UsuarioAtual } from './usuario'

const props = defineProps<{ usuario: UsuarioAtual }>()
const aberto = defineModel<boolean>({ required: true })

const aba = ref<'cartoes' | 'atalhos'>('cartoes')
const cartoes = ref<string[]>([])
const atalhos = ref<string[]>([])
const salvar = useSalvarTelaInicial()

watch(
  aberto,
  (a) => {
    if (!a) return
    cartoes.value = idsFixados(props.usuario, 'cartoes')
    atalhos.value = idsFixados(props.usuario, 'atalhos')
    aba.value = 'cartoes'
    salvar.reset()
  },
  { immediate: true },
)

const modulos = computed(() => props.usuario.modulos.map((m) => m.chave as ChaveModulo))

interface Opcao {
  id: string
  titulo: string
  detalhe: string
  icone: string
}

/** Fixados primeiro (na ordem escolhida), depois os demais. */
function ordenar(opcoes: Opcao[], escolhidos: string[]): Opcao[] {
  const porId = new Map(opcoes.map((o) => [o.id, o]))
  return [
    ...escolhidos.map((id) => porId.get(id)).filter((o): o is Opcao => !!o),
    ...opcoes.filter((o) => !escolhidos.includes(o.id)),
  ]
}

const opcoesCartoes = computed(() =>
  ordenar(
    cartoesDisponiveis(modulos.value).map((c) => ({
      id: c.id,
      titulo: c.titulo,
      detalhe: `${nomeModulo(c.id)} · ${c.descricao}`,
      icone: c.icone,
    })),
    cartoes.value,
  ),
)
const opcoesAtalhos = computed(() =>
  ordenar(
    atalhosDisponiveis(modulos.value).map((a) => ({ id: a.id, titulo: a.rotulo, detalhe: nomeModulo(a.id), icone: a.icone })),
    atalhos.value,
  ),
)

function alternar(lista: string[], id: string) {
  const i = lista.indexOf(id)
  if (i >= 0) lista.splice(i, 1)
  else lista.push(id)
}

function mover(lista: string[], id: string, passo: -1 | 1) {
  const i = lista.indexOf(id)
  const j = i + passo
  if (i < 0 || j < 0 || j >= lista.length) return
  ;[lista[i], lista[j]] = [lista[j], lista[i]]
}

function restaurarPadrao() {
  const ok = (ids: string[], opcoes: Opcao[]) => ids.filter((id) => opcoes.some((o) => o.id === id))
  cartoes.value = ok(PADRAO.cartoes, opcoesCartoes.value)
  atalhos.value = ok(PADRAO.atalhos, opcoesAtalhos.value)
}

const erro = computed(() => {
  const e = salvar.error.value
  if (!e) return null
  return e instanceof ErroApi ? e.message : 'Não foi possível salvar. Tente de novo.'
})

async function confirmar() {
  try {
    await salvar.mutateAsync({ cartoes: cartoes.value, atalhos: atalhos.value })
    aberto.value = false
  } catch {
    // a mensagem aparece no aviso do diálogo
  }
}

const secoes = computed(() => [
  { chave: 'cartoes' as const, opcoes: opcoesCartoes.value, lista: cartoes.value, rotulo: 'informação' },
  { chave: 'atalhos' as const, opcoes: opcoesAtalhos.value, lista: atalhos.value, rotulo: 'atalho' },
])
</script>

<template>
  <q-dialog v-model="aberto">
    <q-card class="dialogo" role="dialog" aria-labelledby="titulo-personalizar">
      <q-card-section class="q-pb-none">
        <h2 id="titulo-personalizar" class="titulo-dialogo">Personalizar tela inicial</h2>
        <p class="texto-secundario q-mb-none">
          Marque o que quer fixar e use as setas para mudar a ordem. Só aparecem itens dos módulos do seu perfil.
        </p>
      </q-card-section>

      <q-tabs v-model="aba" dense no-caps align="left" active-color="primary" indicator-color="secondary" class="q-px-md">
        <q-tab name="cartoes" :label="`Informações (${cartoes.length})`" />
        <q-tab name="atalhos" :label="`Atalhos (${atalhos.length})`" />
      </q-tabs>
      <q-separator />

      <q-tab-panels v-model="aba" class="paineis">
        <q-tab-panel v-for="s in secoes" :key="s.chave" :name="s.chave" class="q-pa-none">
          <q-list separator>
            <q-item v-for="o in s.opcoes" :key="o.id">
              <q-item-section side>
                <q-checkbox
                  :model-value="s.lista.includes(o.id)"
                  color="primary"
                  :aria-label="`Fixar ${o.titulo}`"
                  @update:model-value="alternar(s.lista, o.id)"
                />
              </q-item-section>
              <q-item-section avatar>
                <q-icon :name="o.icone" class="icone-interface" />
              </q-item-section>
              <q-item-section>
                <q-item-label>{{ o.titulo }}</q-item-label>
                <q-item-label caption>{{ o.detalhe }}</q-item-label>
              </q-item-section>
              <q-item-section v-if="s.lista.includes(o.id)" side class="row no-wrap">
                <div class="row no-wrap">
                  <q-btn
                    flat
                    round
                    dense
                    icon="sym_r_arrow_upward"
                    :disable="s.lista.indexOf(o.id) === 0"
                    :aria-label="`Subir ${o.titulo}`"
                    @click.prevent="mover(s.lista, o.id, -1)"
                  />
                  <q-btn
                    flat
                    round
                    dense
                    icon="sym_r_arrow_downward"
                    :disable="s.lista.indexOf(o.id) === s.lista.length - 1"
                    :aria-label="`Descer ${o.titulo}`"
                    @click.prevent="mover(s.lista, o.id, 1)"
                  />
                </div>
              </q-item-section>
            </q-item>
          </q-list>
        </q-tab-panel>
      </q-tab-panels>

      <q-card-section v-if="erro" class="q-pt-none">
        <p class="aviso aviso--alerta q-mb-none" role="alert">{{ erro }}</p>
      </q-card-section>

      <q-card-actions align="between" class="q-px-md q-pb-md">
        <q-btn flat no-caps color="primary" icon="sym_r_restart_alt" label="Restaurar padrão" @click="restaurarPadrao" />
        <div class="q-gutter-sm">
          <q-btn flat no-caps color="primary" label="Cancelar" @click="aberto = false" />
          <q-btn unelevated no-caps color="primary" label="Salvar" :loading="salvar.isPending.value" @click="confirmar" />
        </div>
      </q-card-actions>
    </q-card>
  </q-dialog>
</template>

<style scoped>
.dialogo { width: 640px; max-width: 95vw; }
.paineis { max-height: 55vh; overflow: auto; }
</style>
