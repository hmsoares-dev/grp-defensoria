<script setup lang="ts">
import { colunasOrdenaveis, compararNumeroAno } from '../../componentes/ordenacao'
import { computed, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { formatarDocumento, opcoesApoio, useItensApoio } from '../contratos/contratos'
import { opcoes, useUnidadesGestoras } from '../receita/arrecadacao'
import { formatarMoeda } from '../receita/formato'
import {
  type DespesaResumo,
  type FiltrosDespesa,
  filtrosVazios,
  SITUACOES_DESPESA,
  type SituacaoDespesa,
  useDespesas,
} from './despesas'

const router = useRouter()
const unidades = useUnidadesGestoras()
const classificacoes = useItensApoio('CLASSIFICACAO')
const centros = useItensApoio('CENTRO_CUSTO')

/** Os filtros só valem quando o usuário clica em Pesquisar (como no sistema atual). */
const form = reactive<FiltrosDespesa>(filtrosVazios())
const aplicados = ref<FiltrosDespesa>(filtrosVazios())
const lista = useDespesas(aplicados)

function pesquisar() {
  aplicados.value = JSON.parse(JSON.stringify(form))
}

function limpar() {
  Object.assign(form, filtrosVazios())
  pesquisar()
}

const opcoesUg = computed(() => opcoes(unidades.data.value, (u) => u.nome))
const opcoesSituacao = (Object.keys(SITUACOES_DESPESA) as SituacaoDespesa[]).map((s) => ({
  value: s,
  label: SITUACOES_DESPESA[s],
}))

function abrir(d: DespesaResumo) {
  router.push(`/despesas/${d.id}`)
}

const colunas = colunasOrdenaveis([
  { name: 'processo', label: 'Processo (número/ano)', field: 'processoAdministrativo', align: 'left' as const, sort: compararNumeroAno },
  { name: 'fornecedores', label: 'Fornecedores', field: (d: DespesaResumo) => d.fornecedores[0]?.nome, align: 'left' as const },
  { name: 'classificacao', label: 'Classificação', field: (d: DespesaResumo) => d.classificacao?.descricao, align: 'left' as const },
  { name: 'situacao', label: 'Status', field: (d: DespesaResumo) => SITUACOES_DESPESA[d.situacao], align: 'left' as const },
  { name: 'empenhado', label: 'Valor empenhado', field: 'empenhado', align: 'right' as const },
  { name: 'centros', label: 'Centro de custo', field: (d: DespesaResumo) => d.centrosCusto.map((x) => x.descricao).join(', '), align: 'left' as const },
])
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between">
      <div>
        <p class="sobretitulo">Despesa sem contrato</p>
        <h1 class="titulo-pagina">Pesquisa de despesa sem contrato</h1>
      </div>
      <q-btn unelevated color="primary" icon="sym_r_add" label="Nova despesa sem contrato" to="/despesas/nova" />
    </header>

    <q-form class="filtros bg-creme" role="search" aria-label="Filtros de despesas sem contrato" @submit.prevent="pesquisar">
      <div class="row q-col-gutter-md">
        <SelectPesquisavel v-model="form.unidadeGestoraId" class="col-12 col-md-4" :opcoes="opcoesUg" rotulo="Estrutura (Unidade Gestora)" />
        <q-input v-model="form.fornecedor" class="col-12 col-md-4" label="Fornecedor (nome ou CNPJ/CPF)" outlined dense clearable />
        <q-input v-model="form.processo" class="col-12 col-md-4" label="Número do processo administrativo" outlined dense clearable />
        <q-select
          v-model="form.situacao"
          class="col-12 col-md-4"
          :options="opcoesSituacao"
          label="Status da despesa"
          multiple
          emit-value
          map-options
          use-chips
          outlined
          dense
        />
        <SelectPesquisavel
          v-model="form.classificacaoId"
          class="col-12 col-md-4"
          :opcoes="opcoesApoio(classificacoes.data.value, [form.classificacaoId])"
          rotulo="Classificação da despesa"
        />
        <SelectPesquisavel
          v-model="form.centroCustoId"
          class="col-12 col-md-4"
          :opcoes="opcoesApoio(centros.data.value, [form.centroCustoId])"
          rotulo="Centro de custo"
          vazio="Nenhum centro de custo cadastrado"
        />
      </div>
      <div class="row justify-end q-gutter-sm q-mt-sm">
        <q-btn outline color="primary" label="Limpar" @click="limpar" />
        <q-btn type="submit" unelevated color="primary" icon="sym_r_search" label="Pesquisar" />
      </div>
    </q-form>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="lista.error.value" class="texto-alerta">Não foi possível carregar: {{ lista.error.value.message }}</p>
    <template v-else-if="lista.data.value">
      <p class="texto-secundario q-mb-none" aria-live="polite">
        {{ lista.data.value.length }} despesa(s) encontrada(s), das mais recentes para as mais antigas.
      </p>
      <p v-if="lista.data.value.length === 0" class="vazio">
        Nenhuma despesa encontrada com esses filtros. Use “Nova despesa sem contrato” para cadastrar.
      </p>
      <q-table
        v-else
        class="tabela-grp"
        flat
        bordered
        dense
        :rows="lista.data.value"
        :columns="colunas"
        row-key="id"
        :pagination="{ rowsPerPage: 15 }"
        :rows-per-page-options="[15, 30, 50, 0]"
        rows-per-page-label="Linhas por página"
      >
        <template #body="{ row: d }: { row: DespesaResumo }">
          <q-tr class="cursor-pointer" tabindex="0" @click="abrir(d)" @keyup.enter="abrir(d)">
            <q-td>
              <span class="codigo text-weight-bold">{{ d.processoAdministrativo }}</span>
              <div class="texto-secundario pequeno">UG {{ d.unidadeGestora.codigo }}</div>
            </q-td>
            <q-td class="quebra">
              <div v-for="f in d.fornecedores" :key="f.id">
                {{ f.nome }}
                <div class="texto-secundario pequeno codigo">{{ formatarDocumento(f.documento) }}</div>
              </div>
            </q-td>
            <q-td>{{ d.classificacao?.descricao ?? '—' }}</q-td>
            <q-td>{{ SITUACOES_DESPESA[d.situacao] }}</q-td>
            <q-td class="text-right codigo">{{ formatarMoeda(d.empenhado) }}</q-td>
            <q-td class="quebra">{{ d.centrosCusto.map((x) => x.descricao).join(', ') || '—' }}</q-td>
          </q-tr>
        </template>
      </q-table>
    </template>
  </section>
</template>

<style scoped>
.filtros {
  padding: 1rem;
  border-radius: 8px;
  border: 1px solid var(--grp-interface);
}
.pequeno { font-size: 0.75rem; }
.quebra { white-space: normal; min-width: 180px; }
.vazio {
  border: 1px dashed var(--grp-interface);
  border-radius: 8px;
  padding: 2rem;
  text-align: center;
  color: var(--grp-texto-secundario);
}
</style>
