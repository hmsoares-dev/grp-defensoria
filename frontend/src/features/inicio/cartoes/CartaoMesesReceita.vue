<script setup lang="ts">
import { computed } from 'vue'
import { useMeses } from '../../previsao/previsao'
import { MESES } from '../../receita/formato'

const exercicio = new Date().getFullYear()
const { data, isLoading, isError } = useMeses(exercicio)
const fechados = computed(() => (data.value ?? []).filter((m) => m.fechado).length)
</script>

<template>
  <p v-if="isLoading" class="texto-secundario">Carregando…</p>
  <p v-else-if="isError" class="texto-alerta">Não foi possível carregar os meses.</p>
  <template v-else-if="data">
    <p class="sobretitulo">Exercício {{ exercicio }} · {{ fechados }} de 12 meses fechados</p>
    <ul class="meses" aria-label="Situação dos meses">
      <li
        v-for="m in data"
        :key="m.mes"
        class="meses__item"
        :class="{ 'meses__item--fechado': m.fechado }"
        :title="`${MESES[m.mes - 1]}: ${m.fechado ? 'fechado' : 'aberto'}`"
      >
        <q-icon :name="m.fechado ? 'sym_r_lock' : 'sym_r_lock_open'" size="14px" class="icone-interface" />
        {{ MESES[m.mes - 1].slice(0, 3) }}
        <span class="sr-only">{{ m.fechado ? 'fechado' : 'aberto' }}</span>
      </li>
    </ul>
  </template>
</template>

<style scoped>
.meses { list-style: none; padding: 0; margin: 0.5rem 0 0; display: grid; grid-template-columns: repeat(4, 1fr); gap: 0.35rem; }
.meses__item {
  display: flex; align-items: center; justify-content: center; gap: 0.2rem;
  padding: 0.25rem 0; border-radius: 6px; font-size: 0.8rem;
  border: 1px dashed var(--grp-borda); color: var(--grp-texto);
}
.meses__item--fechado { border: 1px solid var(--grp-interface); background: var(--grp-fundo-creme); font-weight: 600; }
.sr-only { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); }
</style>
