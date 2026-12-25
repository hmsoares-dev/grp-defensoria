<script setup lang="ts">
import { useDialogPluginComponent } from 'quasar'
import { ref } from 'vue'
import { JUSTIFICATIVA_MAXIMA, JUSTIFICATIVA_MINIMA, type PedidoLiberacao } from '../api/liberacao'

/** Liberação do Administrador Geral: explica a consequência e exige a justificativa, que vai para a Auditoria. */
const props = defineProps<{ pedido: PedidoLiberacao }>()
defineEmits([...useDialogPluginComponent.emits])
const plugin = useDialogPluginComponent()
const { onDialogHide, onDialogOK, onDialogCancel } = plugin

const justificativa = ref(props.pedido.justificativa)
const erro = ref<string | null>(null)

function liberar() {
  const texto = justificativa.value.trim()
  erro.value = texto.length < JUSTIFICATIVA_MINIMA ? `Escreva a justificativa com pelo menos ${JUSTIFICATIVA_MINIMA} letras` : null
  if (!erro.value) onDialogOK(texto)
}
</script>

<template>
  <q-dialog :ref="plugin.dialogRef" persistent @hide="onDialogHide">
    <q-card class="dialogo" role="alertdialog" aria-labelledby="titulo-liberacao" aria-describedby="texto-liberacao">
      <q-form novalidate @submit.prevent="liberar">
        <q-card-section>
          <p class="sobretitulo">Administrador Geral</p>
          <h2 id="titulo-liberacao" class="titulo-dialogo">Liberar: {{ pedido.regra }}</h2>
        </q-card-section>
        <q-card-section class="q-pt-none">
          <p id="texto-liberacao">{{ pedido.mensagem }}</p>
          <q-input
            v-model="justificativa"
            type="textarea"
            autogrow
            autofocus
            outlined
            label="Justificativa *"
            :maxlength="JUSTIFICATIVA_MAXIMA"
            counter
            hint="Fica guardada na Auditoria com o seu nome, a data e a hora"
            :error="!!erro"
            :error-message="erro ?? undefined"
          />
        </q-card-section>
        <q-card-actions align="right" class="q-pa-md">
          <q-btn outline color="primary" label="Cancelar" @click="onDialogCancel" />
          <q-btn type="submit" unelevated color="negative" icon="sym_r_key" label="Liberar e gravar" />
        </q-card-actions>
      </q-form>
    </q-card>
  </q-dialog>
</template>

<style scoped>
.dialogo { width: 100%; max-width: 600px; }
</style>
