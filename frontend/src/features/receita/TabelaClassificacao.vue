<script setup lang="ts">
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { useQuery } from '@tanstack/vue-query'
import { computed, ref, toRef } from 'vue'
import { getJson } from '../../api/cliente'
import { usePodeAlterarTabelas } from '../tabelas/tabelas'
import DialogoInclusaoClassificacao, { type TipoClassificacao } from './DialogoInclusaoClassificacao.vue'

interface Item {
  id: number
  codigo: string
  descricao: string
}

const props = defineProps<{ titulo: string; caminho: string; tipo: TipoClassificacao }>()

const podeEditar = usePodeAlterarTabelas()
const filtro = ref('')
const incluindo = ref(false)
const aviso = ref<string | null>(null)
const caminho = toRef(props, 'caminho')
const { data, isPending, error } = useQuery({
  queryKey: [caminho],
  queryFn: () => getJson<Item[]>(caminho.value),
})

const itens = computed(() => {
  const termo = filtro.value.trim().toLowerCase()
  return (data.value ?? []).filter(
    (i) => !termo || i.codigo.toLowerCase().includes(termo) || i.descricao.toLowerCase().includes(termo),
  )
})

const colunas = colunasOrdenaveis([
  { name: 'codigo', label: 'Código', field: 'codigo', align: 'left' as const, classes: 'codigo', style: 'width: 160px' },
  { name: 'descricao', label: 'Descrição', field: 'descricao', align: 'left' as const },
])

function adicionar() {
  aviso.value = null
  incluindo.value = true
}
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between cabecalho-pagina">
      <div>
        <p class="sobretitulo">Tabelas › Receita</p>
        <h1 class="titulo-pagina">{{ titulo }}</h1>
      </div>
      <div class="row items-center q-gutter-sm">
        <q-input
          v-model="filtro"
          aria-label="Pesquisar"
          placeholder="Pesquisar por código ou descrição"
          outlined
          dense
          clearable
          clear-icon="sym_r_close"
          class="campo-pesquisa"
        >
          <template #prepend><q-icon name="sym_r_search" class="icone-interface" /></template>
        </q-input>
        <q-btn v-if="podeEditar" unelevated color="primary" icon="sym_r_add" label="Adicionar" @click="adicionar" />
      </div>
    </header>

    <p v-if="aviso" role="status" class="aviso"><q-icon name="sym_r_check_circle" class="icone-interface" />{{ aviso }}</p>

    <DialogoInclusaoClassificacao
      v-model="incluindo"
      :tipo="tipo"
      @salvo="(codigo) => (aviso = `Código ${codigo} incluído com sucesso.`)"
    />

    <p v-if="isPending" class="texto-secundario">Carregando…</p>
    <p v-else-if="error" class="texto-alerta">Não foi possível carregar: {{ error.message }}</p>

    <template v-if="data">
      <q-table
        class="tabela-grp"
        flat
        bordered
        dense
        :rows="itens"
        :columns="colunas"
        row-key="id"
        :pagination="{ rowsPerPage: 0 }"
        hide-bottom
        no-data-label="Nenhum registro encontrado"
      />
      <p class="texto-secundario text-caption">{{ itens.length }} de {{ data.length }} registros</p>
    </template>
  </section>
</template>

<style scoped>
.campo-pesquisa { width: 320px; }
.cabecalho-pagina { gap: 8px; }
</style>
