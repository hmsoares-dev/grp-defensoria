<script setup lang="ts">
import { computed } from 'vue'
import { type AlertaVencimento, textoVencimento } from './contratos'

/** Aviso de vencimento com a cor da faixa (os dias de cada uma são regras do sistema). */
const props = defineProps<{ alerta: AlertaVencimento | null; dias: number; rotulo?: string }>()
const classe = computed(() => (props.alerta ? `selo--${props.alerta.toLowerCase().replaceAll('_', '-')}` : ''))
</script>

<template>
  <span v-if="alerta" class="selo" :class="classe">
    <q-icon :name="alerta === 'VENCIDO' || alerta === 'FAIXA_1' ? 'sym_r_warning' : 'sym_r_schedule'" size="16px" />
    {{ rotulo ?? textoVencimento(dias) }}
  </span>
</template>

<style scoped>
.selo {
  display: inline-flex;
  align-items: center;
  gap: 0.25rem;
  padding: 0.05rem 0.5rem;
  border-radius: 999px;
  font-size: 0.78rem;
  font-weight: 600;
  white-space: nowrap;
  color: var(--grp-texto);
  border: 1px solid currentColor;
}
.selo--vencido,
.selo--faixa-1 {
  color: var(--grp-alerta);
  background: color-mix(in srgb, var(--grp-alerta) 6%, var(--grp-fundo));
}
.selo--faixa-2 {
  border-color: var(--grp-atencao);
  background: color-mix(in srgb, var(--grp-atencao) 10%, var(--grp-fundo));
}
.selo--faixa-2 .q-icon { color: var(--grp-atencao); }
.selo--faixa-3 {
  border-color: var(--grp-interface);
  background: var(--grp-fundo-creme);
}
.selo--faixa-3 .q-icon { color: var(--grp-interface); }
.selo--faixa-4 {
  border-style: dashed;
  border-color: var(--grp-texto-secundario);
}
</style>
