<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, onMounted, ref } from 'vue'
import CartaoEnvio from './CartaoEnvio.vue'
import { chamar, comArquivo, type Envio, erroDoPdf, type Formulario, mensagemDe, type TipoDocumento } from './portal'

/** Os tipos de documento do contrato no mês: a pessoa clica no tipo, escolhe o PDF e envia. */
const props = defineProps<{ contratoId: number; mes: string; opcoes: Formulario; enviados: Envio[] }>()
const emit = defineEmits<{ enviado: [Envio] }>()
const $q = useQuasar()
const tipos = ref<TipoDocumento[] | null>(null)
const seletor = ref<HTMLInputElement>()
const escolhido = ref<string | null>(null)
const arquivo = ref<File | null>(null)
const erro = ref<string | null>(null)
const enviando = ref(false)

onMounted(async () => {
  try {
    tipos.value = await chamar<TipoDocumento[]>('GET', `/contratos/${props.contratoId}/documentos?mes=${props.mes}`)
  } catch (e) {
    erro.value = mensagemDe(e)
  }
})

const doTipo = (codigo: string) => props.enviados.filter((e) => e.documentoCodigo === codigo)
const jaTem = (codigo: string) => doTipo(codigo).some((e) => e.situacao !== 'DEVOLVIDA')
/** Enviados de tipos que o contrato deixou de pedir: continuam à vista. */
const deOutrosTipos = computed(() => props.enviados.filter((e) => !tipos.value?.some((t) => t.codigo === e.documentoCodigo)))
const pedidos = computed(() => (tipos.value ?? []).filter((t) => t.pedido))
/** Só avisa: não impede enviar a nota. */
const falta = computed(() => {
  const faltam = pedidos.value.filter((t) => !jaTem(t.codigo)).map((t) => t.codigo)
  if (props.opcoes.regraDocumentos === 'TODAS') return faltam
  return props.opcoes.regraDocumentos === 'AO_MENOS_UMA' && faltam.length === pedidos.value.length ? faltam : []
})

function escolher(codigo: string) {
  if (enviando.value) return
  desistir()
  escolhido.value = codigo
  seletor.value!.value = ''
  seletor.value!.click()
}

function receber(evento: Event) {
  const f = (evento.target as HTMLInputElement).files?.[0]
  if (!f) return
  erro.value = erroDoPdf(f, props.opcoes.tamanhoMaximoMb)
  arquivo.value = erro.value ? null : f
}

function desistir() {
  escolhido.value = null
  arquivo.value = null
  erro.value = null
}

async function enviar() {
  enviando.value = true
  erro.value = null
  try {
    const dados = { contratoId: props.contratoId, mesReferencia: props.mes, tipo: escolhido.value }
    const envio = await chamar<Envio>('POST', '/documentos', comArquivo(dados, arquivo.value!))
    emit('enviado', envio)
    desistir()
    $q.notify({ type: 'positive', message: `Documento enviado. Protocolo ${envio.protocolo}.` })
  } catch (e) {
    erro.value = mensagemDe(e)
  } finally {
    enviando.value = false
  }
}
</script>

<template>
  <p v-if="!tipos && !erro" class="texto-secundario">Carregando…</p>
  <p v-else-if="!tipos" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>
  <template v-else>
    <p class="texto-secundario">
      Clique no tipo de documento e escolha o PDF, de até {{ opcoes.tamanhoMaximoMb }} MB<template v-if="opcoes.exigeTexto">. Use o original, não o digitalizado</template>.
    </p>
    <input ref="seletor" type="file" accept=".pdf,application/pdf" hidden aria-label="PDF do documento" @change="receber" />
    <ul class="tipos">
      <li v-for="t in tipos" :key="t.codigo" class="tipo">
        <button type="button" class="tipo__botao" :disabled="enviando" @click="escolher(t.codigo)">
          <q-icon :name="jaTem(t.codigo) ? 'sym_r_check_circle' : 'sym_r_upload_file'" size="24px" />
          <span class="tipo__nome">{{ t.nome }}</span>
          <span v-if="falta.includes(t.codigo)" class="tipo__falta">Falta enviar</span>
          <span class="tipo__acao">{{ doTipo(t.codigo).length ? 'Juntar outro' : 'Juntar arquivo' }}</span>
        </button>
        <div v-if="escolhido === t.codigo && (arquivo || erro)" class="tipo__corpo">
          <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>
          <div v-if="arquivo" class="row items-center justify-between q-gutter-y-sm">
            <span class="tipo__arquivo"><q-icon name="sym_r_picture_as_pdf" /> {{ arquivo.name }}</span>
            <span class="row q-gutter-x-sm">
              <q-btn outline color="primary" label="Cancelar" :disable="enviando" @click="desistir" />
              <q-btn unelevated color="primary" icon="sym_r_send" label="Enviar documento" :loading="enviando" @click="enviar" />
            </span>
          </div>
        </div>
        <ul v-if="doTipo(t.codigo).length" class="tipo__corpo enviados"><CartaoEnvio v-for="e in doTipo(t.codigo)" :key="e.id" :envio="e" /></ul>
      </li>
    </ul>
    <ul v-if="deOutrosTipos.length" class="enviados q-mt-sm"><CartaoEnvio v-for="e in deOutrosTipos" :key="e.id" :envio="e" /></ul>
  </template>
</template>

<style scoped>
.tipos, .enviados { list-style: none; margin: 0; padding: 0; display: grid; gap: 0.5rem; }
.tipo { border: 1px solid var(--grp-borda); border-radius: 8px; overflow: hidden; }
.tipo__botao {
  display: flex; flex-wrap: wrap; align-items: center; gap: 0.35rem 0.75rem; width: 100%; min-height: 48px; padding: 0.6rem 1rem;
  border: 0; background: transparent; color: var(--grp-primario); font: inherit; text-align: left; cursor: pointer;
}
.tipo__botao:hover { text-decoration: underline; }
.tipo__botao:focus-visible { outline: 2px solid var(--grp-primario); outline-offset: -3px; }
.tipo__nome { flex: 1 1 12rem; font-weight: 600; }
.tipo__falta { color: var(--grp-alerta); font-size: 0.9rem; }
.tipo__acao { text-decoration: underline; font-size: 0.9rem; }
.tipo__corpo { padding: 0 1rem 0.75rem; }
.tipo__arquivo { overflow-wrap: anywhere; }
</style>
