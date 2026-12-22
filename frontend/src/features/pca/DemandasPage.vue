<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ErroApi } from '../../api/cliente'
import { useAcesso } from '../inicio/usuario'
import { formatarData, formatarMoeda } from '../receita/formato'
import {
  type Demanda,
  PRIORIDADES,
  rotulos,
  SITUACOES_DEMANDA,
  type SituacaoDemanda,
  urlPlanilhaDemandas,
  useDemandas,
} from '../licitacoes/licitacoes'
import { baixarArquivo } from '../obras/obras'
import ImportarDemandas from './ImportarDemandas.vue'

const router = useRouter()
const $q = useQuasar()
const importando = ref(false)
const ano = ref<number | null>(new Date().getFullYear() + 1)
const pedida = router.currentRoute.value.query.situacao
const situacao = ref<SituacaoDemanda | null>(typeof pedida === 'string' && pedida in SITUACOES_DEMANDA ? (pedida as SituacaoDemanda) : null)
const lista = useDemandas(ano)
const pode = useAcesso('pca.demandas')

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
  { name: 'numero', label: 'Nº do DFD', field: (d: Demanda) => d.anoDocumento * 1000000 + d.numero, align: 'left' as const, sortable: true },
  { name: 'objeto', label: 'Objeto e área requisitante', field: 'objeto', align: 'left' as const, sortable: true },
  { name: 'categoria', label: 'Categoria no PNCP', field: 'categoria', align: 'left' as const, sortable: true },
  { name: 'data', label: 'Conclusão da contratação', field: 'dataDesejada', align: 'left' as const, sortable: true },
  { name: 'valor', label: 'Valor total', field: 'valorTotal', align: 'right' as const, sortable: true },
  { name: 'situacao', label: 'Situação', field: (d: Demanda) => SITUACOES_DEMANDA[d.situacao], align: 'left' as const, sortable: true },
]

async function baixar() {
  try {
    await baixarArquivo(urlPlanilhaDemandas({ ano: ano.value, situacao: situacao.value }), 'demandas-pca.xlsx')
  } catch (e) {
    $q.notify({ type: 'negative', message: e instanceof ErroApi ? e.message : 'Não foi possível gerar a planilha.' })
  }
}

function abrir(d: Demanda) {
  router.push(`/pca/demandas/${d.id}`)
}
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between">
      <div>
        <p class="sobretitulo">Plano de Contratações Anual</p>
        <h1 class="titulo-pagina">Documentos de Formalização da Demanda (DFD)</h1>
        <p class="texto-secundario q-mb-none">
          A área requisitante registra o que precisa e envia para análise; os DFDs aceitos entram no PCA.
        </p>
      </div>
      <div class="row q-gutter-sm">
        <q-btn outline no-caps color="primary" icon="sym_r_download" label="Baixar em Excel" @click="baixar" />
        <q-btn v-if="pode.editar.value" outline no-caps color="primary" icon="sym_r_upload_file" label="Importar planilha" @click="importando = true" />
        <q-btn v-if="pode.editar.value" unelevated color="primary" icon="sym_r_add" label="Novo DFD" to="/pca/demandas/nova" />
      </div>
    </header>
    <ImportarDemandas v-model="importando" :ano="ano" />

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
    <p v-else-if="linhas.length === 0" class="vazio">Nenhum DFD para este filtro.</p>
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
            <div class="texto-secundario pequeno">{{ d.uasg ? `UASG ${d.uasg}` : `UG ${d.unidadeGestora.codigo}` }} · prioridade {{ PRIORIDADES[d.prioridade].toLowerCase() }}</div>
          </q-td>
          <q-td class="quebra">
            {{ d.objeto }}
            <div class="texto-secundario pequeno">{{ [d.unidadeRequisitante, ...d.responsaveis.map((r) => r.nome)].join(' · ') }}</div>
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
