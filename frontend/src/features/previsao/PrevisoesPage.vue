<script setup lang="ts">
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { computed, reactive, ref } from 'vue'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { opcoes, useUnidadesGestoras } from '../receita/arrecadacao'
import { formatarMoeda } from '../receita/formato'
import { useAcesso } from '../inicio/usuario'
import DialogoHistoricoPrevisao from './DialogoHistoricoPrevisao.vue'
import { exercicios, type FiltroPrevisao, type Previsao, usePrevisoes } from './previsao'

const filtroInicial = (): FiltroPrevisao => ({ exercicio: new Date().getFullYear(), unidadeGestoraId: null })
const rascunho = reactive<FiltroPrevisao>(filtroInicial())
const filtro = ref<FiltroPrevisao>(filtroInicial())

const unidades = useUnidadesGestoras()
const opcoesUg = computed(() => opcoes(unidades.data.value, (u) => u.nome))
const lista = usePrevisoes(filtro)
const dados = computed(() => lista.data.value)

/** Cadastrar e revisar previsão exige acesso completo à Receita. */
const podeCadastrar = useAcesso('receita').completo
const historicoDe = ref<number | null>(null)

function pesquisar() {
  filtro.value = { ...rascunho }
}

const colunas = colunasOrdenaveis([
  { name: 'ug', label: 'UG', field: (p: Previsao) => p.unidadeGestora.codigo, align: 'left' as const },
  { name: 'natureza', label: 'Natureza', field: (p: Previsao) => p.natureza.codigo, align: 'left' as const },
  { name: 'descricao', label: 'Descrição', field: (p: Previsao) => p.natureza.descricao, align: 'left' as const },
  { name: 'fonte', label: 'Fonte', field: (p: Previsao) => p.fonte.codigo, align: 'left' as const },
  { name: 'inicial', label: 'Previsto na LOA', field: 'valorInicial', align: 'right' as const },
  { name: 'atual', label: 'Previsão atualizada', field: 'valorAtual', align: 'right' as const },
  { name: 'revisoes', label: 'Revisões', field: 'quantidadeRevisoes', align: 'center' as const },
  { name: 'acoes', label: 'Ações', field: 'id', align: 'right' as const, headerClasses: 'sr-only' },
])
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between">
      <div>
        <p class="sobretitulo">Planejamento</p>
        <h1 class="titulo-pagina">Previsões do exercício</h1>
      </div>
      <div class="row q-gutter-sm">
        <q-btn outline color="primary" icon="sym_r_compare_arrows" label="Previsto x realizado" to="/previsoes/comparativo" />
        <q-btn v-if="podeCadastrar" unelevated color="primary" icon="sym_r_add" label="Previsão de Receita" to="/previsoes/cadastro" />
      </div>
    </header>

    <q-form class="filtro bg-creme q-pa-md" @submit.prevent="pesquisar">
      <div class="row q-col-gutter-md items-center">
        <q-select v-model="rascunho.exercicio" class="col-6 col-md-2" :options="exercicios()" label="Exercício" outlined dense bg-color="white" />
        <SelectPesquisavel v-model="rascunho.unidadeGestoraId" class="col-12 col-md-6" rotulo="Unidade Gestora" :opcoes="opcoesUg" bg-color="white" />
        <div class="col-12 col-md-4 row justify-end">
          <q-btn type="submit" unelevated color="primary" icon="sym_r_search" label="Pesquisar" />
        </div>
      </div>
    </q-form>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="lista.error.value" class="texto-alerta">Não foi possível pesquisar: {{ lista.error.value.message }}</p>

    <template v-if="dados">
      <div class="row items-baseline justify-between q-gutter-x-lg">
        <p class="texto-secundario q-mb-none">{{ dados.itens.length }} previsão(ões) em {{ filtro.exercicio }}</p>
        <p class="q-mb-none">
          LOA: <strong class="codigo">{{ formatarMoeda(dados.totalInicial) }}</strong>
          <span class="q-ml-lg">Atualizada: <strong class="codigo">{{ formatarMoeda(dados.totalAtual) }}</strong></span>
        </p>
      </div>

      <p v-if="dados.itens.length === 0" class="vazio">
        Nenhuma previsão cadastrada para {{ filtro.exercicio }}.<template v-if="podeCadastrar"> Use “Previsão de Receita” para lançar os valores da LOA.</template>
      </p>

      <q-table
        v-else
        class="tabela-grp"
        flat
        bordered
        dense
        :rows="dados.itens"
        :columns="colunas"
        row-key="id"
        :pagination="{ rowsPerPage: 0 }"
        hide-bottom
      >
        <template #body="{ row: p }: { row: Previsao }">
          <q-tr>
            <q-td class="codigo" :title="p.unidadeGestora.descricao">{{ p.unidadeGestora.codigo }}</q-td>
            <q-td class="codigo">{{ p.natureza.codigo }}</q-td>
            <q-td class="descricao">{{ p.natureza.descricao }}</q-td>
            <q-td class="codigo" :title="p.fonte.descricao">{{ p.fonte.codigo }}</q-td>
            <q-td class="text-right codigo">{{ formatarMoeda(p.valorInicial) }}</q-td>
            <q-td class="text-right codigo">{{ formatarMoeda(p.valorAtual) }}</q-td>
            <q-td class="text-center">{{ p.quantidadeRevisoes }}</q-td>
            <q-td class="text-right">
              <q-btn flat dense no-caps color="primary" icon="sym_r_history" label="Histórico e revisões" @click="historicoDe = p.id" />
            </q-td>
          </q-tr>
        </template>
      </q-table>
    </template>

    <DialogoHistoricoPrevisao :previsao-id="historicoDe" @fechar="historicoDe = null" />
  </section>
</template>

<style scoped>
.filtro { border: 1px solid var(--grp-borda); border-radius: 8px; }
.descricao { white-space: normal; min-width: 220px; }
.vazio {
  border: 1px dashed var(--grp-interface);
  border-radius: 8px;
  padding: 2rem;
  text-align: center;
  color: var(--grp-texto-secundario);
}
</style>
