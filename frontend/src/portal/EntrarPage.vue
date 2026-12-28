<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { abrirSessao, mensagemDe, sessaoTerminou } from './portal'

const router = useRouter()
const email = ref('')
const senha = ref('')
const erro = ref<string | null>(null)
const enviando = ref(false)

async function entrar() {
  erro.value = null
  if (!email.value.trim() || !senha.value) return void (erro.value = 'Informe o e-mail e a senha.')
  enviando.value = true
  try {
    await abrirSessao('POST', '/sessao', { email: email.value, senha: senha.value })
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
    <h1 class="titulo-pagina">Entrar</h1>
    <p class="texto-secundario">Envie as notas fiscais e os documentos da sua empresa para a Defensoria.</p>
    <p v-if="sessaoTerminou" class="aviso" role="status"><q-icon name="sym_r_schedule" />Você saiu por segurança. Entre de novo.</p>
    <q-form class="q-gutter-y-md" @submit.prevent="entrar">
      <q-input v-model="email" type="email" label="E-mail" autocomplete="username" outlined autofocus />
      <q-input v-model="senha" type="password" label="Senha" autocomplete="current-password" outlined />
      <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>
      <q-btn type="submit" unelevated color="primary" class="full-width" size="md" label="Entrar" :loading="enviando" />
    </q-form>
    <p class="texto-secundario q-mt-lg q-mb-none">
      Primeiro acesso ou esqueceu a senha? Peça à Defensoria um link de convite.
    </p>
  </section>
</template>

<style scoped>
.cartao { max-width: 420px; margin: 2.5rem auto 0; }
</style>
