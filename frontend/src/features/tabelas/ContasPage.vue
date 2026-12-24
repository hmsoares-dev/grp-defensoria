<script setup lang="ts">
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { useClassificacoesDespesa } from '../orcamento/orcamento'
import { type Conta, type DadosConta, data, useContas, useItensTabela, usePodeAlterarTabelas, useSalvarConta } from './tabelas'

/** Plano de contas (tela "Conta" do sistema atual). */
const $q = useQuasar()
const lista = useContas()
const tipos = useItensTabela('TIPO_CONTA')
const naturezas = useClassificacoesDespesa('NATUREZA')
const salvar = useSalvarConta()
const podeEditar = usePodeAlterarTabelas()

const filtro = ref('')
const itens = computed(() => {
  const t = filtro.value.trim().toLowerCase()
  return (lista.data.value ?? []).filter(
    (c) => !t || c.codigo.includes(t) || c.descricao.toLowerCase().includes(t) || (c.naturezaDespesa ?? '').toLowerCase().includes(t),
  )
})

const aberto = ref(false)
const editando = ref<Conta | null>(null)
const codigo = ref('')
const form = reactive<DadosConta>({
  descricao: '', naturezaDespesaId: null, tipoContaId: null, contaSubstituidaId: null, inicio: null, ativa: true, observacao: '',
})
const erro = ref<string | null>(null)

const opcoesTipo = computed(() =>
  (tipos.data.value ?? []).filter((t) => t.ativo || t.id === form.tipoContaId).map((t) => ({ value: t.id, label: t.descricao })),
)
const opcoesNatureza = computed(() =>
  (naturezas.data.value ?? [])
    .filter((n) => n.ativa || n.id === form.naturezaDespesaId)
    .map((n) => ({ value: n.id, label: `${n.codigo} - ${n.descricao}` })),
)
const opcoesConta = computed(() =>
  (lista.data.value ?? [])
    .filter((c) => c.id !== editando.value?.id)
    .map((c) => ({ value: c.id, label: `${c.codigo} - ${c.descricao}` })),
)

function abrir(c: Conta | null) {
  editando.value = c
  codigo.value = c?.codigo ?? ''
  Object.assign(form, {
    descricao: c?.descricao ?? '',
    naturezaDespesaId: c?.naturezaDespesaId ?? null,
    tipoContaId: c?.tipoContaId ?? null,
    contaSubstituidaId: c?.contaSubstituidaId ?? null,
    inicio: c?.inicio ?? null,
    ativa: c?.ativa ?? true,
    observacao: c?.observacao ?? '',
  })
  erro.value = null
  aberto.value = true
}

async function enviar() {
  if (!editando.value && !/^[0-9.]+$/.test(codigo.value.trim())) {
    erro.value = 'Informe o código, só com números e pontos (ex.: 3.3.90.30).'
    return
  }
  if (!form.descricao.trim() || form.tipoContaId == null || !form.inicio) {
    erro.value = 'Preencha descrição, tipo de conta e início.'
    return
  }
  try {
    const dados = { ...form, descricao: form.descricao.trim() }
    await salvar.mutateAsync(
      editando.value ? { id: editando.value.id, versao: editando.value.versao, dados } : { id: null, versao: null, dados: { codigo: codigo.value.trim(), dados } },
    )
    aberto.value = false
    $q.notify({ message: 'Conta salva.', color: 'primary', icon: 'sym_r_check_circle', timeout: 2000 })
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
  }
}

