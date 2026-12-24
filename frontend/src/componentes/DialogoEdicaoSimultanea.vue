<script setup lang="ts">
import { useDialogPluginComponent } from 'quasar'
import { computed } from 'vue'
import type { Conflito } from '../api/edicaoSimultanea'

const props = defineProps<{ conflito: Conflito }>()
defineEmits([...useDialogPluginComponent.emits])
const plugin = useDialogPluginComponent()
const { onDialogHide, onDialogOK, onDialogCancel } = plugin

const quando = computed(() =>
  props.conflito.alteradoEm
    ? new Date(props.conflito.alteradoEm).toLocaleString('pt-BR', {
        dateStyle: 'short',
        timeStyle: 'short',
        timeZone: 'America/Sao_Paulo',
      })
    : null,
)
</script>

<template>
  <q-dialog :ref="plugin.dialogRef" @hide="onDialogHide">
    <q-card class="dialogo" role="alertdialog" aria-labelledby="titulo-edicao" aria-describedby="texto-edicao">
      <q-card-section>
        <h2 id="titulo-edicao" class="titulo-dialogo">Outra pessoa mexeu neste registro</h2>
      </q-card-section>
      <q-card-section id="texto-edicao" class="q-pt-none">
        <p>{{ conflito.mensagem }}</p>
        <p v-if="conflito.alteradoPor">
          Última alteração: <strong>{{ conflito.alteradoPor }}</strong><template v-if="quando">, em {{ quando }}</template>.
        </p>
        <p class="q-mb-none">
          Se você gravar mesmo assim, valem os dados do seu formulário e a alteração da outra pessoa se perde nesses campos.
        </p>
      </q-card-section>
      <q-card-actions align="right" class="q-pa-md q-gutter-y-sm">
        <q-btn flat color="primary" label="Gravar mesmo assim" @click="onDialogOK('gravar')" />
        <q-btn outline color="primary" label="Descartar a minha e ver a atual" @click="onDialogOK('ver-atual')" />
        <q-btn autofocus unelevated color="primary" label="Voltar ao formulário" @click="onDialogCancel" />
      </q-card-actions>
    </q-card>
  </q-dialog>
</template>

<style scoped>
.dialogo { width: 100%; max-width: 640px; }
</style>
