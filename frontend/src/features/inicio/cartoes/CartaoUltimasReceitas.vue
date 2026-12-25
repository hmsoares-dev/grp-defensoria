<script setup lang="ts">
import { computed } from 'vue'
import { usePesquisaArrecadacoes, SITUACOES, textoNatureza } from '../../receita/arrecadacao'
import { formatarData, formatarMoeda } from '../../receita/formato'

const props = defineProps<{ unidadeGestoraId?: number | null }>()
const { data, isLoading, isError } = usePesquisaArrecadacoes(() => ({ pagina: 0, unidadeGestoraId: props.unidadeGestoraId }))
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
        <span v-else-if="r.valorDevolvido > 0" class="texto-secundario"> (líquido {{ formatarMoeda(r.valorLiquido) }})</span>
        <br />
        <span class="sobretitulo">{{ r.natureza ? 'Natureza ' : '' }}{{ textoNatureza(r) }} · {{ r.unidadeGestora.codigo }}</span>
      </span>
      <span class="valor numero">{{ formatarMoeda(r.valor) }}</span>
    </li>
  </ul>
</template>

<style scoped>
.lista-simples { list-style: none; padding: 0; margin: 0; }
.lista-simples li {
  display: flex;
  justify-content: space-between;
  gap: 0.5rem;
  padding: 0.35rem 0;
  border-bottom: 1px solid var(--grp-borda);
  font-size: 0.9rem;
}
.numero { font-variant-numeric: tabular-nums; white-space: nowrap; }
.valor { font-weight: 600; }
</style>
