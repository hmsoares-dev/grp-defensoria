<script setup lang="ts">
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { type DadosPeriodo, type PeriodoVigencia, useItensTabela, usePeriodosVigencia, usePodeAlterarTabelas, useSalvarPeriodo } from './tabelas'

/** Faixas de dias e e-mails por módulo, para um envio que ainda não existe. Os avisos das telas são regras do sistema. */
const $q = useQuasar()
const lista = usePeriodosVigencia()
const modulos = useItensTabela('MODULO')
const salvar = useSalvarPeriodo()
const podeEditar = usePodeAlterarTabelas()

const aberto = ref(false)
const editando = ref<PeriodoVigencia | null>(null)
const form = reactive<DadosPeriodo>({ moduloId: null, diasDe: null, diasAte: null, emails: '', ativo: true })
const erro = ref<string | null>(null)

const opcoesModulo = computed(() =>
  (modulos.data.value ?? []).filter((m) => m.ativo || m.id === form.moduloId).map((m) => ({ value: m.id, label: m.descricao })),
)

function abrir(p: PeriodoVigencia | null) {
  editando.value = p
  Object.assign(form, {
    moduloId: p?.moduloId ?? null,
    diasDe: p?.diasDe ?? null,
    diasAte: p?.diasAte ?? null,
    emails: p?.emails.join(', ') ?? '',
    ativo: p?.ativo ?? true,
  })
  erro.value = null
  aberto.value = true
}

async function enviar() {
  if (form.moduloId == null || form.diasDe == null || form.diasAte == null || !form.emails.trim()) {
    erro.value = 'Preencha módulo, faixa de dias e e-mails.'
    return
  }
  try {
    await salvar.mutateAsync({
      id: editando.value?.id ?? null,
      versao: editando.value?.versao ?? null,
      dados: { ...form, diasDe: Number(form.diasDe), diasAte: Number(form.diasAte) },
    })
    aberto.value = false
    $q.notify({ message: 'Período salvo.', color: 'primary', icon: 'sym_r_check_circle', timeout: 2000 })
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
  }
}

const colunas = colunasOrdenaveis([
  { name: 'modulo', label: 'Módulo', field: 'modulo', align: 'left' as const },
  { name: 'faixa', label: 'Faixa (dias para vencer)', field: 'diasDe', align: 'left' as const },
  { name: 'emails', label: 'E-mails avisados', field: 'emails', align: 'left' as const },
  { name: 'situacao', label: 'Situação', field: 'ativo', align: 'left' as const },
  { name: 'acoes', label: 'Ações', field: 'id', align: 'right' as const, headerClasses: 'sr-only' },
])
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between">
      <div>
        <p class="sobretitulo">Tabelas</p>
        <h1 class="titulo-pagina">Períodos de vigência</h1>
      </div>
      <q-btn v-if="podeEditar" unelevated color="primary" icon="sym_r_add" label="Adicionar" @click="abrir(null)" />
    </header>
    <p class="texto-secundario q-mb-none">
      Quem deve receber e-mail de vencimento, em cada módulo e faixa de dias. O GRP ainda não envia e-mails: este cadastro
      fica guardado para quando enviar. Os dias dos avisos que aparecem nas telas ficam em
      <router-link to="/tabelas/regras-sistema">Regras do sistema</router-link>.
    </p>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="lista.isError.value" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />Não foi possível carregar os períodos.</p>
    <q-table
      v-else-if="lista.data.value"
      class="tabela-grp"
      flat
      bordered
      dense
      :rows="lista.data.value"
      :columns="colunas"
      row-key="id"
      hide-bottom
      :pagination="{ rowsPerPage: 0 }"
      no-data-label="Nenhum período. Use “Adicionar” para cadastrar."
    >
      <template #body="{ row: p }: { row: PeriodoVigencia }">
        <q-tr :class="{ 'linha-estornada': !p.ativo }">
          <q-td>{{ p.modulo }}</q-td>
          <q-td>de {{ p.diasDe }} a {{ p.diasAte }} dias</q-td>
          <q-td>{{ p.emails.join(', ') }}</q-td>
          <q-td>{{ p.ativo ? 'Ativo' : 'Inativo' }}</q-td>
          <q-td class="text-right">
            <q-btn v-if="podeEditar" flat dense no-caps color="primary" icon="sym_r_edit" label="Alterar" @click="abrir(p)" />
          </q-td>
        </q-tr>
      </template>
    </q-table>

    <q-dialog v-model="aberto">
      <q-card class="dialogo" role="dialog" aria-labelledby="titulo-periodo">
        <q-form novalidate @submit.prevent="enviar">
          <q-card-section>
            <h2 id="titulo-periodo" class="titulo-dialogo">{{ editando ? 'Alterar' : 'Adicionar' }} período de vigência</h2>
          </q-card-section>
          <q-card-section class="row q-col-gutter-md">
            <q-select v-model="form.moduloId" class="col-12" :options="opcoesModulo" label="Módulo *" emit-value map-options outlined dense />
            <q-input v-model.number="form.diasDe" class="col-6" type="number" min="0" label="De (dias) *" outlined dense />
            <q-input v-model.number="form.diasAte" class="col-6" type="number" min="0" label="Até (dias) *" outlined dense />
            <q-input
              v-model="form.emails"
              class="col-12"
              type="textarea"
              autogrow
              label="E-mails *"
              hint="Separe por vírgula ou ponto e vírgula"
              outlined
              dense
            />
            <div v-if="editando" class="col-12"><q-checkbox v-model="form.ativo" label="Ativo" /></div>
            <p v-if="erro" role="alert" class="col-12 aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>
          </q-card-section>
          <q-card-actions align="right" class="q-pa-md">
            <q-btn v-close-popup outline color="primary" label="Cancelar" />
            <q-btn type="submit" unelevated color="primary" label="Salvar" :loading="salvar.isPending.value" />
          </q-card-actions>
        </q-form>
      </q-card>
    </q-dialog>
  </section>
</template>

<style scoped>
.dialogo { width: 100%; max-width: 560px; }
</style>
