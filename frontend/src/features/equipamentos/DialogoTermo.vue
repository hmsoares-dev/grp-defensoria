<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { baixarArquivo } from '../obras/obras'
import type { Entrega } from './equipamentos'

/** Texto do termo, para copiar para o SEI ou baixar em Word. */
const props = defineProps<{ entrega: Entrega; devolucao: boolean }>()
const emit = defineEmits<{ fechar: [] }>()
const $q = useQuasar()
const texto = computed(() => (props.devolucao ? props.entrega.termoDevolucao : props.entrega.termoRecebimento) ?? '')
const sei = computed(() => (props.devolucao ? props.entrega.seiDevolucao : props.entrega.sei))
const erro = ref<string | null>(null)
const baixando = ref(false)

async function copiar() {
  try {
    await navigator.clipboard.writeText(texto.value)
    $q.notify({ message: 'Texto copiado. Agora cole no documento do SEI.', color: 'primary', icon: 'sym_r_check_circle', timeout: 3000 })
  } catch {
    erro.value = 'O navegador não deixou copiar. Selecione o texto e use Ctrl+C.'
  }
}
async function baixar() {
  erro.value = null
  baixando.value = true
  try {
    await baixarArquivo(`/equipamentos/entregas/${props.entrega.id}/termo-${props.devolucao ? 'devolucao' : 'recebimento'}`, 'termo.docx')
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível baixar o termo.'
  } finally {
    baixando.value = false
  }
}
</script>

<template>
  <q-card class="dialogo" role="dialog" aria-labelledby="titulo-termo">
    <q-card-section>
      <h2 id="titulo-termo" class="titulo-dialogo">{{ devolucao ? 'Termo de devolução' : 'Termo de recebimento' }}</h2>
      <p class="texto-secundario q-mb-none">
        <template v-if="sei">Assinado no SEI {{ sei }}. Este é o texto guardado, que não muda mais.</template>
        <template v-else>Copie para um documento do SEI, colha a assinatura lá e depois informe aqui o número.</template>
      </p>
    </q-card-section>
    <q-card-section class="q-pt-none corpo"><div class="folha" tabindex="0" role="document" aria-label="Texto do termo">{{ texto }}</div></q-card-section>
    <q-card-section v-if="erro" class="q-pt-none"><p role="alert" class="aviso aviso--alerta q-mb-none"><q-icon name="sym_r_error" />{{ erro }}</p></q-card-section>
    <q-card-actions align="right">
      <q-btn flat color="primary" no-caps label="Fechar" @click="emit('fechar')" />
      <q-btn outline color="primary" no-caps icon="sym_r_download" label="Baixar em Word" :loading="baixando" @click="baixar" />
      <q-btn unelevated color="primary" no-caps icon="sym_r_content_copy" label="Copiar texto" @click="copiar" />
    </q-card-actions>
  </q-card>
</template>

<style scoped>
.dialogo { width: 720px; max-width: 95vw; }
.corpo { max-height: 65vh; overflow-y: auto; }
.folha { white-space: pre-line; border: 1px solid var(--grp-borda); border-radius: 8px; padding: 20px; }
</style>
