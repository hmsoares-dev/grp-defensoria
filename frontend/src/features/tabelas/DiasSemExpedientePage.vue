<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { formatarData, hojeIso, MESES } from '../receita/formato'
import { type DadosDia, type DiaSemExpediente, quandoCai, type TipoDia, useDiasSemExpediente, useEncerrarDia, useExcluirDia, useIncluirDia } from './calendario'

/** Feriados e pontos facultativos: não contam nos prazos em dias úteis. O que já passou não muda. */
const $q = useQuasar()
const consulta = useDiasSemExpediente()
const incluir = useIncluirDia()
const encerrar = useEncerrarDia()
const excluir = useExcluirDia()
const hoje = hojeIso()
const podeAlterar = computed(() => consulta.data.value?.podeAlterar === true)
const dias = computed(() => consulta.data.value?.dias ?? [])

const aberto = ref(false)
const form = reactive<DadosDia>(vazio())
const erro = ref<string | null>(null)
const encerrando = ref<DiaSemExpediente | null>(null)
const dialogoFim = computed({ get: () => encerrando.value !== null, set: (v) => { if (!v) encerrando.value = null } })
const fim = reactive({ aPartirDe: hoje, motivo: '' })

function vazio(): DadosDia {
  return { nome: '', tipo: 'DATA_UNICA', dia: null, mes: null, diasDaPascoa: null, data: null, inicio: hoje, motivo: '' }
}
const tipos: { value: TipoDia; label: string }[] = [
  { value: 'DATA_UNICA', label: 'Só em uma data' },
  { value: 'TODO_ANO', label: 'Todo ano, no mesmo dia' },
  { value: 'PASCOA', label: 'Conforme a Páscoa' },
]
const meses = MESES.map((label, i) => ({ value: i + 1, label }))
const numero = (v: unknown) => (v === '' || v == null ? null : Number(v))

