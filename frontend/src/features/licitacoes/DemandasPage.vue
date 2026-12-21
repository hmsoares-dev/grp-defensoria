<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useAcesso } from '../inicio/usuario'
import { formatarData, formatarMoeda } from '../receita/formato'
import { type Demanda, PRIORIDADES, rotulos, SITUACOES_DEMANDA, type SituacaoDemanda, useDemandas } from './licitacoes'

const router = useRouter()
const ano = ref<number | null>(new Date().getFullYear() + 1)
const pedida = router.currentRoute.value.query.situacao
const situacao = ref<SituacaoDemanda | null>(typeof pedida === 'string' && pedida in SITUACOES_DEMANDA ? (pedida as SituacaoDemanda) : null)
const lista = useDemandas(ano)
const pode = useAcesso('licitacoes.demandas')

const anos = computed(() => {
  const atual = new Date().getFullYear()
  return [atual - 1, atual, atual + 1, atual + 2]
})

const linhas = computed(() => (lista.data.value ?? []).filter((d) => !situacao.value || d.situacao === situacao.value))
const contagem = computed(() => {
  const c: Partial<Record<SituacaoDemanda, number>> = {}
  for (const d of lista.data.value ?? []) c[d.situacao] = (c[d.situacao] ?? 0) + 1
  return c
})

const colunas = [
  { name: 'numero', label: 'Demanda', field: 'numeroAno', align: 'left' as const },
  { name: 'objeto', label: 'Objeto e Unidade', field: 'objeto', align: 'left' as const },
  { name: 'categoria', label: 'Categoria', field: 'categoria', align: 'left' as const },
  { name: 'data', label: 'Precisa até', field: 'dataDesejada', align: 'left' as const },
  { name: 'valor', label: 'Valor estimado', field: 'valorTotal', align: 'right' as const },
  { name: 'situacao', label: 'Situação', field: 'situacao', align: 'left' as const },
]

function abrir(d: Demanda) {
  router.push(`/licitacoes/demandas/${d.id}`)
}
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between">
      <div>
        <p class="sobretitulo">Planejamento e Licitações</p>
        <h1 class="titulo-pagina">Demandas das Unidades</h1>
        <p class="texto-secundario q-mb-none">
          Documento de Formalização da Demanda (DFD): a Unidade registra o que precisa e envia para análise; as aprovadas entram no PCA.
        </p>
      </div>
      <q-btn v-if="pode.editar.value" unelevated color="primary" icon="sym_r_add" label="Nova demanda" to="/licitacoes/demandas/nova" />
    </header>

    <div class="row q-col-gutter-md items-center">
      <q-select v-model="ano" class="col-6 col-md-2" :options="anos" label="Ano do PCA" outlined dense />
      <div class="col-12 col-md-10 row q-gutter-sm">
        <q-chip
          clickable
          :outline="situacao !== null"
          color="primary"
          text-color="white"
          @click="situacao = null"
        >
          Todas ({{ lista.data.value?.length ?? 0 }})
        </q-chip>
        <q-chip
          v-for="s in rotulos(SITUACOES_DEMANDA)"
          :key="s.value"
          clickable
          :outline="situacao !== s.value"
          color="primary"
          :text-color="situacao === s.value ? 'white' : 'primary'"
          @click="situacao = s.value"
        >
          {{ s.label }} ({{ contagem[s.value] ?? 0 }})
        </q-chip>
      </div>
    </div>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="lista.error.value" class="texto-alerta">Não foi possível carregar: {{ lista.error.value.message }}</p>
    <p v-else-if="linhas.length === 0" class="vazio">Nenhuma demanda para este filtro.</p>
    <q-table
      v-else
      class="tabela-grp"
      flat
      bordered
      dense
      :rows="linhas"
      :columns="colunas"
      row-key="id"
      :pagination="{ rowsPerPage: 20 }"
      rows-per-page-label="Linhas por página"
    >
      <template #body="{ row: d }: { row: Demanda }">
        <q-tr class="cursor-pointer" tabindex="0" @click="abrir(d)" @keyup.enter="abrir(d)">
          <q-td>
            <span class="codigo text-weight-bold">{{ d.numeroAno }}</span>
            <div class="texto-secundario pequeno">UG {{ d.unidadeGestora.codigo }} · prioridade {{ PRIORIDADES[d.prioridade].toLowerCase() }}</div>
          </q-td>
          <q-td class="quebra">
            {{ d.objeto }}
            <div class="texto-secundario pequeno">{{ d.unidadeRequisitante }} · {{ d.responsavel }}</div>
          </q-td>
          <q-td>{{ d.categoria }}</q-td>
          <q-td>{{ formatarData(d.dataDesejada) }}</q-td>
          <q-td class="text-right codigo">{{ formatarMoeda(d.valorTotal) }}</q-td>
          <q-td>{{ SITUACOES_DEMANDA[d.situacao] }}</q-td>
        </q-tr>
      </template>
    </q-table>
  </section>
</template>

<style scoped>
.pequeno { font-size: 0.75rem; font-family: Figtree, sans-serif; }
.quebra { white-space: normal; min-width: 240px; }
.vazio {
  border: 1px dashed var(--grp-interface);
  border-radius: 8px;
  padding: 2rem;
  text-align: center;
  color: var(--grp-texto-secundario);
}
</style>
