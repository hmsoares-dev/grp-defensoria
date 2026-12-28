<script setup lang="ts">
import { onMounted, ref } from 'vue'
import CartaoEnvio from './CartaoEnvio.vue'
import { chamar, type Envio, mensagemDe } from './portal'

const envios = ref<Envio[] | null>(null)
const erro = ref<string | null>(null)

onMounted(async () => {
  try {
    envios.value = await chamar<Envio[]>('GET', '/envios')
  } catch (e) {
    erro.value = mensagemDe(e)
  }
})
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-center justify-between q-gutter-y-sm">
      <h1 class="titulo-pagina">Meus envios</h1>
      <q-btn to="/enviar" unelevated color="primary" icon="sym_r_upload_file" label="Enviar documentos" />
    </header>
    <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>
    <p v-else-if="!envios" class="texto-secundario">Carregando…</p>
    <p v-else-if="!envios.length" class="vazio">Você ainda não enviou nenhum documento.</p>
    <ul v-else class="lista"><CartaoEnvio v-for="e in envios" :key="e.id" :envio="e" com-origem /></ul>
  </section>
</template>

<style scoped>
.lista { list-style: none; padding: 0; display: grid; gap: 0.75rem; }
.vazio { border: 1px dashed var(--grp-interface); border-radius: 8px; padding: 2rem; text-align: center; color: var(--grp-texto-secundario); }
</style>
