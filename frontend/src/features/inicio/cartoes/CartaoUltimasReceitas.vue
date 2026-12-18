<script setup lang="ts">
import { computed } from 'vue'
import { usePesquisaArrecadacoes, SITUACOES } from '../../receita/arrecadacao'
import { formatarData, formatarMoeda } from '../../receita/formato'

const { data, isLoading, isError } = usePesquisaArrecadacoes({ pagina: 0 })
const ultimas = computed(() => (data.value?.itens ?? []).slice(0, 5))
</script>

<template>
  <p v-if="isLoading" class="texto-secundario">Carregando…</p>
  <p v-else-if="isError" class="texto-alerta">Não foi possível carregar as receitas.</p>
  <p v-else-if="ultimas.length === 0" class="texto-secundario">Nenhuma receita lançada ainda.</p>
  <ul v-else class="lista-simples">
    <li v-for="r in ultimas" :key="r.id" :class="{ 'linha-estornada': r.situacao === 'ESTORNADA' }">
      <span class="col">
        <span class="numero">{{ formatarData(r.dataCredito) }}</span>
        <span v-if="r.situacao === 'ESTORNADA'" class="texto-secundario"> ({{ SITUACOES.ESTORNADA }})</span>
        <br />
        <span class="sobretitulo">Natureza {{ r.natureza.codigo }} · {{ r.unidadeGestora.codigo }}</span>
      </span>
      <span class="valor numero">{{ formatarMoeda(r.valor) }}</span>
    </li>
  </ul>
</template>

<style scoped>
.numero { font-variant-numeric: tabular-nums; white-space: nowrap; }
.valor { font-weight: 600; }
</style>
