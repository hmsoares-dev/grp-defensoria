<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { z } from 'zod'
import SelectPesquisavel from '../componentes/SelectPesquisavel.vue'
import { validar } from '../componentes/validacao'
import { formatarData, formatarMoeda, hojeIso, lerValor } from '../features/receita/formato'
import { chamar, type Envio, ErroPortal, type Formulario, formatarMes, mensagemDe } from './portal'

const opcoes = ref<Formulario | null>(null)
const vazio = () => ({ numeroNota: '', dataEmissao: '', valor: '', mesReferencia: null as string | null, unidade: null as string | null })
const form = reactive(vazio())
const nota = ref<File | null>(null)
const certidoes = reactive<Record<string, File | null>>({})
const erros = ref<Record<string, string>>({})
const erro = ref<string | null>(null)
const enviando = ref(false)
const enviado = ref<Envio | null>(null)

onMounted(async () => {
  try {
    opcoes.value = await chamar<Formulario>('GET', '/formulario')
  } catch (e) {
    erro.value = mensagemDe(e)
  }
})

const unidades = computed(() => (opcoes.value?.unidades ?? []).map((u) => ({ value: u.codigo, label: u.nome })))
/** Do mês que vem a três anos atrás. */
const hoje = new Date()
const meses = Array.from({ length: 38 }, (_, i) => {
  const d = new Date(hoje.getFullYear(), hoje.getMonth() + 1 - i, 1)
  const value = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`
  return { value, label: formatarMes(value) }
})
const DICA_CERTIDOES = {
  AO_MENOS_UMA: 'Anexe ao menos uma.',
  TODAS: 'Todas são obrigatórias.',
  OPCIONAL: 'Anexe as que tiver.',
}

const esquema = z.object({
  numeroNota: z.string().trim().min(1, 'Informe o número da nota').max(30, 'No máximo 30 caracteres'),
  dataEmissao: z.string().min(1, 'Informe a data da emissão').refine((d) => d <= hojeIso(), 'A data não pode ser futura'),
  valor: z.string().refine((v) => lerValor(v) > 0, 'Informe o valor, como 1.234,56'),
  mesReferencia: z.string('Escolha o mês de referência'),
  unidade: z.string('Escolha a Unidade'),
})

const anexadas = computed(() => Object.entries(certidoes).filter((c): c is [string, File] => !!c[1]))

function errosDeArquivo(): Record<string, string> {
  const e: Record<string, string> = {}
  const o = opcoes.value!
  const conferir = (chave: string, f: File) => {
    if (!f.name.toLowerCase().endsWith('.pdf')) e[chave] = 'O arquivo precisa ser PDF'
    else if (f.size > o.tamanhoMaximoMb * 1024 * 1024) e[chave] = `O arquivo passa de ${o.tamanhoMaximoMb} MB`
  }
  if (nota.value) conferir('nota', nota.value)
  else e.nota = 'Anexe a nota fiscal'
  for (const [codigo, f] of anexadas.value) conferir(codigo, f)
  if (o.regraCertidoes === 'AO_MENOS_UMA' && !anexadas.value.length) e.certidoes = 'Anexe ao menos uma certidão.'
  if (o.regraCertidoes === 'TODAS') {
    for (const c of o.certidoes) if (!certidoes[c.codigo]) e[c.codigo] = 'Anexe esta certidão'
  }
  return e
}

async function enviar() {
  erro.value = null
  erros.value = { ...validar(esquema, form), ...errosDeArquivo() }
  if (Object.keys(erros.value).length) return void (erro.value = 'Confira os campos marcados.')
  const corpo = new FormData()
  const { valor, ...dados } = form
  corpo.append('dados', new Blob([JSON.stringify({ ...dados, valorTotal: lerValor(valor) })], { type: 'application/json' }))
  corpo.append('nota', nota.value!)
  for (const [codigo, f] of anexadas.value) {
    corpo.append('tiposCertidao', codigo)
    corpo.append('certidoes', f)
  }
  enviando.value = true
  try {
    enviado.value = await chamar<Envio>('POST', '/notas', corpo)
    window.scrollTo?.(0, 0)
  } catch (e) {
    if (e instanceof ErroPortal) erros.value = { ...e.campos, valor: e.campos.valorTotal }
    erro.value = e instanceof ErroPortal && e.status === 413 ? 'Os arquivos são grandes demais.' : mensagemDe(e)
  } finally {
    enviando.value = false
  }
}

function outra() {
  Object.assign(form, vazio())
  nota.value = null
  for (const c of Object.keys(certidoes)) certidoes[c] = null
  enviado.value = null
}
</script>

<template>
  <section v-if="enviado" class="recebida" role="status">
    <q-icon name="sym_r_check_circle" size="48px" class="icone-interface" />
    <h1 class="titulo-pagina">Nota {{ enviado.numeroNota }} enviada</h1>
    <p class="q-my-sm">Protocolo <strong>{{ enviado.protocolo }}</strong></p>
    <p class="texto-secundario">
      {{ enviado.unidade }}, {{ formatarMes(enviado.mesReferencia) }}, emitida em {{ formatarData(enviado.dataEmissao) }},
      {{ formatarMoeda(enviado.valorTotal) }}. A Defensoria vai conferir. Acompanhe em Minhas notas.
    </p>
    <div class="row justify-center q-gutter-sm">
      <q-btn outline color="primary" label="Enviar outra nota" @click="outra" />
      <q-btn to="/" unelevated color="primary" label="Ver minhas notas" />
    </div>
  </section>

  <section v-else class="q-gutter-y-md">
    <header><h1 class="titulo-pagina">Enviar nota</h1></header>
    <p v-if="!opcoes && !erro" class="texto-secundario">Carregando…</p>
    <q-form v-if="opcoes" class="q-gutter-y-lg" @submit.prevent="enviar">
      <fieldset class="grupo">
        <legend>Dados da nota fiscal</legend>
        <div class="row q-col-gutter-md">
          <q-input v-model="form.numeroNota" class="col-12 col-sm-4" label="Número da nota fiscal *" maxlength="30" outlined :error="!!erros.numeroNota" :error-message="erros.numeroNota" />
          <q-input v-model="form.dataEmissao" class="col-12 col-sm-4" type="date" stack-label label="Data da emissão *" :max="hojeIso()" outlined :error="!!erros.dataEmissao" :error-message="erros.dataEmissao" />
          <q-input v-model="form.valor" class="col-12 col-sm-4" label="Valor total *" prefix="R$" inputmode="decimal" outlined :error="!!erros.valor" :error-message="erros.valor" />
          <q-select v-model="form.mesReferencia" class="col-12 col-sm-4" :options="meses" emit-value map-options label="Mês de referência *" outlined :error="!!erros.mesReferencia" :error-message="erros.mesReferencia" />
          <SelectPesquisavel v-model="form.unidade" class="col-12 col-sm-8" :dense="false" :opcoes="unidades" rotulo="Unidade do serviço *" vazio="Nenhuma Unidade com esse nome" :error="!!erros.unidade" :error-message="erros.unidade" />
        </div>
      </fieldset>

      <fieldset class="grupo">
        <legend>Nota fiscal e certidões</legend>
        <p class="texto-secundario q-mt-none">
          Só PDF, com até {{ opcoes.tamanhoMaximoMb }} MB cada.
          <template v-if="opcoes.exigeTexto">Use o arquivo original, em que dá para selecionar o texto. Documento digitalizado ou foto não é aceito.</template>
        </p>
        <q-file v-model="nota" accept=".pdf,application/pdf" label="Nota fiscal *" outlined clearable clear-icon="sym_r_close" :error="!!erros.nota" :error-message="erros.nota">
          <template #prepend><q-icon name="sym_r_picture_as_pdf" /></template>
        </q-file>
        <template v-if="opcoes.certidoes.length">
          <h2 class="subtitulo">Certidões</h2>
          <p class="texto-secundario q-mt-none">{{ DICA_CERTIDOES[opcoes.regraCertidoes] }}</p>
          <div class="row q-col-gutter-x-md">
            <q-file
              v-for="c in opcoes.certidoes"
              :key="c.codigo"
              v-model="certidoes[c.codigo]"
              class="col-12 col-md-6"
              accept=".pdf,application/pdf"
              :label="c.nome + (opcoes.regraCertidoes === 'TODAS' ? ' *' : '')"
              outlined
              clearable
              clear-icon="sym_r_close"
              :error="!!erros[c.codigo]"
              :error-message="erros[c.codigo]"
            >
              <template #prepend><q-icon name="sym_r_verified" /></template>
            </q-file>
          </div>
          <p v-if="erros.certidoes" class="texto-alerta q-my-none">{{ erros.certidoes }}</p>
        </template>
      </fieldset>

      <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>
      <div class="row justify-end q-gutter-sm">
        <q-btn to="/" outline color="primary" label="Cancelar" />
        <q-btn type="submit" unelevated color="primary" icon="sym_r_send" label="Enviar nota" :loading="enviando" />
      </div>
    </q-form>
    <p v-else-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>
  </section>
</template>

<style scoped>
.grupo { border: 1px solid var(--grp-borda); border-radius: 8px; padding: 1rem; min-width: 0; }
.grupo legend { color: var(--grp-primario); font-weight: 700; padding: 0 0.4rem; }
.subtitulo { font-size: 1rem; line-height: 1.5rem; margin: 0.25rem 0 0; }
.recebida { text-align: center; max-width: 560px; margin: 2.5rem auto 0; }
</style>
