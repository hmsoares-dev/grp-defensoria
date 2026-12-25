<script setup lang="ts">
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { computed, reactive, ref } from 'vue'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { opcoes, useUnidadesGestoras } from '../receita/arrecadacao'
import { formatarData, formatarMoeda, MESES } from '../receita/formato'
import ComposicaoRealizado from './ComposicaoRealizado.vue'
import {
  exercicios,
  type FiltroPrevisao,
  formatarPercentual,
  type LinhaComparativo,
  useComparativo,
  useComparativoMensal,
} from './previsao'

const filtroInicial = (): FiltroPrevisao => ({ exercicio: new Date().getFullYear(), unidadeGestoraId: null, ate: null })
const rascunho = reactive<FiltroPrevisao>(filtroInicial())
const filtro = ref<FiltroPrevisao>(filtroInicial())

const unidades = useUnidadesGestoras()
const opcoesUg = computed(() => opcoes(unidades.data.value, (u) => u.nome))
const comparativo = useComparativo(filtro)
const dados = computed(() => comparativo.data.value)
const mensal = useComparativoMensal(filtro)
const meses = computed(() => mensal.data.value?.meses ?? [])
const numero = (n: number) => n.toLocaleString('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 })

function pesquisar() {
  filtro.value = { ...rascunho, ate: rascunho.ate || null }
}

const colunas = colunasOrdenaveis([
  { name: 'ug', label: 'UG', field: (l: LinhaComparativo) => l.unidadeGestora.codigo, align: 'left' as const },
  { name: 'natureza', label: 'Natureza', field: (l: LinhaComparativo) => l.natureza.codigo, align: 'left' as const },
  { name: 'fonte', label: 'Fonte', field: (l: LinhaComparativo) => l.fonte.codigo, align: 'left' as const },
  { name: 'inicial', label: 'Previsto na LOA', field: 'previstoInicial', align: 'right' as const },
  { name: 'atualizado', label: 'Previsão atualizada', field: 'previstoAtualizado', align: 'right' as const },
  { name: 'realizado', label: 'Realizado', field: 'realizado', align: 'right' as const },
  { name: 'diferenca', label: 'Diferença', field: 'diferenca', align: 'right' as const },
  { name: 'percentual', label: '% realizado', field: 'percentualRealizado', align: 'right' as const },
])
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between">
      <div>
        <p class="sobretitulo">Planejamento</p>
        <h1 class="titulo-pagina">Previsto x realizado</h1>
      </div>
      <q-btn outline color="primary" icon="sym_r_event_note" label="Previsões do exercício" to="/previsoes" />
    </header>

    <q-form class="filtro bg-creme q-pa-md" @submit.prevent="pesquisar">
      <div class="row q-col-gutter-md items-center">
        <q-select v-model="rascunho.exercicio" class="col-6 col-md-2" :options="exercicios()" label="Exercício" outlined dense bg-color="white" />
        <q-input
          v-model="rascunho.ate"
          class="col-6 col-md-3"
          type="date"
          label="Posição em"
          stack-label
          outlined
          dense
          bg-color="white"
          hint="Vazio: hoje (ou 31/12 para anos passados)"
        />
        <SelectPesquisavel v-model="rascunho.unidadeGestoraId" class="col-12 col-md-5" rotulo="Unidade Gestora" :opcoes="opcoesUg" bg-color="white" />
        <div class="col-12 col-md-2 row justify-end">
          <q-btn type="submit" unelevated color="primary" icon="sym_r_search" label="Pesquisar" />
        </div>
      </div>
    </q-form>

    <p v-if="comparativo.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="comparativo.error.value" class="texto-alerta">
      Não foi possível gerar o comparativo: {{ comparativo.error.value.message }}
    </p>

    <template v-if="dados">
      <div class="indicadores">
        <div class="indicador">
          <span class="indicador__rotulo">Previsão atualizada</span>
          <strong class="indicador__valor codigo">{{ formatarMoeda(dados.totalPrevistoAtualizado) }}</strong>
          <span class="texto-secundario">LOA: {{ formatarMoeda(dados.totalPrevistoInicial) }}</span>
        </div>
        <div class="indicador">
          <span class="indicador__rotulo">Realizado até {{ formatarData(dados.ate) }}</span>
          <strong class="indicador__valor codigo">{{ formatarMoeda(dados.totalRealizado) }}</strong>
          <span class="texto-secundario">{{ formatarPercentual(dados.percentualRealizado) }} da previsão atualizada</span>
          <ComposicaoRealizado :dados="dados" />
        </div>
        <div class="indicador">
          <span class="indicador__rotulo">{{ dados.totalDiferenca >= 0 ? 'Acima do previsto' : 'Falta arrecadar' }}</span>
          <strong class="indicador__valor codigo">{{ formatarMoeda(Math.abs(dados.totalDiferenca)) }}</strong>
          <q-linear-progress
            :value="Math.min(1, (dados.percentualRealizado ?? 0) / 100)"
            color="positive"
            track-color="grey-3"
            rounded
            size="8px"
            class="q-mt-xs"
            aria-hidden="true"
          />
        </div>
        <div class="indicador">
          <span class="indicador__rotulo">Transferências do Tesouro</span>
          <strong class="indicador__valor codigo">{{ formatarMoeda(dados.totalTransferencias) }}</strong>
          <span class="texto-secundario">não entram no realizado</span>
        </div>
      </div>

      <p v-if="dados.linhas.length === 0" class="vazio">
        Sem previsão nem arrecadação em {{ dados.exercicio }} para este filtro.
      </p>

      <q-table
        v-else
        class="tabela-grp"
        flat
        bordered
        dense
        :rows="dados.linhas"
        :columns="colunas"
        :row-key="(l: LinhaComparativo) => `${l.unidadeGestora.id}-${l.natureza.id}-${l.fonte.id}`"
        :pagination="{ rowsPerPage: 0 }"
        hide-bottom
      >
        <template #body="{ row: l }: { row: LinhaComparativo }">
          <q-tr>
            <q-td class="codigo" :title="l.unidadeGestora.descricao">{{ l.unidadeGestora.codigo }}</q-td>
            <q-td class="codigo" :title="l.natureza.descricao">{{ l.natureza.codigo }}</q-td>
            <q-td class="codigo" :title="l.fonte.descricao">{{ l.fonte.codigo }}</q-td>
            <q-td class="text-right codigo">{{ formatarMoeda(l.previstoInicial) }}</q-td>
            <q-td class="text-right codigo">{{ formatarMoeda(l.previstoAtualizado) }}</q-td>
            <q-td class="text-right codigo">{{ formatarMoeda(l.realizado) }}</q-td>
            <q-td class="text-right codigo" :class="{ 'texto-alerta': l.diferenca < 0 }">{{ formatarMoeda(l.diferenca) }}</q-td>
            <q-td class="text-right codigo">
              <span v-if="l.previstoAtualizado === 0 && l.realizado > 0" class="sem-previsao">sem previsão</span>
              <span v-else>{{ formatarPercentual(l.percentualRealizado) }}</span>
            </q-td>
          </q-tr>
        </template>
        <template #bottom-row>
          <q-tr class="linha-total">
            <q-td colspan="3"><strong>Total</strong></q-td>
            <q-td class="text-right codigo">{{ formatarMoeda(dados.totalPrevistoInicial) }}</q-td>
            <q-td class="text-right codigo">{{ formatarMoeda(dados.totalPrevistoAtualizado) }}</q-td>
            <q-td class="text-right codigo">{{ formatarMoeda(dados.totalRealizado) }}</q-td>
            <q-td class="text-right codigo">{{ formatarMoeda(dados.totalDiferenca) }}</q-td>
            <q-td class="text-right codigo">{{ formatarPercentual(dados.percentualRealizado) }}</q-td>
          </q-tr>
        </template>
      </q-table>
      <h2 class="titulo-secao">Mês a mês <span class="texto-secundario unidade">(valores em R$)</span></h2>
      <div class="rolagem">
        <table class="mensal tabela-grp">
          <thead>
            <tr>
              <th class="text-left">Mês</th>
              <th class="text-right">Previsto na LOA</th>
              <th class="text-right">Previsão atualizada</th>
              <th class="text-right">Realizado</th>
              <th class="text-right">Diferença</th>
              <th class="text-right">Previsto acumulado</th>
              <th class="text-right">Realizado acumulado</th>
              <th class="text-right">% acumulado</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="m in meses" :key="m.mes">
              <td class="text-no-wrap">
                {{ MESES[m.mes - 1] }}
                <q-icon v-if="m.fechado" name="sym_r_lock" size="xs" title="Mês fechado" aria-label="Mês fechado" />
              </td>
              <td class="text-right codigo">{{ numero(m.previstoInicial) }}</td>
              <td class="text-right codigo">{{ numero(m.previstoAtualizado) }}</td>
              <td class="text-right codigo">{{ numero(m.realizado) }}</td>
              <td class="text-right codigo" :class="{ 'texto-alerta': m.diferenca < 0 }">{{ numero(m.diferenca) }}</td>
              <td class="text-right codigo">{{ numero(m.previstoAcumulado) }}</td>
              <td class="text-right codigo">{{ numero(m.realizadoAcumulado) }}</td>
              <td class="text-right codigo">{{ formatarPercentual(m.percentualAcumulado) }}</td>
            </tr>
          </tbody>
        </table>
      </div>

      <p class="texto-secundario nota">
        A previsão atualizada considera só as revisões feitas até a data da posição. O realizado soma as receitas
        arrecadadas até essa data, menos os estornos, as restituições e as deduções feitos até ela. No mês a mês, cada
        lançamento conta no próprio mês de competência, e por isso um mês com mais devoluções do que receitas fica
        negativo. Diferença negativa = falta
        arrecadar.
      </p>
    </template>
  </section>
</template>

<style scoped>
.filtro { border: 1px solid var(--grp-borda); border-radius: 8px; }
.indicadores { display: grid; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); gap: 1rem; }
.indicador {
  display: flex;
  flex-direction: column;
  gap: 0.15rem;
  padding: 1rem;
  border: 1px solid var(--grp-borda);
  border-top: 3px solid var(--grp-interface);
  border-radius: 8px;
}
.indicador__rotulo { font-size: 0.8rem; color: var(--grp-texto-secundario); }
.indicador__valor { font-size: 1.35rem; color: var(--grp-texto); }
.linha-total td { border-top: 2px solid var(--grp-interface); font-weight: 700; }
.sem-previsao { color: var(--grp-texto-secundario); font-style: italic; font-family: inherit; }
.nota { font-size: 0.8rem; }
.titulo-secao { font-size: 1.1rem; margin: 1rem 0 0.5rem; }
.rolagem { overflow-x: auto; border: 1px solid var(--grp-borda); border-radius: 4px; }
.mensal { width: 100%; border-collapse: collapse; }
.mensal th, .mensal td { padding: 0.4rem 0.5rem; border-bottom: 1px solid var(--grp-borda); font-size: 0.85rem; white-space: nowrap; }
.unidade { font-size: 0.8rem; font-weight: 400; }
.vazio {
  border: 1px dashed var(--grp-interface);
  border-radius: 8px;
  padding: 2rem;
  text-align: center;
  color: var(--grp-texto-secundario);
}
</style>
