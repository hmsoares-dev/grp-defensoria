<script setup lang="ts">
import { useQuasar } from 'quasar'
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { abrirSessao, mensagemDe } from './portal'

const $q = useQuasar()
const router = useRouter()
const atual = ref('')
const nova = ref('')
const repetida = ref('')
const erro = ref<string | null>(null)
const enviando = ref(false)

async function trocar() {
  erro.value = null
  if (!atual.value || !nova.value) return void (erro.value = 'Informe a senha atual e a nova.')
  if (nova.value !== repetida.value) return void (erro.value = 'As duas senhas novas estão diferentes.')
  enviando.value = true
  try {
    await abrirSessao('PUT', '/senha', { atual: atual.value, nova: nova.value })
    $q.notify({ type: 'positive', message: 'Senha trocada.' })
    await router.push({ name: 'envios' })
  } catch (e) {
    erro.value = mensagemDe(e)
  } finally {
    enviando.value = false
  }
}
</script>

<template>
  <section class="cartao">
    <h1 class="titulo-pagina">Trocar senha</h1>
    <q-form class="q-gutter-y-md q-mt-xs" @submit.prevent="trocar">
      <q-input v-model="atual" type="password" label="Senha atual" autocomplete="current-password" outlined />
      <q-input v-model="nova" type="password" label="Nova senha" autocomplete="new-password" outlined />
      <q-input v-model="repetida" type="password" label="Repita a nova senha" autocomplete="new-password" outlined />
      <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>
      <q-btn type="submit" unelevated color="primary" label="Trocar senha" :loading="enviando" />
    </q-form>
  </section>
</template>

<style scoped>
.cartao { max-width: 420px; }
</style>
