<script setup lang="ts">
import { computed, ref } from 'vue'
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
  definir.reset()
  if (fechado) {
    motivo.value = ''
    reabrindo.value = mes
    return
  }
  definir.mutate({ exercicio: props.exercicio, mes, fechado: true })
}

/** Mês que a pessoa pediu para reabrir: falta o motivo. */
const reabrindo = ref<number | null>(null)
const motivo = ref('')
const dialogoAberto = computed({
  get: () => reabrindo.value !== null,
  set: (v) => {
    if (!v) reabrindo.value = null
  },
})

function confirmarReabertura() {
  if (!props.exercicio || reabrindo.value === null) return
  definir.mutate(
    { exercicio: props.exercicio, mes: reabrindo.value, fechado: false, motivo: motivo.value.trim() },
    { onSuccess: () => (reabrindo.value = null) },
  )
}

/** Mês que ainda não começou não pode ser fechado. */
function futuro(mes: number) {
  const hoje = new Date()
  return (props.exercicio ?? 0) * 12 + mes > hoje.getFullYear() * 12 + hoje.getMonth() + 1
}

function dica(m: { fechado: boolean; alteradoPor: string | null; alteradoEm: string | null; motivoReabertura?: string | null }) {
  if (!m.alteradoPor || !m.alteradoEm) return m.fechado ? 'Fechado' : 'Aberto'
  const porque = m.motivoReabertura ? `. Motivo: ${m.motivoReabertura}` : ''
  return `${m.fechado ? 'Fechado' : 'Reaberto'} por ${m.alteradoPor} em ${formatarData(m.alteradoEm.slice(0, 10))}${porque}`
}
</script>

<template>
  <div v-if="exercicio" class="meses">
    <div class="row items-baseline justify-between q-mb-sm">
      <h2 class="meses__titulo">Meses de {{ exercicio }}</h2>
      <span class="texto-secundario meses__nota">Mês fechado não aceita lançamento de receita prevista nem arrecadada, estorno nem exclusão.</span>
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
          v-if="!somenteLeitura && (m.fechado || !futuro(m.mes))"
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
    <p v-if="erro && !dialogoAberto" role="alert" class="aviso aviso--alerta q-mt-sm q-mb-none"><q-icon name="sym_r_error" />{{ erro }}</p>

    <q-dialog v-model="dialogoAberto">
      <q-card v-if="reabrindo !== null" class="dialogo" role="dialog" aria-labelledby="titulo-reabrir">
        <q-card-section>
          <h2 id="titulo-reabrir" class="titulo-dialogo">Reabrir {{ MESES[reabrindo - 1] }} de {{ exercicio }}</h2>
        </q-card-section>
        <q-card-section class="q-gutter-y-md">
          <p class="q-mb-none">O mês volta a aceitar mudanças, e os totais dele podem mudar. O motivo fica na trilha de auditoria.</p>
          <q-input v-model="motivo" type="textarea" rows="3" maxlength="500" label="Motivo da reabertura *" outlined autofocus />
          <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>
        </q-card-section>
        <q-card-actions align="right" class="q-pa-md">
          <q-btn v-close-popup outline color="primary" label="Cancelar" />
          <q-btn
            unelevated
            color="primary"
            label="Confirmar reabertura"
            :disable="!motivo.trim()"
            :loading="definir.isPending.value"
            @click="confirmarReabertura"
          />
        </q-card-actions>
      </q-card>
    </q-dialog>
  </div>
</template>

<style scoped>
.meses { border: 1px solid var(--grp-borda); border-radius: 8px; padding: 0.75rem 1rem; }
.dialogo { width: 100%; max-width: 480px; }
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
