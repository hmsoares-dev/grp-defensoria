<script setup lang="ts">
import { formatarMoeda } from '../receita/formato'
import type { Comparativo } from './previsao'

/** De onde vem o realizado, quando há restituição ou dedução: bruto menos o que foi devolvido. */
defineProps<{ dados: Comparativo }>()
</script>

<template>
  <span v-if="dados.totalRestituicoes || dados.totalDeducoes" class="texto-secundario">
    {{ formatarMoeda(dados.totalBruto) }} bruto<template v-if="dados.totalRestituicoes">,
      menos {{ formatarMoeda(dados.totalRestituicoes) }} de restituições</template><template v-if="dados.totalDeducoes">,
      menos {{ formatarMoeda(dados.totalDeducoes) }} de deduções</template>
  </span>
</template>
