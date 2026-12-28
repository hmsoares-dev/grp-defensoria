<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, ref } from 'vue'
import { chamar, comArquivo, type Envio, erroDoPdf, type Formulario, mensagemDe } from './portal'

const props = defineProps<{ contratoId: number; mes: string; opcoes: Formulario }>()
const emit = defineEmits<{ enviado: [Envio] }>()
const $q = useQuasar()
const tipo = ref<string | null>(null)
const arquivo = ref<File | null>(null)
const erros = ref<{ tipo?: string; arquivo?: string }>({})
const erro = ref<string | null>(null)
const enviando = ref(false)
const aberto = ref(false)
const tipos = computed(() => props.opcoes.documentos.map((d) => ({ value: d.codigo, label: d.nome })))

function fechar() {
  tipo.value = null
  arquivo.value = null
  erros.value = {}
  erro.value = null
  aberto.value = false
}

async function enviar() {
  erro.value = null
  const doPdf = erroDoPdf(arquivo.value, props.opcoes.tamanhoMaximoMb)
  erros.value = { ...(tipo.value ? {} : { tipo: 'Escolha o tipo do documento' }), ...(doPdf ? { arquivo: doPdf } : {}) }
  if (Object.keys(erros.value).length) return
  enviando.value = true
  try {
    const dados = { contratoId: props.contratoId, mesReferencia: props.mes, tipo: tipo.value }
    const envio = await chamar<Envio>('POST', '/documentos', comArquivo(dados, arquivo.value!))
    emit('enviado', envio)
    fechar()
    $q.notify({ type: 'positive', message: `Documento enviado. Protocolo ${envio.protocolo}.` })
  } catch (e) {
    erro.value = mensagemDe(e)
  } finally {
    enviando.value = false
  }
}
</script>

<template>
  <q-btn v-if="!aberto" outline color="primary" icon="sym_r_add" label="Incluir documento" @click="aberto = true" />
  <q-form v-else aria-label="Novo documento" @submit.prevent="enviar">
    <div class="row q-col-gutter-x-md">
      <q-select v-model="tipo" class="col-12 col-sm-6" :options="tipos" emit-value map-options label="Tipo do documento *" outlined :error="!!erros.tipo" :error-message="erros.tipo" />
      <q-file v-model="arquivo" class="col-12 col-sm-6" accept=".pdf,application/pdf" label="PDF do documento *" outlined clearable clear-icon="sym_r_close" :error="!!erros.arquivo" :error-message="erros.arquivo">
        <template #prepend><q-icon name="sym_r_picture_as_pdf" /></template>
      </q-file>
    </div>
    <p class="texto-secundario q-mt-none">Até {{ opcoes.tamanhoMaximoMb }} MB<template v-if="opcoes.exigeTexto">, em PDF original, não digitalizado</template>.</p>
    <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>
    <div class="row justify-end q-gutter-sm">
      <q-btn outline color="primary" label="Cancelar" @click="fechar" />
      <q-btn type="submit" unelevated color="primary" icon="sym_r_send" label="Enviar documento" :loading="enviando" />
    </div>
  </q-form>
</template>
