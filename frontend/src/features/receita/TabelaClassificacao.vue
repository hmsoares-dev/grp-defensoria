<script setup lang="ts">
import { useMostrarAviso } from '../../componentes/mostrarAviso'
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { useQuasar } from 'quasar'
import { computed, ref, toRef } from 'vue'
import { deleteJson, ErroApi, getJson } from '../../api/cliente'
import { data as dataBr, usePodeAlterarTabelas, usePodeExcluirTabelas } from '../tabelas/tabelas'
import DialogoClassificacao, { type ItemClassificacao, type TipoClassificacao } from './DialogoClassificacao.vue'
import DialogoHistoricoFonte from './DialogoHistoricoFonte.vue'
import { hojeIso } from './formato'

const props = defineProps<{ titulo: string; caminho: string; tipo: TipoClassificacao }>()

const $q = useQuasar()
const cliente = useQueryClient()
const podeEditar = usePodeAlterarTabelas()
const podeExcluir = usePodeExcluirTabelas()
const filtro = ref('')
const aberto = ref(false)
const editando = ref<ItemClassificacao | null>(null)
const historicoAberto = ref(false)
const historicoId = ref<number | null>(null)
const aviso = ref<string | null>(null)
const erro = ref<string | null>(null)
useMostrarAviso(aviso, erro)
const caminho = toRef(props, 'caminho')
const { data, isPending, error } = useQuery({
  queryKey: [caminho],
  queryFn: () => getJson<ItemClassificacao[]>(caminho.value),
})

const itens = computed(() => {
  const termo = filtro.value.trim().toLowerCase()
  return (data.value ?? []).filter(
    (i) => !termo || i.codigo.toLowerCase().includes(termo) || i.descricao.toLowerCase().includes(termo),
  )
})

const fonteDoHistorico = computed(() => data.value?.find((i) => i.id === historicoId.value) ?? null)
function abrirHistorico(item: ItemClassificacao) {
  historicoId.value = item.id
  historicoAberto.value = true
}

/** "Ativa. Muda para 1.500.11 em 01/02/2027" */
function situacao(i: ItemClassificacao) {
  const marcada = i.nomenclaturas?.find((n) => n.inicio > hojeIso())
  const nome = marcada && (marcada.codigo === i.codigo ? `“${marcada.descricao}”` : marcada.codigo)
  return (i.ativa === false ? 'Inativa' : 'Ativa') + (marcada ? `. Muda para ${nome} em ${dataBr(marcada.inicio)}` : '')
}

const vigencia = (i: ItemClassificacao) =>
  i.vigenciaFim ? `${dataBr(i.vigenciaInicio ?? null)} a ${dataBr(i.vigenciaFim)}` : `desde ${dataBr(i.vigenciaInicio ?? null)}`

const colunas = computed(() => colunasOrdenaveis([
  { name: 'codigo', label: 'Código', field: 'codigo', align: 'left' as const, classes: 'codigo', style: 'width: 160px' },
  { name: 'descricao', label: 'Descrição', field: 'descricao', align: 'left' as const, style: 'white-space: normal' },
  ...(props.tipo === 'natureza'
    ? [
        { name: 'classe', label: 'Tipo', field: (i: ItemClassificacao) => (i.analitica === false ? 'Sintética' : 'Analítica'), align: 'left' as const },
        { name: 'vigencia', label: 'Vigência', field: (i: ItemClassificacao) => i.vigenciaInicio, format: (_: unknown, i: ItemClassificacao) => vigencia(i), align: 'left' as const },
      ]
    : [{ name: 'situacao', label: 'Situação', field: situacao, align: 'left' as const, style: 'white-space: normal' }]),
  ...(podeEditar.value || podeExcluir.value || props.tipo === 'fonte'
    ? [{ name: 'acoes', label: 'Ações', field: 'id', align: 'right' as const, headerClasses: 'sr-only' }]
    : []),
]))

function abrir(item: ItemClassificacao | null) {
  aviso.value = null
  erro.value = null
  editando.value = item
  aberto.value = true
}

const excluir = useMutation({
  mutationFn: (item: ItemClassificacao) => deleteJson(`${caminho.value}/${item.id}`),
  onSuccess: () => cliente.invalidateQueries({ queryKey: [caminho.value] }),
})

function confirmarExclusao(item: ItemClassificacao) {
  aviso.value = null
  erro.value = null
  $q.dialog({
    title: `Excluir ${props.tipo === 'natureza' ? 'a natureza' : 'a fonte'} ${item.codigo}?`,
    message: `${item.descricao}. Só é possível excluir o que ainda não foi usado no sistema.`,
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(async () => {
    try {
      await excluir.mutateAsync(item)
      aviso.value = `Código ${item.codigo} excluído.`
    } catch (e) {
      erro.value = e instanceof ErroApi ? e.message : 'Não foi possível excluir. Tente novamente.'
    }
  })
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
        <q-btn v-if="podeEditar" unelevated color="primary" icon="sym_r_add" label="Adicionar" @click="abrir(null)" />
      </div>
    </header>

    <div v-if="aviso || erro" ref="areaAvisos">
      <p v-if="aviso" role="status" class="aviso"><q-icon name="sym_r_check_circle" class="icone-interface" />{{ aviso }}</p>
      <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>
    </div>

    <DialogoClassificacao
      v-model="aberto"
      :tipo="tipo"
      :item="editando"
      @salvo="(codigo) => (aviso = `Código ${codigo} ${editando ? 'alterado' : 'incluído'} com sucesso.`)"
    />

    <DialogoHistoricoFonte
      v-if="tipo === 'fonte'"
      v-model="historicoAberto"
      :fonte="fonteDoHistorico"
      :pode-cancelar="podeExcluir"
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
      >
        <template #body-cell-acoes="{ row }">
          <q-td class="text-right acoes">
            <q-btn v-if="tipo === 'fonte'" flat dense no-caps color="primary" icon="sym_r_history" label="Histórico" :aria-label="`Histórico ${row.codigo}`" @click="abrirHistorico(row)" />
            <q-btn v-if="podeEditar" flat dense no-caps color="primary" icon="sym_r_edit" label="Alterar" :aria-label="`Alterar ${row.codigo}`" @click="abrir(row)" />
            <q-btn v-if="podeExcluir" flat dense no-caps color="negative" icon="sym_r_delete" label="Excluir" :aria-label="`Excluir ${row.codigo}`" @click="confirmarExclusao(row)" />
          </q-td>
        </template>
      </q-table>
      <p class="texto-secundario text-caption">{{ itens.length }} de {{ data.length }} registros</p>
    </template>
  </section>
</template>

<style scoped>
.campo-pesquisa { width: 320px; }
.cabecalho-pagina { gap: 8px; }
.acoes { white-space: nowrap; }
</style>