const colunas = colunasOrdenaveis([
  { name: 'codigo', label: 'Código', field: 'codigo', align: 'left' as const },
  { name: 'descricao', label: 'Descrição', field: 'descricao', align: 'left' as const },
  { name: 'tipo', label: 'Tipo', field: 'tipoConta', align: 'left' as const },
  { name: 'natureza', label: 'Natureza de despesa', field: 'naturezaDespesa', align: 'left' as const },
  { name: 'substitui', label: 'Substitui', field: 'contaSubstituida', align: 'left' as const },
  { name: 'inicio', label: 'Início', field: 'inicio', align: 'left' as const },
  { name: 'situacao', label: 'Situação', field: 'ativa', align: 'left' as const },
  { name: 'acoes', label: 'Ações', field: 'id', align: 'right' as const, headerClasses: 'sr-only' },
])
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between cabecalho-pagina">
      <div>
        <p class="sobretitulo">Tabelas</p>
        <h1 class="titulo-pagina">Plano de contas</h1>
      </div>
      <div class="row items-center q-gutter-sm">
        <q-input v-model="filtro" aria-label="Pesquisar" placeholder="Pesquisar" outlined dense clearable clear-icon="sym_r_close" class="campo-pesquisa">
          <template #prepend><q-icon name="sym_r_search" class="icone-interface" /></template>
        </q-input>
        <q-btn v-if="podeEditar" unelevated color="primary" icon="sym_r_add" label="Adicionar" @click="abrir(null)" />
      </div>
    </header>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="lista.isError.value" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />Não foi possível carregar as contas.</p>
    <template v-else-if="lista.data.value">
      <q-table
        class="tabela-grp"
        flat
        bordered
        dense
        :rows="itens"
        :columns="colunas"
        row-key="id"
        hide-bottom
        :pagination="{ rowsPerPage: 0 }"
        no-data-label="Nenhuma conta. Use “Adicionar” para cadastrar."
      >
        <template #body="{ row: c }: { row: Conta }">
          <q-tr :class="{ 'linha-estornada': !c.ativa }">
            <q-td class="codigo" :style="{ paddingLeft: `${8 + (c.codigo.split('.').length - 1) * 12}px` }">{{ c.codigo }}</q-td>
            <q-td>{{ c.descricao }}<div v-if="c.observacao" class="texto-secundario text-caption">{{ c.observacao }}</div></q-td>
            <q-td>{{ c.tipoConta }}</q-td>
            <q-td>{{ c.naturezaDespesa }}</q-td>
            <q-td class="codigo">{{ c.contaSubstituida }}</q-td>
            <q-td>{{ data(c.inicio) }}</q-td>
            <q-td>{{ c.ativa ? 'Ativa' : 'Inativa' }}</q-td>
            <q-td class="text-right">
              <q-btn v-if="podeEditar" flat dense no-caps color="primary" icon="sym_r_edit" label="Alterar" :aria-label="`Alterar conta ${c.codigo}`" @click="abrir(c)" />
            </q-td>
          </q-tr>
        </template>
      </q-table>
      <p class="texto-secundario text-caption">{{ itens.length }} de {{ lista.data.value.length }} registros</p>
    </template>

    <q-dialog v-model="aberto">
      <q-card class="dialogo" role="dialog" aria-labelledby="titulo-conta">
        <q-form novalidate @submit.prevent="enviar">
          <q-card-section>
            <h2 id="titulo-conta" class="titulo-dialogo">{{ editando ? 'Alterar' : 'Adicionar' }} conta</h2>
          </q-card-section>
          <q-card-section class="row q-col-gutter-md">
            <q-input
              v-model="codigo"
              class="col-12 col-sm-4"
              label="Código *"
              outlined
              dense
              maxlength="30"
              :readonly="!!editando"
              :hint="editando ? 'O código não pode ser alterado' : 'Ex.: 3.3.90.30'"
            />
            <q-select v-model="form.tipoContaId" class="col-12 col-sm-4" :options="opcoesTipo" label="Tipo de conta *" emit-value map-options outlined dense />
            <q-input v-model="form.inicio" class="col-12 col-sm-4" type="date" label="Início *" stack-label outlined dense />
            <q-input v-model="form.descricao" class="col-12" label="Descrição *" outlined dense maxlength="300" />
            <SelectPesquisavel v-model="form.naturezaDespesaId" class="col-12" :opcoes="opcoesNatureza" rotulo="Natureza de despesa" />
            <SelectPesquisavel v-model="form.contaSubstituidaId" class="col-12" :opcoes="opcoesConta" rotulo="Conta substituída" />
            <q-input v-model="form.observacao" class="col-12" type="textarea" autogrow label="Observação" outlined dense maxlength="1000" />
            <div v-if="editando" class="col-12"><q-checkbox v-model="form.ativa" label="Ativa" /></div>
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
.dialogo { width: 100%; max-width: 680px; }
.campo-pesquisa { width: 280px; }
.cabecalho-pagina { gap: 8px; }
</style>
