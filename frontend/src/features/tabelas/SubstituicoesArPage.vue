<script setup lang="ts">
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import {
  type DadosSubstituicao,
  type SubstituicaoAr,
  data,
  useAssinantesAr,
  usePodeAlterarTabelas,
  useSalvarSubstituicao,
  useSubstituicoesAr,
} from './tabelas'

/** Autorização de Reserva para assinatura: substitutos de quem assina, por período. */
const $q = useQuasar()
const lista = useSubstituicoesAr()
const assinantes = useAssinantesAr()
const salvar = useSalvarSubstituicao()
const podeEditar = usePodeAlterarTabelas()

const aberto = ref(false)
const editando = ref<SubstituicaoAr | null>(null)
const form = reactive<DadosSubstituicao>({ assinanteId: null, nome: '', cargo: '', inicio: null, fim: null, motivo: '' })
const erro = ref<string | null>(null)

const opcoesAssinante = computed(() =>
  (assinantes.data.value ?? []).map((a) => ({ value: a.id, label: `${a.nome} (${a.cargo}) · ${a.unidadeGestora ?? ''}` })),
)

function abrir(s: SubstituicaoAr | null) {
  editando.value = s
  Object.assign(form, {
    assinanteId: s?.assinanteId ?? null,
    nome: s?.nome ?? '',
    cargo: s?.cargo ?? '',
    inicio: s?.inicio ?? null,
    fim: s?.fim ?? null,
    motivo: s?.motivo ?? '',
  })
  erro.value = null
  aberto.value = true
}

async function enviar() {
  if (form.assinanteId == null || !form.nome.trim() || !form.cargo.trim() || !form.inicio || !form.fim) {
    erro.value = 'Preencha quem é substituído, nome, cargo, início e fim.'
    return
  }
  try {
    await salvar.mutateAsync({ id: editando.value?.id ?? null, versao: editando.value?.versao ?? null, dados: { ...form } })
    aberto.value = false
    $q.notify({ message: 'Substituição salva.', color: 'primary', icon: 'sym_r_check_circle', timeout: 2000 })
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
  }
}

const colunas = colunasOrdenaveis([
  { name: 'titular', label: 'Substituído', field: 'assinante', align: 'left' as const },
  { name: 'ug', label: 'UG', field: 'unidadeGestora', align: 'left' as const },
  { name: 'substituto', label: 'Substituto', field: 'nome', align: 'left' as const },
  { name: 'periodo', label: 'Período', field: 'inicio', align: 'left' as const },
  { name: 'motivo', label: 'Motivo', field: 'motivo', align: 'left' as const },
  { name: 'acoes', label: 'Ações', field: 'id', align: 'right' as const, headerClasses: 'sr-only' },
])
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between">
      <div>
        <p class="sobretitulo">Tabelas › Autorização de Reserva</p>
        <h1 class="titulo-pagina">Assinatura: substituição</h1>
      </div>
      <q-btn v-if="podeEditar" unelevated color="primary" icon="sym_r_add" label="Adicionar" @click="abrir(null)" />
    </header>
    <p class="texto-secundario q-mb-none">Quem assina no lugar do titular durante férias, licenças e afastamentos.</p>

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
      no-data-label="Nenhuma substituição. Use “Adicionar” para cadastrar."
    >
      <template #body="{ row: s }: { row: SubstituicaoAr }">
        <q-tr>
          <q-td>{{ s.assinante }}</q-td>
          <q-td class="codigo">{{ s.unidadeGestora }}</q-td>
          <q-td>{{ s.nome }}<div class="texto-secundario text-caption">{{ s.cargo }}</div></q-td>
          <q-td>{{ data(s.inicio) }} a {{ data(s.fim) }}</q-td>
          <q-td>{{ s.motivo }}</q-td>
          <q-td class="text-right">
            <q-btn v-if="podeEditar" flat dense no-caps color="primary" icon="sym_r_edit" label="Alterar" @click="abrir(s)" />
          </q-td>
        </q-tr>
      </template>
    </q-table>

    <q-dialog v-model="aberto">
      <q-card class="dialogo" role="dialog" aria-labelledby="titulo-substituicao">
        <q-form novalidate @submit.prevent="enviar">
          <q-card-section>
            <h2 id="titulo-substituicao" class="titulo-dialogo">{{ editando ? 'Alterar' : 'Adicionar' }} substituição</h2>
          </q-card-section>
          <q-card-section class="row q-col-gutter-md">
            <q-select
              v-model="form.assinanteId"
              class="col-12"
              :options="opcoesAssinante"
              label="Substituído (assinante) *"
              emit-value
              map-options
              outlined
              dense
              :hint="opcoesAssinante.length ? undefined : 'Cadastre antes o assinante em Assinatura: configuração'"
            />
            <q-input v-model="form.nome" class="col-12 col-sm-6" label="Substituto *" outlined dense maxlength="200" />
            <q-input v-model="form.cargo" class="col-12 col-sm-6" label="Cargo do substituto *" outlined dense maxlength="200" />
            <q-input v-model="form.inicio" class="col-6" type="date" label="Início *" stack-label outlined dense />
            <q-input v-model="form.fim" class="col-6" type="date" label="Fim *" stack-label outlined dense />
            <q-input v-model="form.motivo" class="col-12" label="Motivo" outlined dense maxlength="500" hint="Ex.: férias" />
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
