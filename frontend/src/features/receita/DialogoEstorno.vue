<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ErroApi } from '../../api/cliente'
import { type Arrecadacao, useEstornarArrecadacao } from './arrecadacao'
import { formatarData, formatarMoeda } from './formato'

const props = defineProps<{ receita: Arrecadacao | null }>()
const emit = defineEmits<{ fechar: [] }>()

const motivo = ref('')
const estornar = useEstornarArrecadacao()
const aberto = computed({
  get: () => props.receita !== null,
  set: (v) => {
    if (!v) emit('fechar')
  },
})
watch(
  () => props.receita,
  () => {
    motivo.value = ''
    estornar.reset()
  },
)

const erro = computed(() => {
  const e = estornar.error.value
  if (!e) return null
  return e instanceof ErroApi ? e.message : 'Não foi possível estornar.'
})

function confirmar() {
  if (!props.receita) return
  estornar.mutate({ id: props.receita.id, motivo: motivo.value.trim() }, { onSuccess: () => emit('fechar') })
}
</script>

<template>
  <q-dialog v-model="aberto">
    <q-card v-if="receita" class="dialogo" role="dialog" aria-labelledby="titulo-estorno">
      <q-card-section>
        <h2 id="titulo-estorno" class="titulo-dialogo">Estornar receita</h2>
      </q-card-section>
      <q-card-section class="q-gutter-y-md">
        <p class="q-mb-none">
          {{ formatarMoeda(receita.valor) }} de {{ formatarData(receita.dataCredito) }}, natureza
          {{ receita.natureza.codigo }}. O lançamento fica registrado como estornado e sai dos totais.
        </p>
        <q-input v-model="motivo" type="textarea" rows="3" label="Motivo do estorno *" outlined autofocus />
        <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>
      </q-card-section>
      <q-card-actions align="right" class="q-pa-md">
        <q-btn v-close-popup outline color="primary" label="Cancelar" />
        <q-btn
          unelevated
          color="negative"
          label="Confirmar estorno"
          :disable="!motivo.trim()"
          :loading="estornar.isPending.value"
          @click="confirmar"
        />
      </q-card-actions>
    </q-card>
  </q-dialog>
</template>

<style scoped>
.dialogo { width: 100%; max-width: 480px; }
</style>
