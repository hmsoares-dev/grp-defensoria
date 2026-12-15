<script setup lang="ts">
import { computed } from 'vue'
import { ErroApi } from '../../api/cliente'
import { formatarData, MESES } from '../receita/formato'
import { useDefinirMes, useMeses } from './previsao'

/** Os 12 meses do exercício (aberto/fechado). Com somenteLeitura, esconde os botões de fechar/reabrir. */
const props = defineProps<{ exercicio: number | null; somenteLeitura?: boolean }>()
const meses = useMeses(() => props.exercicio)
const definir = useDefinirMes()

const erro = computed(() => {
  const e = definir.error.value
  if (!e) return null
  return e instanceof ErroApi ? e.message : 'Não foi possível alterar o mês.'
})

function alternar(mes: number, fechado: boolean) {
  if (!props.exercicio) return
  definir.mutate({ exercicio: props.exercicio, mes, fechado: !fechado })
}

function dica(m: { fechado: boolean; alteradoPor: string | null; alteradoEm: string | null }) {
  if (!m.alteradoPor || !m.alteradoEm) return m.fechado ? 'Fechado' : 'Aberto'
  return `${m.fechado ? 'Fechado' : 'Reaberto'} por ${m.alteradoPor} em ${formatarData(m.alteradoEm.slice(0, 10))}`
}
</script>

<template>
  <div v-if="exercicio" class="meses">
    <div class="row items-baseline justify-between q-mb-sm">
      <h2 class="meses__titulo">Meses de {{ exercicio }}</h2>
      <span class="texto-secundario meses__nota">Mês fechado não aceita lançamento de receita prevista nem arrecadada. Só o Administrador fecha e reabre.</span>
    </div>
    <div v-if="meses.data.value" class="meses__lista">
      <div
        v-for="m in meses.data.value"
        :key="m.mes"
        class="mes"
        :class="{ 'mes--fechado': m.fechado }"
        :title="dica(m)"
      >
        <span class="mes__nome">{{ MESES[m.mes - 1]?.slice(0, 3) }}</span>
        <span class="mes__situacao">
          <q-icon :name="m.fechado ? 'sym_r_lock' : 'sym_r_lock_open'" size="xs" :class="{ 'icone-interface': !m.fechado }" />
          {{ m.fechado ? 'Fechado' : 'Aberto' }}
        </span>
        <q-btn
          v-if="!somenteLeitura"
          flat
          dense
          no-caps
          size="sm"
          color="primary"
          :label="m.fechado ? 'Reabrir' : 'Fechar'"
          :aria-label="`${m.fechado ? 'Reabrir' : 'Fechar'} ${MESES[m.mes - 1]}`"
          :loading="definir.isPending.value && definir.variables.value?.mes === m.mes"
          @click="alternar(m.mes, m.fechado)"
        />
      </div>
    </div>
    <p v-if="erro" role="alert" class="aviso aviso--alerta q-mt-sm q-mb-none"><q-icon name="sym_r_error" />{{ erro }}</p>
  </div>
</template>

<style scoped>
.meses { border: 1px solid var(--grp-borda); border-radius: 8px; padding: 0.75rem 1rem; }
.meses__titulo { font-size: 1rem; margin: 0; }
.meses__nota { font-size: 0.8rem; }
.meses__lista { display: grid; grid-template-columns: repeat(auto-fill, minmax(92px, 1fr)); gap: 0.5rem; }
.mes {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 0.1rem;
  padding: 0.35rem 0.25rem;
  border: 1px solid var(--grp-borda);
  border-top: 3px solid var(--grp-interface);
  border-radius: 6px;
}
.mes--fechado { border-top-color: var(--grp-texto-secundario); background: var(--grp-fundo-creme); }
.mes__nome { font-weight: 700; text-transform: capitalize; }
.mes__situacao { font-size: 0.8rem; color: var(--grp-texto-secundario); display: flex; gap: 0.2rem; align-items: center; }
</style>
