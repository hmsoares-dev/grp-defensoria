<script setup lang="ts">
import { computed } from 'vue'
import { ALERTAS, type AlertaVencimento, textoVencimento } from './contratos'

/** Aviso de vencimento com a cor da faixa (vencido, até 30, 31 a 75, 76 a 120, 121 a 150 dias). */
const props = defineProps<{ alerta: AlertaVencimento | null; dias: number; rotulo?: string }>()
const classe = computed(() => (props.alerta ? `selo--${props.alerta.toLowerCase().replaceAll('_', '-')}` : ''))
</script>

<template>
  <span v-if="alerta" class="selo" :class="classe" :title="ALERTAS[alerta]">
    <q-icon :name="alerta === 'VENCIDO' || alerta === 'ATE_30_DIAS' ? 'sym_r_warning' : 'sym_r_schedule'" size="16px" />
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
.selo--ate-30-dias {
  color: var(--grp-alerta);
  background: #fdf1ee;
}
.selo--de-31-a-75-dias {
  border-color: #b26b00;
  background: #fff6e5;
}
.selo--de-31-a-75-dias .q-icon { color: #b26b00; }
.selo--de-76-a-120-dias {
  border-color: var(--grp-interface);
  background: var(--grp-fundo-creme);
}
.selo--de-76-a-120-dias .q-icon { color: var(--grp-interface); }
.selo--de-121-a-150-dias {
  border-style: dashed;
  border-color: var(--grp-texto-secundario);
}
</style>