function abrir() {
  Object.assign(form, vazio())
  erro.value = null
  aberto.value = true
}
function abrirFim(d: DiaSemExpediente) {
  Object.assign(fim, { aPartirDe: hoje, motivo: '' })
  erro.value = null
  encerrando.value = d
}
async function tentar(acao: () => Promise<unknown>, mensagem: string): Promise<boolean> {
  try {
    await acao()
    $q.notify({ message: mensagem, color: 'primary', icon: 'sym_r_check_circle', timeout: 2000 })
    return true
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
    return false
  }
}
async function salvar() {
  if (!form.nome.trim() || !form.motivo.trim()) return void (erro.value = 'Informe o nome e o motivo.')
  const unica = form.tipo === 'DATA_UNICA'
  const dados = {
    ...form, dia: numero(form.dia), mes: numero(form.mes), diasDaPascoa: numero(form.diasDaPascoa),
    data: unica ? form.data || null : null, inicio: unica ? null : form.inicio || null,
  }
  if (await tentar(() => incluir.mutateAsync(dados), 'Dia incluído.')) aberto.value = false
}
async function salvarFim() {
  const d = encerrando.value
  if (!d) return
  if (!fim.aPartirDe || !fim.motivo.trim()) return void (erro.value = 'Informe a data e o motivo.')
  if (await tentar(() => encerrar.mutateAsync({ id: d.id, ...fim }), 'Fim registrado.')) encerrando.value = null
}
function confirmarExclusao(d: DiaSemExpediente) {
  $q.dialog({
    title: `Excluir ${d.nome}?`,
    message: 'Este dia ainda não chegou e volta a contar nos prazos em dias úteis.',
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(async () => {
    if (!(await tentar(() => excluir.mutateAsync(d.id), 'Dia excluído.'))) $q.notify({ type: 'negative', message: erro.value ?? '' })
  })
}

const colunas = colunasOrdenaveis([
  { name: 'nome', label: 'Dia', field: 'nome', align: 'left' as const },
  { name: 'quando', label: 'Quando', field: (d: DiaSemExpediente) => (d.tipo === 'TODO_ANO' ? d.mes! * 100 + d.dia! : d.tipo === 'PASCOA' ? 300 + d.diasDaPascoa! : d.inicio), align: 'left' as const },
  { name: 'inicio', label: 'Início', field: 'inicio', align: 'left' as const },
  { name: 'fim', label: 'Fim', field: (d: DiaSemExpediente) => d.fim ?? '9999', align: 'left' as const },
  { name: 'motivo', label: 'Motivo', field: 'motivo', align: 'left' as const },
  { name: 'acoes', label: 'Ações', field: 'id', align: 'right' as const, headerClasses: 'sr-only' },
])
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between q-gutter-sm">
      <div>
        <p class="sobretitulo">Tabelas</p>
        <h1 class="titulo-pagina">Dias sem expediente</h1>
      </div>
      <q-btn v-if="podeAlterar" unelevated color="primary" icon="sym_r_add" label="Incluir dia" @click="abrir" />
    </header>
    <p class="texto-secundario q-mb-none">
      Feriados e pontos facultativos que não contam nos prazos em dias úteis, como os de defesa e recurso nas sanções.
      Sábados e domingos já não contam. A mudança vale de hoje em diante.
    </p>
    <p v-if="consulta.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="consulta.isError.value" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />Não foi possível carregar o calendário.</p>
    <q-table v-else class="tabela-grp" flat bordered dense :rows="dias" :columns="colunas" row-key="id" hide-bottom :pagination="{ rowsPerPage: 0 }">
      <template #body="{ row: d }: { row: DiaSemExpediente }">
        <q-tr>
          <q-td class="text-weight-medium">{{ d.nome }}</q-td>
          <q-td>{{ quandoCai(d) }}</q-td>
          <q-td class="text-no-wrap">{{ formatarData(d.inicio) }}</q-td>
          <q-td class="text-no-wrap">{{ d.fim ? formatarData(d.fim) : 'Sem fim' }}</q-td>
          <q-td class="quebra">{{ d.motivo }}<div v-if="d.motivoFim" class="texto-secundario">Fim: {{ d.motivoFim }}</div></q-td>
          <q-td class="text-right text-no-wrap">
            <q-btn v-if="podeAlterar && !d.fim && d.inicio < hoje" flat dense no-caps color="primary" label="Encerrar" :aria-label="`Encerrar ${d.nome}`" @click="abrirFim(d)" />
            <q-btn v-if="podeAlterar && d.inicio >= hoje" flat dense round color="primary" icon="sym_r_delete" :aria-label="`Excluir ${d.nome}`" @click="confirmarExclusao(d)" />
          </q-td>
        </q-tr>
      </template>
    </q-table>

    <q-dialog v-model="aberto">
      <q-card class="dialogo" role="dialog" aria-labelledby="titulo-dia">
        <q-form novalidate @submit.prevent="salvar">
          <q-card-section><h2 id="titulo-dia" class="titulo-dialogo">Incluir dia sem expediente</h2></q-card-section>
          <q-card-section class="row q-col-gutter-md q-pt-none">
            <q-input v-model="form.nome" class="col-12" label="Nome *" maxlength="100" outlined dense />
            <q-option-group v-model="form.tipo" class="col-12" :options="tipos" type="radio" aria-label="Quando cai" />
            <q-input v-if="form.tipo === 'DATA_UNICA'" v-model="form.data" class="col-12 col-sm-6" type="date" stack-label label="Data *" :min="hoje" outlined dense />
            <template v-else>
              <template v-if="form.tipo === 'TODO_ANO'">
                <q-input v-model.number="form.dia" class="col-4" type="number" min="1" max="31" label="Dia *" outlined dense />
                <q-select v-model="form.mes" class="col-8" :options="meses" emit-value map-options label="Mês *" outlined dense />
              </template>
              <q-input v-else v-model.number="form.diasDaPascoa" class="col-12" type="number" label="Dias a partir da Páscoa *" hint="Negativo é antes. Ex.: -47 é a terça de Carnaval" outlined dense />
              <q-input v-model="form.inicio" class="col-12 col-sm-6" type="date" stack-label label="Vale a partir de *" :min="hoje" outlined dense />
            </template>
            <q-input v-model="form.motivo" class="col-12" type="textarea" rows="2" label="Motivo ou norma *" maxlength="500" outlined dense />
            <div v-if="erro" class="col-12"><p role="alert" class="aviso aviso--alerta q-mb-none"><q-icon name="sym_r_error" />{{ erro }}</p></div>
          </q-card-section>
          <q-card-actions align="right" class="q-pa-md">
            <q-btn v-close-popup outline color="primary" label="Cancelar" />
            <q-btn type="submit" unelevated color="primary" label="Salvar" :loading="incluir.isPending.value" />
          </q-card-actions>
        </q-form>
      </q-card>
    </q-dialog>

    <q-dialog v-model="dialogoFim">
      <q-card v-if="encerrando" class="dialogo" role="dialog" aria-labelledby="titulo-fim">
        <q-form novalidate @submit.prevent="salvarFim">
          <q-card-section><h2 id="titulo-fim" class="titulo-dialogo">Encerrar {{ encerrando.nome }}</h2></q-card-section>
          <q-card-section class="row q-col-gutter-md q-pt-none">
            <q-input v-model="fim.aPartirDe" class="col-12 col-sm-6" type="date" stack-label label="Volta a ter expediente em *" :min="hoje" outlined dense />
            <q-input v-model="fim.motivo" class="col-12" type="textarea" rows="2" label="Motivo *" maxlength="500" outlined dense />
            <div v-if="erro" class="col-12"><p role="alert" class="aviso aviso--alerta q-mb-none"><q-icon name="sym_r_error" />{{ erro }}</p></div>
          </q-card-section>
          <q-card-actions align="right" class="q-pa-md">
            <q-btn v-close-popup outline color="primary" label="Cancelar" />
            <q-btn type="submit" unelevated color="primary" label="Salvar" :loading="encerrar.isPending.value" />
          </q-card-actions>
        </q-form>
      </q-card>
    </q-dialog>
  </section>
</template>

<style scoped>
.dialogo { width: 100%; max-width: 560px; }
.quebra { white-space: normal; overflow-wrap: anywhere; }
</style>
