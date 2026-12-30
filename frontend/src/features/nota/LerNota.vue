<script setup lang="ts">
import { computed, ref } from 'vue'
import { ErroApi, postForm } from '../../api/cliente'
import { formatarDocumento } from '../../componentes/documento'
import { formatarMoeda } from '../receita/formato'
import { avisosDaNota, faltaNaNota, type NotaLida } from './nota'

/** Lê o XML ou o PDF da nota para o formulário de ateste. O arquivo não é guardado; quem atesta confere o que veio. */
const props = defineProps<{ fornecedores?: { documento: string; nome: string }[] }>()
const emit = defineEmits<{ lida: [nota: NotaLida] }>()

const seletor = ref<HTMLInputElement>()
const nota = ref<NotaLida | null>(null)
const erro = ref<string | null>(null)
const lendo = ref(false)
const avisos = computed(() => (nota.value ? avisosDaNota(nota.value, props.fornecedores) : []))

async function ler(evento: Event) {
  const campo = evento.target as HTMLInputElement
  const arquivo = campo.files?.[0]
  campo.value = ''
  if (!arquivo) return
  nota.value = null
  erro.value = null
  lendo.value = true
  try {
    const corpo = new FormData()
    corpo.append('arquivo', arquivo)
    nota.value = await postForm<NotaLida>('/notas-fiscais/leitura', corpo)
    emit('lida', nota.value)
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível ler o arquivo.'
  } finally {
    lendo.value = false
  }
}
</script>

<template>
  <div class="col-12">
    <input ref="seletor" type="file" accept=".xml,.pdf,text/xml,application/xml,application/pdf" class="hidden" aria-label="Arquivo da nota fiscal, em XML ou PDF" @change="ler" />
    <q-btn outline no-caps color="primary" icon="sym_r_upload_file" label="Preencher pela nota (XML ou PDF)" :loading="lendo" @click="seletor?.click()" />
    <span v-if="!nota && !erro" class="texto-secundario q-ml-sm">Lê número, emissão e valor. Opcional.</span>
    <p v-if="nota" role="status" class="aviso q-mt-sm q-mb-none">
      <q-icon name="sym_r_check_circle" />
      <span>
        {{ nota.modelo }} {{ nota.numero }}<template v-if="nota.valor !== null">, {{ formatarMoeda(nota.valor) }}</template><template v-if="nota.emitenteDocumento">,
          emitida por {{ nota.emitenteNome ? `${nota.emitenteNome} (${formatarDocumento(nota.emitenteDocumento)})` : formatarDocumento(nota.emitenteDocumento) }}</template>.
        <template v-if="faltaNaNota(nota)">Não achei no arquivo: {{ faltaNaNota(nota) }}. </template>Confira os campos abaixo.
      </span>
    </p>
    <p v-for="a in avisos" :key="a" role="alert" class="aviso aviso--alerta q-mt-sm q-mb-none"><q-icon name="sym_r_warning" />{{ a }}</p>
    <p v-if="erro" role="alert" class="aviso aviso--alerta q-mt-sm q-mb-none"><q-icon name="sym_r_error" />{{ erro }}</p>
  </div>
</template>
