<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { abrirSessao, chamar, type Convite, mensagemDe } from './portal'

/** Primeiro acesso, ou senha esquecida: a pessoa chega aqui pelo link que a Defensoria mandou. */
const props = defineProps<{ codigo: string }>()
const router = useRouter()
const convite = ref<Convite | null>(null)
const recusado = ref<string | null>(null)
const senha = ref('')
const repetida = ref('')
const erro = ref<string | null>(null)
const enviando = ref(false)

onMounted(async () => {
  try {
    convite.value = await chamar<Convite>('POST', '/convite', { codigo: props.codigo })
  } catch (e) {
    recusado.value = mensagemDe(e)
  }
})

async function criar() {
  erro.value = null
  if (senha.value.length < convite.value!.senhaMinima) {
    return void (erro.value = `A senha precisa ter ao menos ${convite.value!.senhaMinima} caracteres.`)
  }
  if (senha.value !== repetida.value) return void (erro.value = 'As duas senhas estão diferentes.')
  enviando.value = true
  try {
    await abrirSessao('POST', '/ativacao', { codigo: props.codigo, senha: senha.value })
    await router.replace({ name: 'envios' })
  } catch (e) {
    erro.value = mensagemDe(e)
  } finally {
    enviando.value = false
  }
}
</script>

<template>
  <section class="cartao">
    <h1 class="titulo-pagina">Criar senha</h1>
    <template v-if="recusado">
      <p role="alert" class="aviso aviso--alerta q-mt-md"><q-icon name="sym_r_error" />{{ recusado }}</p>
      <q-btn to="/entrar" outline color="primary" label="Ir para a entrada" />
    </template>
    <p v-else-if="!convite" class="texto-secundario">Conferindo o convite…</p>
    <template v-else>
      <p>
        {{ convite.nome }}, crie a senha para enviar documentos em nome de <strong>{{ convite.fornecedor }}</strong>.
      </p>
      <q-form class="q-gutter-y-md" @submit.prevent="criar">
        <q-input :model-value="convite.email" label="E-mail para entrar" autocomplete="username" outlined readonly />
        <q-input v-model="senha" type="password" label="Senha" autocomplete="new-password" outlined :hint="`Ao menos ${convite.senhaMinima} caracteres`" />
        <q-input v-model="repetida" type="password" label="Repita a senha" autocomplete="new-password" outlined />
        <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>
        <q-btn type="submit" unelevated color="primary" class="full-width" label="Criar senha e entrar" :loading="enviando" />
      </q-form>
    </template>
  </section>
</template>

<style scoped>
.cartao { max-width: 420px; margin: 2.5rem auto 0; }
</style>
