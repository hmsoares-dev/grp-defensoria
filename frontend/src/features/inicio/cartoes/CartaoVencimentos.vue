<script setup lang="ts">
import { computed } from 'vue'
import SeloVencimento from '../../contratos/SeloVencimento.vue'
import { totalAVencer, useFaixasVencimento, useVencimentos } from '../../contratos/contratos'

const { data, isLoading, isError } = useVencimentos()
const total = computed(() => (data.value ? totalAVencer(data.value.porFaixa) : 0))
const faixas = useFaixasVencimento('CONTRATO')
</script>

<template>
  <p v-if="isLoading" class="texto-secundario">Carregando…</p>
  <p v-else-if="isError" class="texto-alerta">Não foi possível carregar os vencimentos.</p>
  <template v-else-if="data">
    <dl class="numeros">
      <div>
        <dt>Vencem em {{ faixas ? `${faixas[0]} dias` : 'breve' }}</dt>
        <dd :class="{ 'texto-alerta': data.porFaixa.FAIXA_1 > 0 }">{{ data.porFaixa.FAIXA_1 }}</dd>
      </div>
      <div>
        <dt>{{ faixas ? `Em ${faixas[3]} dias` : 'A vencer' }}</dt>
        <dd>{{ total }}</dd>
      </div>
      <div>
        <dt>Já vencidos</dt>
        <dd :class="{ 'texto-alerta': data.porFaixa.VENCIDO > 0 }">{{ data.porFaixa.VENCIDO }}</dd>
      </div>
    </dl>
    <ul v-if="data.proximos.length" class="proximos">
      <li v-for="c in data.proximos.slice(0, 3)" :key="c.id">
        <router-link :to="`/contratos/${c.id}`" class="codigo">{{ c.numeroFormatado }}</router-link>
        <SeloVencimento :alerta="c.alerta" :dias="c.diasParaVencimento" />
        <span class="nome texto-secundario">{{ c.fornecedores[0]?.nome }}</span>
      </li>
    </ul>
    <p v-else class="texto-secundario q-mb-none">Nenhum contrato vence {{ faixas ? `nos próximos ${faixas[3]} dias` : 'em breve' }}.</p>
  </template>
</template>

<style scoped>
.proximos { list-style: none; padding: 0; margin: 0.5rem 0 0; display: grid; gap: 0.6rem; font-size: 0.85rem; }
.proximos li { display: flex; gap: 0.1rem 0.5rem; align-items: center; flex-wrap: wrap; }
.nome { flex-basis: 100%; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
</style>
