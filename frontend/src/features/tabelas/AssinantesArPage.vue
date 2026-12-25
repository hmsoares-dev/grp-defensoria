<script setup lang="ts">
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { hojeIso } from '../receita/formato'
import { useUnidadesGestoras } from '../receita/arrecadacao'
import { type AssinanteAr, type DadosAssinante, data, useAssinantesAr, usePodeAlterarTabelas, useSalvarAssinante } from './tabelas'

/** Autorização de Reserva para assinatura: quem assina, por UG e validade. */
const $q = useQuasar()
const lista = useAssinantesAr()
const ugs = useUnidadesGestoras()
const salvar = useSalvarAssinante()
const podeEditar = usePodeAlterarTabelas()

const aberto = ref(false)
const editando = ref<AssinanteAr | null>(null)
const form = reactive<DadosAssinante>({ unidadeGestoraId: null, nome: '', cargo: '', inicio: null, fim: null })
const erro = ref<string | null>(null)

const opcoesUg = computed(() =>
  (ugs.data.value ?? []).map((u) => ({ value: u.id, label: `${u.codigo}${u.sigla ? ` - ${u.sigla}` : ''} · ${u.nome}` })),
)
const hoje = hojeIso()
const vigente = (a: AssinanteAr) => a.inicio <= hoje && (!a.fim || a.fim >= hoje)

function abrir(a: AssinanteAr | null) {
  editando.value = a
  Object.assign(form, {
    unidadeGestoraId: a?.unidadeGestoraId ?? null,
    nome: a?.nome ?? '',
    cargo: a?.cargo ?? '',
    inicio: a?.inicio ?? null,
    fim: a?.fim ?? null,
  })
  erro.value = null
  aberto.value = true
}

async function enviar() {
  if (form.unidadeGestoraId == null || !form.nome.trim() || !form.cargo.trim() || !form.inicio) {
    erro.value = 'Preencha UG, nome, cargo e início da validade.'
    return
  }
  try {
    await salvar.mutateAsync({ id: editando.value?.id ?? null, versao: editando.value?.versao ?? null, dados: { ...form, fim: form.fim || null } })
    aberto.value = false
    $q.notify({ message: 'Assinante salvo.', color: 'primary', icon: 'sym_r_check_circle', timeout: 2000 })
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
  }
}

const colunas = colunasOrdenaveis([
  { name: 'ug', label: 'UG', field: 'unidadeGestora', align: 'left' as const },
  { name: 'nome', label: 'Nome', field: 'nome', align: 'left' as const },
  { name: 'cargo', label: 'Cargo', field: 'cargo', align: 'left' as const },
  { name: 'validade', label: 'Validade', field: 'inicio', align: 'left' as const },
  { name: 'situacao', label: 'Situação', field: (a: AssinanteAr) => (vigente(a) ? 'Vigente' : 'Fora da validade'), align: 'left' as const },
  { name: 'acoes', label: 'Ações', field: 'id', align: 'right' as const, headerClasses: 'sr-only' },
])
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between">
      <div>
        <p class="sobretitulo">Tabelas › Autorização de Reserva</p>
        <h1 class="titulo-pagina">Assinatura: configuração</h1>
      </div>
      <q-btn v-if="podeEditar" unelevated color="primary" icon="sym_r_add" label="Adicionar" @click="abrir(null)" />
    </header>
    <p class="texto-secundario q-mb-none">Quem assina as Autorizações de Reserva de cada Unidade Gestora, e por quanto tempo.</p>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="lista.isError.value" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />Não foi possível carregar.</p>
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
      no-data-label="Nenhum assinante. Use “Adicionar” para cadastrar."
    >
      <template #body="{ row: a }: { row: AssinanteAr }">
        <q-tr :class="{ 'linha-estornada': !vigente(a) }">
          <q-td class="codigo">{{ a.unidadeGestora }}</q-td>
          <q-td>{{ a.nome }}</q-td>
          <q-td>{{ a.cargo }}</q-td>
          <q-td>{{ data(a.inicio) }} a {{ a.fim ? data(a.fim) : 'sem fim' }}</q-td>
          <q-td>{{ vigente(a) ? 'Vigente' : 'Fora da validade' }}</q-td>
          <q-td class="text-right">
            <q-btn v-if="podeEditar" flat dense no-caps color="primary" icon="sym_r_edit" label="Alterar" @click="abrir(a)" />
          </q-td>
        </q-tr>
      </template>
    </q-table>

    <q-dialog v-model="aberto">
      <q-card class="dialogo" role="dialog" aria-labelledby="titulo-assinante">
        <q-form novalidate @submit.prevent="enviar">
          <q-card-section>
            <h2 id="titulo-assinante" class="titulo-dialogo">{{ editando ? 'Alterar' : 'Adicionar' }} assinante</h2>
          </q-card-section>
          <q-card-section class="row q-col-gutter-md">
            <q-select v-model="form.unidadeGestoraId" class="col-12" :options="opcoesUg" label="Unidade Gestora *" emit-value map-options outlined dense />
            <q-input v-model="form.nome" class="col-12 col-sm-6" label="Nome *" outlined dense maxlength="200" />
            <q-input v-model="form.cargo" class="col-12 col-sm-6" label="Cargo *" outlined dense maxlength="200" />
            <q-input v-model="form.inicio" class="col-6" type="date" label="Início *" stack-label outlined dense />
            <q-input v-model="form.fim" class="col-6" type="date" label="Fim" stack-label outlined dense hint="Em branco: sem data para acabar" />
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
.dialogo { width: 100%; max-width: 600px; }
</style>
