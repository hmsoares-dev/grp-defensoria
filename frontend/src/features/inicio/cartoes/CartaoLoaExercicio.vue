<script setup lang="ts">
import { computed } from 'vue'
import { SITUACOES_LOA, useLoas } from '../../orcamento/orcamento'
import { formatarMoeda } from '../../receita/formato'

const { data, isLoading, isError } = useLoas()
const ano = new Date().getFullYear()
/** LOA do exercício atual; se ainda não existir, a do próximo (em elaboração). */
const loa = computed(() => {
  const loas = data.value ?? []
  return loas.find((l) => l.exercicio === ano) ?? loas.find((l) => l.exercicio === ano + 1) ?? null
})
</script>

<template>
  <p v-if="isLoading" class="texto-secundario">Carregando…</p>
  <p v-else-if="isError" class="texto-alerta">Não foi possível carregar a LOA.</p>
  <p v-else-if="!loa" class="texto-secundario">Nenhuma LOA cadastrada para {{ ano }} ou {{ ano + 1 }}.</p>
  <template v-else>
    <p class="q-mb-sm">
      <strong>LOA {{ loa.exercicio }}</strong>
      <span class="situacao q-ml-sm" :class="{ 'situacao--publicada': loa.situacao === 'PUBLICADA' }">
        {{ SITUACOES_LOA[loa.situacao] }}
      </span>
    </p>
    <dl class="numeros">
      <div>
        <dt>Despesa fixada</dt>
        <dd>{{ formatarMoeda(loa.despesaFixada) }}</dd>
      </div>
      <div>
        <dt>Dotações</dt>
        <dd>{{ loa.quantidadeDotacoes }}</dd>
      </div>
    </dl>
    <p v-if="loa.numeroLei" class="sobretitulo q-mb-none">Lei nº {{ loa.numeroLei }}</p>
  </template>
</template>
