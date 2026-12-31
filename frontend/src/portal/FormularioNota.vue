<script setup lang="ts">
import { type QSelect, useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { z } from 'zod'
import { validar } from '../componentes/validacao'
import { formatarDocumento } from '../componentes/documento'
import { faltaNaNota, mesmaEmpresa, mesmoNumero, type NotaLida, valorDigitado } from '../features/nota/nota'
import { formatarData, formatarMoeda, hojeIso, lerValor } from '../features/receita/formato'
import { chamar, comArquivo, type Envio, erroDoPdf, ErroPortal, type Formulario, mensagemDe, sessao } from './portal'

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

const xml = ref<File | null>(null)
const lidas = reactive<{ xml: NotaLida | null; arquivo: NotaLida | null }>({ xml: null, arquivo: null })
const lendo = reactive({ xml: false, arquivo: false })
/** O XML é o dado oficial; o PDF só vale quando ele não veio. */
const lida = computed(() => lidas.xml ?? lidas.arquivo)
const origem = computed(() => (lidas.xml ? 'XML' : 'PDF'))
type Campo = 'numeroNota' | 'dataEmissao' | 'valor'
const preenchidos: Partial<Record<Campo, string>> = {}

/**
 * O XML preenche por cima. O PDF só preenche o que está vazio ou veio de uma leitura anterior. Sem nota, limpa o que
 * veio de leitura e mantém o que foi digitado.
 */
function preencher(nota: NotaLida | null, porCima = false) {
  const dados: Record<Campo, string> = { numeroNota: nota?.numero?.slice(0, 30) ?? '', dataEmissao: nota?.emissao ?? '', valor: nota?.valor == null ? '' : valorDigitado(nota.valor) }
  for (const campo of Object.keys(dados) as Campo[]) {
    const daLeitura = !form[campo] || form[campo] === preenchidos[campo]
    if (!daLeitura && !(porCima && dados[campo])) continue
    form[campo] = preenchidos[campo] = dados[campo]
    if (dados[campo]) delete erros.value[campo]
  }
}

/** Assim que o arquivo é escolhido, o servidor confere se é aceito e lê os dados. O fornecedor confere e pode corrigir. */
async function ler(campo: 'xml' | 'arquivo', arquivo: File | null) {
  lidas[campo] = null
  lendo[campo] = false
  delete erros.value[campo]
  if (campo === 'arquivo') recusa.value = null
  // o arquivo anterior saiu: os dados dele não podem ficar nos campos
  preencher(lida.value)
  if (!arquivo) return
  const atual = () => (campo === 'xml' ? xml.value : form.arquivo) === arquivo
  const doArquivo = campo === 'arquivo' ? erroDoPdf(arquivo, props.opcoes.tamanhoMaximoMb)
    : arquivo.size > props.opcoes.tamanhoMaximoMb * 1024 * 1024 ? `O arquivo passa de ${props.opcoes.tamanhoMaximoMb} MB` : null
  if (doArquivo) return void (erros.value[campo] = doArquivo)
  lendo[campo] = true
  try {
    const corpo = new FormData()
    corpo.append('arquivo', arquivo)
    const nota = await chamar<NotaLida>('POST', '/notas/leitura', corpo)
    if (!atual()) return
    lidas[campo] = nota
    if (campo === 'xml' || !lidas.xml) preencher(nota, campo === 'xml')
  } catch (e) {
    if (!atual()) return
    if (campo === 'arquivo') recusa.value = mensagemDe(e)
    erros.value[campo] = campo === 'arquivo' ? 'PDF não aceito' : mensagemDe(e)
  } finally {
    if (atual()) lendo[campo] = false
  }
}
/** Por que o PDF não foi aceito: o texto é longo demais para caber sob o campo. */
const recusa = ref<string | null>(null)
const pdfTemDados = computed(() => !!lidas.arquivo && !!(lidas.arquivo.numero || lidas.arquivo.emissao || lidas.arquivo.valor !== null))

/** O servidor confere de novo no envio. */
const diferencas = computed(() => {
  const n = lida.value
  if (!n) return []
  const d: string[] = []
  if (n.numero && !mesmoNumero(n.numero, form.numeroNota)) d.push(`número ${n.numero}`)
  if (n.emissao && n.emissao !== form.dataEmissao) d.push(`emissão em ${formatarData(n.emissao)}`)
  if (n.valor !== null && !(Math.abs(n.valor - lerValor(form.valor)) < 0.005)) d.push(`valor de ${formatarMoeda(n.valor)}`)
  const seu = sessao.value?.documento
  if (n.emitenteDocumento && seu && n.emitenteDocumento !== seu)
    d.push(`CNPJ ${formatarDocumento(n.emitenteDocumento)}${mesmaEmpresa(n.emitenteDocumento, seu) ? ', de outra filial da sua empresa' : ', que não é o da sua empresa'}`)
  if (n.cancelada) d.push(lidas.xml ? 'nota cancelada' : 'marca de nota cancelada ou substituída')
  return d
})

const esquema = z.object({
  numeroNota: z.string().trim().min(1, 'Informe o número da nota').max(30, 'No máximo 30 caracteres'),
  dataEmissao: z.string().min(1, 'Informe a data da emissão').refine((d) => d <= hojeIso(), 'A data não pode ser futura'),
  valor: z.string().refine((v) => lerValor(v) > 0, 'Informe o valor, como 1.234,56'),
  unidades: z.array(z.string()).min(1, 'Escolha ao menos uma Unidade'),
})

function fechar() {
  Object.assign(form, vazio())
  xml.value = null
  recusa.value = null
  Object.assign(lidas, { xml: null, arquivo: null })
  Object.assign(lendo, { xml: false, arquivo: false })
  for (const campo of Object.keys(preenchidos) as Campo[]) delete preenchidos[campo]
  erros.value = {}
  erro.value = null
  aberto.value = false
}

/** Sem o aceite de cada arquivo, a nota não é enviada. */
function dosArquivos(): Record<string, string> {
  const e: Record<string, string> = {}
  const pdf = erroDoPdf(form.arquivo, props.opcoes.tamanhoMaximoMb)
  if (pdf) e.arquivo = pdf
  else if (!lidas.arquivo) e.arquivo = erros.value.arquivo ?? 'Espere a conferência do arquivo'
  if (!xml.value && props.opcoes.exigeXml) e.xml = 'Junte o XML da nota'
  else if (xml.value && !lidas.xml) e.xml = erros.value.xml ?? 'Espere a leitura do arquivo'
  return e
}

async function enviar() {
  erro.value = null
  erros.value = { ...validar(esquema, form), ...dosArquivos() }
  if (Object.keys(erros.value).length) return
  enviando.value = true
  try {
    const { numeroNota, dataEmissao, unidades: escolhidas } = form
    const dados = { contratoId: props.contratoId, mesReferencia: props.mes, numeroNota, dataEmissao, unidades: escolhidas, valorTotal: lerValor(form.valor) }
    const envio = await chamar<Envio>('POST', '/notas', comArquivo(dados, form.arquivo!, xml.value))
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
      <q-file
        v-model="form.arquivo" class="col-12 col-sm-6" accept=".pdf,application/pdf" label="PDF da nota fiscal *" outlined clearable clear-icon="sym_r_close"
        :hint="opcoes.exigeTexto ? 'O original, com texto. Digitalizado ou foto não é aceito.' : undefined" :loading="lendo.arquivo"
        :error="!!erros.arquivo" :error-message="erros.arquivo" @update:model-value="(a: File | null) => ler('arquivo', a)"
      >
        <template #prepend><q-icon name="sym_r_picture_as_pdf" /></template>
      </q-file>
      <q-file
        v-model="xml" class="col-12 col-sm-6" accept=".xml,text/xml,application/xml" :label="`Arquivo de dados (XML) da nota${opcoes.exigeXml ? ' *' : ', se tiver'}`"
        hint="É baixado no mesmo site do PDF." outlined clearable clear-icon="sym_r_close" :loading="lendo.xml"
        :error="!!erros.xml" :error-message="erros.xml" @update:model-value="(a: File | null) => ler('xml', a)"
      >
        <template #prepend><q-icon name="sym_r_code" /></template>
      </q-file>
      <div v-if="lida || recusa" class="col-12 q-mb-md q-mt-sm">
        <p v-if="recusa" role="alert" class="aviso aviso--alerta q-my-none"><q-icon name="sym_r_error" />{{ recusa }}</p>
        <p v-if="lidas.arquivo" role="status" class="aviso q-my-none">
          <q-icon name="sym_r_check_circle" />
          <span>
            PDF aceito{{ opcoes.exigeTexto ? ': a nota está em texto' : '' }}.
            <template v-if="!lidas.xml && !pdfTemDados">Digite os dados da nota abaixo.</template>
            <template v-else-if="!lidas.xml">Dados lidos do PDF.<template v-if="faltaNaNota(lidas.arquivo)"> Digite o que faltou: {{ faltaNaNota(lidas.arquivo) }}.</template> Confira antes de enviar.</template>
          </span>
        </p>
        <p v-if="lidas.xml && !diferencas.length" role="status" class="aviso q-mb-none" :class="lidas.arquivo ? 'q-mt-sm' : 'q-mt-none'"><q-icon name="sym_r_check_circle" />Dados preenchidos pelo XML. Confira antes de enviar.</p>
        <p v-if="diferencas.length" role="alert" class="aviso aviso--alerta q-mb-none" :class="lidas.arquivo ? 'q-mt-sm' : 'q-mt-none'">
          <q-icon name="sym_r_warning" />
          <span>O {{ origem }} tem {{ diferencas.join('; ') }}. {{ lidas.xml && opcoes.recusaDivergencia ? 'Corrija antes de enviar: com dados diferentes, a nota não é aceita.' : 'Confira. Se enviar assim, a Defensoria será avisada da diferença.' }}</span>
        </p>
      </div>
      <q-input v-model="form.numeroNota" class="col-12 col-sm-4" label="Número da nota fiscal *" maxlength="30" outlined :error="!!erros.numeroNota" :error-message="erros.numeroNota" />
      <q-input v-model="form.dataEmissao" class="col-12 col-sm-4" type="date" stack-label label="Data da emissão *" :max="hojeIso()" outlined :error="!!erros.dataEmissao" :error-message="erros.dataEmissao" />
      <q-input v-model="form.valor" class="col-12 col-sm-4" label="Valor total *" prefix="R$" inputmode="decimal" outlined :error="!!erros.valor" :error-message="erros.valor" />
      <q-select
        v-model="form.unidades" class="col-12" :options="filtradas" multiple use-chips use-input emit-value map-options input-debounce="0"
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
    </div>
    <p class="texto-secundario q-mt-none">Até {{ opcoes.tamanhoMaximoMb }} MB por arquivo.</p>
    <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>
    <div class="row justify-end q-gutter-sm">
      <q-btn outline color="primary" label="Cancelar" @click="fechar" />
      <q-btn type="submit" unelevated color="primary" icon="sym_r_send" label="Enviar nota" :loading="enviando" />
    </div>
  </q-form>
</template>
