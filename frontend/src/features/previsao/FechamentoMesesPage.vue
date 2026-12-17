<script setup lang="ts">
import { ref } from 'vue'
import FechamentoMeses from './FechamentoMeses.vue'
import { exercicios } from './previsao'

const exercicio = ref(new Date().getFullYear())
</script>

<template>
  <section class="formulario q-gutter-y-md">
    <header>
      <p class="sobretitulo">Cadastros</p>
      <h1 class="titulo-pagina">Fechamento de meses</h1>
    </header>
    <p class="texto-secundario q-mb-none">
      Depois de fechado, o mês não aceita mais lançamentos da receita prevista (LOA e revisões) nem da receita
      arrecadada (novos créditos e estornos). Só usuários com perfil de Administrador podem fechar e reabrir.
    </p>
    <q-select v-model="exercicio" :options="exercicios()" label="Exercício" outlined dense class="exercicio" />
    <FechamentoMeses :exercicio="exercicio" />
  </section>
</template>

<style scoped>
.formulario { max-width: 900px; }
.exercicio { max-width: 180px; }
</style>
