<script setup lang="ts">
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { formatarData, formatarMoeda } from '../receita/formato'
import { type Alteracao, RECURSOS, SITUACOES_ALTERACAO, TIPOS_ALTERACAO, type TipoAlteracao, useAlteracoes } from './execucao'
import SeletorExercicio from './SeletorExercicio.vue'

const router = useRouter()
const exercicio = ref<number | null>(null)
const seletor = ref<InstanceType<typeof SeletorExercicio> | null>(null)
const lista = useAlteracoes(exercicio)
const tipo = ref<TipoAlteracao | null>(null)
const opcoesTipo = Object.entries(TIPOS_ALTERACAO).map(([value, t]) => ({ value, label: t.nome }))

const filtradas = computed(() => (lista.data.value ?? []).filter((a) => !tipo.value || a.tipo === tipo.value))

function abrir(a: Alteracao) {
  router.push(`/orcamento/alteracoes/${a.id}`)
}

const colunas = colunasOrdenaveis([
  { name: 'numero', label: 'Nº', field: (a: Alteracao) => a.exercicio * 100000 + a.numero, align: 'left' as const },
  { name: 'tipo', label: 'Tipo', field: (a: Alteracao) => TIPOS_ALTERACAO[a.tipo].nome, align: 'left' as const },
  { name: 'ato', label: 'Ato', field: 'numeroAto', align: 'left' as const },
  { name: 'acrescimos', label: 'Acréscimos', field: 'totalAcrescimos', align: 'right' as const },
  { name: 'reducoes', label: 'Reduções', field: 'totalReducoes', align: 'right' as const },
  { name: 'situacao', label: 'Situação', field: (a: Alteracao) => SITUACOES_ALTERACAO[a.situacao], align: 'left' as const },
  { name: 'acoes', label: 'Ações', field: 'id', align: 'right' as const, headerClasses: 'sr-only' },
])
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between q-col-gutter-md">
      <div>
        <p class="sobretitulo">Orçamento · Execução orçamentária</p>
        <h1 class="titulo-pagina">Alterações orçamentárias</h1>
      </div>
      <div class="row q-gutter-sm items-center">
        <SeletorExercicio ref="seletor" v-model="exercicio" />
        <q-btn
          unelevated
          color="primary"
          icon="sym_r_add"
          label="Nova alteração"
          :disable="!exercicio"
          :to="exercicio ? `/orcamento/alteracoes/nova?exercicio=${exercicio}` : undefined"
        />
      </div>
    </header>

    <p class="texto-secundario q-mb-none">
      Créditos adicionais (suplementar, especial e extraordinário) e remanejamentos da LOA publicada. Só mudam o
      saldo das dotações depois de efetivados pelo Administrador.
    </p>

    <p v-if="seletor?.vazio" class="vazio">
      Nenhuma LOA publicada. Créditos e remanejamentos só existem depois de publicar a LOA em
      <router-link to="/orcamento/loa">Orçamento &gt; LOA</router-link>.
    </p>

    <template v-else-if="exercicio">
      <q-select
        v-model="tipo"
        :options="opcoesTipo"
        label="Filtrar por tipo"
        emit-value
        map-options
        outlined
        dense
        clearable
        clear-icon="sym_r_close"
        style="max-width: 320px"
      />
      <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
      <p v-else-if="lista.error.value" class="texto-alerta">Não foi possível carregar: {{ lista.error.value.message }}</p>
      <p v-else-if="filtradas.length === 0" class="vazio">
        Nenhuma alteração{{ tipo ? ' desse tipo' : '' }} em {{ exercicio }}. Use “Nova alteração” para abrir um crédito
        adicional ou remanejamento.
      </p>
      <q-table
        v-else
        class="tabela-grp"
        flat
        bordered
        dense
        :rows="filtradas"
        :columns="colunas"
        row-key="id"
        :pagination="{ rowsPerPage: 0 }"
        hide-bottom
      >
        <template #body="{ row: a }: { row: Alteracao }">
          <q-tr class="cursor-pointer" @click="abrir(a)">
            <q-td class="codigo text-weight-bold">{{ a.numero }}/{{ a.exercicio }}</q-td>
            <q-td>
              {{ TIPOS_ALTERACAO[a.tipo].nome }}
              <div v-if="a.recurso" class="detalhe">{{ RECURSOS[a.recurso] }}</div>
            </q-td>
            <q-td>
              <template v-if="a.numeroAto">{{ a.tipoAto }} nº {{ a.numeroAto }}</template>
              <template v-else>—</template>
              <div v-if="a.dataAto" class="detalhe">de {{ formatarData(a.dataAto) }}</div>
            </q-td>
            <q-td class="text-right codigo">{{ formatarMoeda(a.totalAcrescimos) }}</q-td>
            <q-td class="text-right codigo">{{ a.totalReducoes ? formatarMoeda(a.totalReducoes) : '—' }}</q-td>
            <q-td>
              <span class="situacao" :class="`situacao--${a.situacao.toLowerCase()}`">
                <q-icon v-if="a.situacao === 'EFETIVADA'" name="sym_r_lock" />{{ SITUACOES_ALTERACAO[a.situacao] }}
              </span>
            </q-td>
            <q-td class="text-right">
              <q-btn flat dense no-caps color="primary" icon="sym_r_open_in_new" label="Abrir" @click.stop="abrir(a)" />
            </q-td>
          </q-tr>
        </template>
      </q-table>
    </template>
  </section>
</template>

<style scoped>
.detalhe { font-size: 0.78rem; color: var(--grp-texto-secundario); }
.vazio {
  border: 1px dashed var(--grp-interface);
  border-radius: 8px;
  padding: 2rem;
  text-align: center;
  color: var(--grp-texto-secundario);
}
</style>
