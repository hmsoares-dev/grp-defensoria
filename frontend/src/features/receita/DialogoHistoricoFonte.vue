<script setup lang="ts">
import { useMutation, useQueryClient } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'
import { deleteJson, ErroApi } from '../../api/cliente'
import type { ItemClassificacao } from './DialogoClassificacao.vue'
import { formatarData, hojeIso } from './formato'

/** Códigos e nomes que a fonte já teve, com início, fim e motivo. */
const props = defineProps<{ fonte: ItemClassificacao | null; podeCancelar: boolean }>()
const aberto = defineModel<boolean>({ required: true })

const periodos = computed(() => props.fonte?.nomenclaturas ?? [])
const erro = ref<string | null>(null)
watch(aberto, () => (erro.value = null))

const cliente = useQueryClient()
const cancelar = useMutation({
  mutationFn: () => deleteJson(`/fontes-recurso/${props.fonte!.id}/mudanca-marcada`),
  onSuccess: () => cliente.invalidateQueries(),
})
async function cancelarMudanca() {
  erro.value = null
  try {
    await cancelar.mutateAsync()
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível cancelar. Tente novamente.'
  }
}
</script>

<template>
  <q-dialog v-model="aberto">
    <q-card v-if="fonte" class="dialogo" role="dialog" aria-labelledby="titulo-historico-fonte">
      <q-card-section>
        <h2 id="titulo-historico-fonte" class="titulo-dialogo">Histórico da fonte {{ fonte.codigo }}</h2>
      </q-card-section>
      <q-card-section class="q-pt-none q-gutter-y-md">
        <div v-for="p in periodos" :key="p.id">
          <strong>{{ formatarData(p.inicio) }} {{ p.fim ? `a ${formatarData(p.fim)}` : 'em diante' }}</strong>
          <div><span class="codigo">{{ p.codigo }}</span> - {{ p.descricao }}</div>
          <div class="texto-secundario">
            {{ p.motivo }} Registrado por {{ ['migracao', 'carga-inicial'].includes(p.registradoPor) ? 'Instalação do GRP' : p.registradoPor }}.
          </div>
          <q-btn
            v-if="podeCancelar && p.inicio > hojeIso()"
            flat
            dense
            no-caps
            color="primary"
            label="Cancelar mudança"
            :loading="cancelar.isPending.value"
            @click="cancelarMudanca"
          />
        </div>
        <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>
      </q-card-section>
      <q-card-actions align="right" class="q-pa-md">
        <q-btn v-close-popup outline color="primary" label="Fechar" />
      </q-card-actions>
    </q-card>
  </q-dialog>
</template>

<style scoped>
.dialogo { width: 100%; max-width: 600px; }
</style>
