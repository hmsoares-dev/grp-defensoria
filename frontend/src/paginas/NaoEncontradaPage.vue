<script setup lang="ts">
import { useRoute } from 'vue-router'

const route = useRoute()
</script>

<template>
  <section class="q-gutter-y-md">
    <h1 class="titulo-pagina">Página não encontrada</h1>
    <p class="aviso aviso--alerta" role="alert">
      O endereço <strong>{{ route.fullPath }}</strong> não existe no GRP. Confira o endereço ou volte para o início.
    </p>
    <q-btn to="/" unelevated no-caps color="primary" icon="sym_r_home" label="Voltar para o início" />
  </section>
</template>
