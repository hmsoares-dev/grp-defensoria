<script setup lang="ts">
import { type QSelect, useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { z } from 'zod'
import { validar } from '../componentes/validacao'
import { hojeIso, lerValor } from '../features/receita/formato'
import { chamar, comArquivo, type Envio, erroDoPdf, ErroPortal, type Formulario, mensagemDe } from './portal'

const props = defineProps<{ contratoId: number; mes: string; opcoes: Formulario; primeira: boolean }>()
const emit = defineEmits<{ enviada: [Envio] }>()
const $q = useQuasar()
const vazio = () => ({ numeroNota: '', dataEmissao: '', valor: '', unidades: [] as string[], arquivo: null as File | null })
const form = reactive(vazio())
const aberto = ref(false)
const erros = ref<Record<string, string>>({})
const erro = ref<string | null>(null)
const enviando = ref(false)
const unidades = computed(() => props.opcoes.unidades.map((u) => ({ value: u.codigo, label: u.nome })))
const seletor = ref<QSelect>()
const termo = ref('')
const filtradas = computed(() => unidades.value.filter((u) => u.label.toLowerCase().includes(termo.value.trim().toLowerCase())))
const filtrar = (valor: string, atualizar: (fn: () => void) => void) => atualizar(() => { termo.value = valor })

const esquema = z.object({
  numeroNota: z.string().trim().min(1, 'Informe o número da nota').max(30, 'No máximo 30 caracteres'),
  dataEmissao: z.string().min(1, 'Informe a data da emissão').refine((d) => d <= hojeIso(), 'A data não pode ser futura'),
  valor: z.string().refine((v) => lerValor(v) > 0, 'Informe o valor, como 1.234,56'),
  unidades: z.array(z.string()).min(1, 'Escolha ao menos uma Unidade'),
})

function fechar() {
  Object.assign(form, vazio())
  erros.value = {}
  erro.value = null
  aberto.value = false
}

async function enviar() {
  erro.value = null
  const doPdf = erroDoPdf(form.arquivo, props.opcoes.tamanhoMaximoMb)
  erros.value = { ...validar(esquema, form), ...(doPdf ? { arquivo: doPdf } : {}) }
  if (Object.keys(erros.value).length) return
  enviando.value = true
  try {
    const { numeroNota, dataEmissao, unidades: escolhidas } = form
    const dados = { contratoId: props.contratoId, mesReferencia: props.mes, numeroNota, dataEmissao, unidades: escolhidas, valorTotal: lerValor(form.valor) }
    const envio = await chamar<Envio>('POST', '/notas', comArquivo(dados, form.arquivo!))
    emit('enviada', envio)
    fechar()
    $q.notify({ type: 'positive', message: `Nota ${envio.numeroNota} enviada. Protocolo ${envio.protocolo}.` })
  } catch (e) {
    if (e instanceof ErroPortal) erros.value = { ...e.campos, ...(e.campos.valorTotal ? { valor: e.campos.valorTotal } : {}) }
    erro.value = mensagemDe(e)
  } finally {
    enviando.value = false
  }
}
</script>

<template>
  <q-btn v-if="!aberto" outline color="primary" icon="sym_r_add" :label="primeira ? 'Incluir nota fiscal' : 'Incluir outra nota fiscal'" @click="aberto = true" />
  <q-form v-else aria-label="Nova nota fiscal" @submit.prevent="enviar">
    <div class="row q-col-gutter-x-md">
      <q-input v-model="form.numeroNota" class="col-12 col-sm-4" label="Número da nota fiscal *" maxlength="30" outlined :error="!!erros.numeroNota" :error-message="erros.numeroNota" />
      <q-input v-model="form.dataEmissao" class="col-12 col-sm-4" type="date" stack-label label="Data da emissão *" :max="hojeIso()" outlined :error="!!erros.dataEmissao" :error-message="erros.dataEmissao" />
      <q-input v-model="form.valor" class="col-12 col-sm-4" label="Valor total *" prefix="R$" inputmode="decimal" outlined :error="!!erros.valor" :error-message="erros.valor" />
      <q-select
        v-model="form.unidades" class="col-12 col-sm-6" :options="filtradas" multiple use-chips use-input emit-value map-options input-debounce="0"
        label="Unidades do serviço *" hint="Pode escolher mais de uma" outlined :error="!!erros.unidades" :error-message="erros.unidades"
        @filter="filtrar" @update:model-value="seletor?.updateInputValue('')" ref="seletor"
      >
        <template #option="{ itemProps, opt, selected }">
          <q-item v-bind="itemProps">
            <q-item-section side><q-icon :name="selected ? 'sym_r_check_box' : 'sym_r_check_box_outline_blank'" /></q-item-section>
            <q-item-section>{{ opt.label }}</q-item-section>
          </q-item>
        </template>
        <template #no-option><q-item><q-item-section class="texto-secundario">Nenhuma Unidade com esse nome</q-item-section></q-item></template>
      </q-select>
      <q-file v-model="form.arquivo" class="col-12 col-sm-6" accept=".pdf,application/pdf" label="PDF da nota fiscal *" outlined clearable clear-icon="sym_r_close" :error="!!erros.arquivo" :error-message="erros.arquivo">
        <template #prepend><q-icon name="sym_r_picture_as_pdf" /></template>
      </q-file>
    </div>
    <p class="texto-secundario q-mt-none">
      Até {{ opcoes.tamanhoMaximoMb }} MB.
      <template v-if="opcoes.exigeTexto">Use o PDF original, em que dá para selecionar o texto. Documento digitalizado ou foto não é aceito.</template>
    </p>
    <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>
    <div class="row justify-end q-gutter-sm">
      <q-btn outline color="primary" label="Cancelar" @click="fechar" />
      <q-btn type="submit" unelevated color="primary" icon="sym_r_send" label="Enviar nota" :loading="enviando" />
    </div>
  </q-form>
</template>
