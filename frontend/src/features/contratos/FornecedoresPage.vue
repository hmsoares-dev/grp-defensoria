<script setup lang="ts">
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { ref } from 'vue'
import { formatarData } from '../receita/formato'
import { type Fornecedor, formatarDocumento, useFornecedores } from './contratos'
import DialogoFornecedor from './DialogoFornecedor.vue'

const termo = ref('')
const pesquisa = ref('')
const lista = useFornecedores(pesquisa)
const aberto = ref(false)
const editando = ref<Fornecedor | null>(null)

function novo() {
  editando.value = null
  aberto.value = true
}

function editar(f: Fornecedor) {
  editando.value = f
  aberto.value = true
}

const colunas = colunasOrdenaveis([
  { name: 'documento', label: 'CNPJ / CPF', field: 'documento', align: 'left' as const },
  { name: 'nome', label: 'Nome / razão social', field: 'nome', align: 'left' as const },
  { name: 'municipio', label: 'Município/UF', field: 'municipio', align: 'left' as const },
  { name: 'situacao', label: 'Situação', field: 'ativo', align: 'left' as const },
  { name: 'alterado', label: 'Alterado por/data', field: 'alteradoEm', align: 'left' as const },
  { name: 'acoes', label: 'Ações', field: 'id', align: 'right' as const, headerClasses: 'sr-only' },
])
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between">
      <div>
        <p class="sobretitulo">Contratos › Cadastros</p>
        <h1 class="titulo-pagina">Fornecedores</h1>
      </div>
      <q-btn unelevated color="primary" icon="sym_r_add" label="Novo fornecedor" @click="novo" />
    </header>

    <q-form class="row q-col-gutter-sm items-center" role="search" @submit.prevent="pesquisa = termo">
      <q-input v-model="termo" class="col-12 col-md-6" label="Nome, nome fantasia, CNPJ ou CPF" outlined dense clearable />
      <div class="col-auto">
        <q-btn type="submit" unelevated color="primary" icon="sym_r_search" label="Pesquisar" />
      </div>
    </q-form>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="lista.error.value" class="texto-alerta">Não foi possível carregar: {{ lista.error.value.message }}</p>
    <template v-else-if="lista.data.value">
      <p v-if="lista.data.value.length === 0" class="texto-secundario">Nenhum fornecedor encontrado.</p>
      <q-table
        v-else
        class="tabela-grp"
        flat
        bordered
        dense
        :rows="lista.data.value"
        :columns="colunas"
        row-key="id"
        :pagination="{ rowsPerPage: 20 }"
        rows-per-page-label="Linhas por página"
      >
        <template #body="{ row: f }: { row: Fornecedor }">
          <q-tr :class="{ 'linha-estornada': !f.ativo }">
            <q-td class="codigo">{{ formatarDocumento(f.documento) }}</q-td>
            <q-td>
              {{ f.nome }}
              <div v-if="f.nomeFantasia" class="texto-secundario">{{ f.nomeFantasia }}</div>
            </q-td>
            <q-td>{{ [f.municipio, f.uf].filter(Boolean).join('/') || '—' }}</q-td>
            <q-td>{{ f.ativo ? 'Ativo' : 'Inativo' }}</q-td>
            <q-td class="texto-secundario">{{ f.alteradoPor }} · {{ formatarData(f.alteradoEm.slice(0, 10)) }}</q-td>
            <q-td class="text-right">
              <q-btn flat dense no-caps color="primary" icon="sym_r_edit" label="Alterar" @click="editar(f)" />
            </q-td>
          </q-tr>
        </template>
      </q-table>
    </template>

    <DialogoFornecedor v-model="aberto" :fornecedor="editando" />
  </section>
</template>
