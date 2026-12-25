<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ErroApi } from '../../api/cliente'
import { type Arrecadacao, textoNatureza, useExcluirArrecadacao } from './arrecadacao'
import { formatarData, formatarMoeda } from './formato'

const props = defineProps<{ receita: Arrecadacao | null }>()
const emit = defineEmits<{ fechar: []; excluida: [] }>()

const motivo = ref('')
const excluir = useExcluirArrecadacao()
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
    excluir.reset()
  },
)

const erro = computed(() => {
  const e = excluir.error.value
  if (!e) return null
  return e instanceof ErroApi ? e.message : 'Não foi possível excluir.'
})

function confirmar() {
  if (!props.receita) return
  excluir.mutate(
    { id: props.receita.id, motivo: motivo.value.trim() },
    {
      onSuccess: () => {
        emit('excluida')
        emit('fechar')
      },
    },
  )
}
</script>

<template>
  <q-dialog v-model="aberto">
    <q-card v-if="receita" class="dialogo" role="dialog" aria-labelledby="titulo-exclusao">
      <q-card-section>
        <h2 id="titulo-exclusao" class="titulo-dialogo">Excluir lançamento</h2>
      </q-card-section>
      <q-card-section class="q-gutter-y-md">
        <p class="q-mb-none">
          {{ formatarMoeda(receita.valor) }} de {{ formatarData(receita.dataCredito) }}
          ({{ textoNatureza(receita) }}).
        </p>
        <p class="aviso aviso--alerta q-mb-none">
          <q-icon name="sym_r_warning" />
          Diferente do estorno, o lançamento sai das telas e dos totais. Ele fica guardado apenas no Histórico de
          exclusões, com o motivo, a data e o seu usuário.
        </p>
        <q-input v-model="motivo" type="textarea" rows="3" label="Motivo da exclusão *" outlined autofocus />
        <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>
      </q-card-section>
      <q-card-actions align="right" class="q-pa-md">
        <q-btn v-close-popup outline color="primary" label="Cancelar" />
        <q-btn
          unelevated
          color="negative"
          label="Confirmar exclusão"
          :disable="!motivo.trim()"
          :loading="excluir.isPending.value"
          @click="confirmar"
        />
      </q-card-actions>
    </q-card>
  </q-dialog>
</template>

<style scoped>
.dialogo { width: 100%; max-width: 480px; }
</style>
