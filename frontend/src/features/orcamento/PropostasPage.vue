<script setup lang="ts">
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { computed, defineAsyncComponent, ref, watch } from 'vue'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { useAcesso } from '../inicio/usuario'
import { opcoes, useUnidadesGestoras } from '../receita/arrecadacao'
import { formatarMoeda } from '../receita/formato'
import DialogoProposta from './DialogoProposta.vue'
import { TIPOS_GRAFICO, type TipoGrafico } from './graficos'
import { SITUACOES_LOA, useLoas } from './orcamento'
import {
  AGRUPAMENTOS,
  type Agrupamento,
  agrupar,
  ETAPAS,
  formatarVariacao,
  type LinhaComparada,
  type LinhaProposta,
  useComparacaoPropostas,
  variacao,
} from './propostas'

// o ECharts só é baixado quando o usuário abre o gráfico
const GraficoComparacao = defineAsyncComponent(() => import('./GraficoComparacao.vue'))

const props = defineProps<{ exercicioInicial?: number }>()
const loas = useLoas()
const ano = new Date().getFullYear()
const exercicio = ref<number | null>(props.exercicioInicial ?? null)
const exercicios = computed(() => {
  const anos = new Set<number>([ano + 1, ano, ...(exercicio.value ? [exercicio.value] : []), ...(loas.data.value ?? []).map((l) => l.exercicio)])
  return [...anos].sort((a, b) => b - a)
})
// começa pela LOA mais recente (a do ano que vem, em dezembro); sem LOA, o ano que vem
watch(
  () => loas.data.value,
  (lista) => {
    if (exercicio.value === null && lista) exercicio.value = lista[0]?.exercicio ?? ano + 1
  },
  { immediate: true },
)

const comparacao = useComparacaoPropostas(exercicio)
const dados = computed(() => comparacao.data.value)

const podeAlterar = useAcesso('orcamento').editar

const unidades = useUnidadesGestoras()
const opcoesUg = computed(() => opcoes(unidades.data.value, (u) => u.nome))
const ugFiltro = ref<number | null>(null)
const linhas = computed(() =>
  (dados.value?.linhas ?? []).filter((l) => !ugFiltro.value || l.unidadeGestora.id === ugFiltro.value),
)
const total = (etapa: 'pos' | 'ploa' | 'loa') => linhas.value.reduce((s, l) => s + (l[etapa] ?? 0), 0)
const totais = computed(() => ({ pos: total('pos'), ploa: total('ploa'), loa: total('loa') }))

const aba = ref<'comparacao' | 'valores'>('comparacao')
const agrupamento = ref<Agrupamento>('GRUPO')
const visao = ref<'tabela' | 'grafico'>('tabela')
const tipoGrafico = ref<TipoGrafico>('colunas')
const agrupadas = computed(() => agrupar(linhas.value, agrupamento.value))
const nomeAgrupamento = computed(() => AGRUPAMENTOS.find((a) => a.value === agrupamento.value)?.label ?? '')
const ajudaGrafico = computed(() => TIPOS_GRAFICO.find((t) => t.value === tipoGrafico.value)?.ajuda ?? '')

const numero = new Intl.NumberFormat('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
const valor = (v: number | null) => (v === null ? '—' : numero.format(v))
const diferenca = (de: number, para: number) => {
  const d = para - de
  return d === 0 ? '0,00' : `${d > 0 ? '+' : '−'} ${numero.format(Math.abs(d))}`
}
const classeDiferenca = (de: number, para: number) => ({ 'texto-alerta': para < de, 'texto-verde': para > de })

const colunasComparacao = colunasOrdenaveis([
  { name: 'item', label: 'Item', field: 'codigo', align: 'left' as const },
  { name: 'pos', label: 'POS', field: 'pos', align: 'right' as const },
  { name: 'ploa', label: 'PLOA', field: 'ploa', align: 'right' as const },
  { name: 'loa', label: 'LOA', field: 'loa', align: 'right' as const },
  { name: 'governo', label: 'Governo (PLOA − POS)', field: (l: LinhaComparada) => l.ploa - l.pos, align: 'right' as const },
  { name: 'alesp', label: 'ALESP (LOA − PLOA)', field: (l: LinhaComparada) => l.loa - l.ploa, align: 'right' as const },
  { name: 'final', label: 'LOA x POS', field: (l: LinhaComparada) => variacao(l.pos, l.loa), align: 'right' as const },
])

const colunasValores = colunasOrdenaveis([
  { name: 'ug', label: 'UG', field: (l: LinhaProposta) => l.unidadeGestora.codigo, align: 'left' as const },
  { name: 'pt', label: 'Programa de trabalho', field: 'programaTrabalho', align: 'left' as const },
  { name: 'natureza', label: 'Natureza', field: (l: LinhaProposta) => l.natureza.codigo, align: 'left' as const },
  { name: 'fonte', label: 'Fonte', field: (l: LinhaProposta) => l.fonte.codigo, align: 'left' as const },
  { name: 'pos', label: 'POS', field: 'pos', align: 'right' as const },
  { name: 'ploa', label: 'PLOA', field: 'ploa', align: 'right' as const },
  { name: 'loa', label: 'LOA', field: 'loa', align: 'right' as const },
])

// ---------- Diálogo ----------
const dialogo = ref(false)
const linhaEditada = ref<LinhaProposta | null>(null)
const aviso = ref<string | null>(null)
function abrir(l: LinhaProposta | null) {
  if (!podeAlterar.value) return
  linhaEditada.value = l
  dialogo.value = true
}

// ---------- Planilha ----------
function baixarCsv() {
  const n = (v: number) => v.toFixed(2).replace('.', ',')
  const p = (v: number | null) => (v === null ? '' : v.toFixed(1).replace('.', ','))
  const cabecalho = ['Código', 'Descrição', 'POS', 'PLOA', 'LOA', 'PLOA - POS', '% PLOA x POS', 'LOA - PLOA', '% LOA x PLOA', '% LOA x POS']
  const corpo = agrupadas.value.map((l: LinhaComparada) => [
    l.codigo,
    l.descricao,
    n(l.pos),
    n(l.ploa),
    n(l.loa),
    n(l.ploa - l.pos),
    p(variacao(l.pos, l.ploa)),
    n(l.loa - l.ploa),
    p(variacao(l.ploa, l.loa)),
    p(variacao(l.pos, l.loa)),
  ])
  const csv = [cabecalho, ...corpo].map((c) => c.map((x) => `"${String(x).replace(/"/g, '""')}"`).join(';')).join('\r\n')
  const url = URL.createObjectURL(new Blob(['\ufeff' + csv], { type: 'text/csv;charset=utf-8' }))
  const a = document.createElement('a')
  a.href = url
  a.download = `pos-ploa-loa-${exercicio.value}-${agrupamento.value.toLowerCase()}.csv`
  a.click()
  URL.revokeObjectURL(url)
}
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between q-col-gutter-md">
      <div>
        <p class="sobretitulo">Orçamento · Lei Orçamentária</p>
        <h1 class="titulo-pagina">POS, PLOA e LOA</h1>
      </div>
      <div class="row q-gutter-sm items-center">
        <q-select v-model="exercicio" :options="exercicios" label="Exercício" outlined dense style="min-width: 140px" />
        <q-btn v-if="exercicio && dados?.temLoa" outline color="primary" icon="sym_r_gavel" :label="`LOA ${exercicio}`" :to="`/orcamento/loa/${exercicio}`" />
      </div>
    </header>

    <p class="texto-secundario q-mb-none">
      Compare o que a Defensoria propôs (<b>POS</b>, Proposta Orçamentária Setorial), o que o Governo enviou à ALESP
      (<b>PLOA</b>, Projeto da LOA) e o que foi aprovado (<b>LOA</b>, dotações da lei, sem créditos adicionais).
      Valores em R$.
    </p>

    <p v-if="comparacao.isPending.value && exercicio" class="texto-secundario">Carregando…</p>
    <p v-else-if="comparacao.error.value" class="texto-alerta">Não foi possível carregar: {{ comparacao.error.value.message }}</p>

    <template v-else-if="dados">
      <p v-if="!dados.temLoa" class="aviso">
        <q-icon name="sym_r_info" class="icone-interface" />Ainda não há LOA de {{ dados.exercicio }}. Você já pode lançar a POS e a PLOA; a coluna LOA
        é preenchida quando a lei for cadastrada em Orçamento &gt; LOA.
      </p>
      <p v-else-if="dados.situacaoLoa === 'EM_ELABORACAO'" class="aviso">
        <q-icon name="sym_r_info" class="icone-interface" />A LOA de {{ dados.exercicio }} está {{ SITUACOES_LOA.EM_ELABORACAO.toLowerCase() }}: os valores da
        coluna LOA ainda podem mudar.
      </p>

      <div class="row q-col-gutter-md">
        <div v-for="e in ETAPAS" :key="e.chave" class="col-12 col-md-4">
          <div class="total" :style="{ borderLeftColor: e.cor }">
            <p class="rotulo">{{ e.sigla }} · {{ e.nome }}</p>
            <p class="valor codigo">{{ formatarMoeda(totais[e.chave]) }}</p>
            <p v-if="e.chave === 'ploa'" class="nota">{{ formatarVariacao(variacao(totais.pos, totais.ploa)) }} em relação à POS</p>
            <p v-else-if="e.chave === 'loa'" class="nota">
              {{ formatarVariacao(variacao(totais.ploa, totais.loa)) }} em relação à PLOA ·
              {{ formatarVariacao(variacao(totais.pos, totais.loa)) }} em relação à POS
            </p>
            <p v-else class="nota">{{ dados.linhas.filter((l) => l.pos !== null).length }} dotações com POS</p>
          </div>
        </div>
      </div>

      <p v-if="aviso" role="status" class="aviso"><q-icon name="sym_r_check_circle" class="icone-interface" />{{ aviso }}</p>

      <q-tabs v-model="aba" align="left" no-caps active-color="primary" indicator-color="primary" class="abas">
        <q-tab name="comparacao" icon="sym_r_compare" label="Comparação" />
        <q-tab name="valores" icon="sym_r_edit_note" label="Valores por dotação" />
      </q-tabs>

      <q-tab-panels v-model="aba" animated class="bg-transparent">
        <!-- Comparação: tabela ou gráfico -->
        <q-tab-panel name="comparacao" class="q-px-none q-gutter-y-md">
          <div class="row q-col-gutter-md items-center">
            <q-select
              v-model="agrupamento"
              class="col-12 col-md-3"
              :options="AGRUPAMENTOS"
              label="Comparar por"
              emit-value
              map-options
              outlined
              dense
            />
            <SelectPesquisavel v-model="ugFiltro" class="col-12 col-md-4" rotulo="Unidade Gestora (todas)" :opcoes="opcoesUg" />
            <div class="col-12 col-md row justify-end q-gutter-sm items-center">
              <q-btn-toggle
                v-model="visao"
                no-caps
                unelevated
                toggle-color="primary"
                color="white"
                text-color="primary"
                class="alternador"
                aria-label="Ver como"
                :options="[
                  { value: 'tabela', label: 'Tabela', icon: 'sym_r_table' },
                  { value: 'grafico', label: 'Gráfico', icon: 'sym_r_bar_chart' },
                ]"
              />
              <q-btn flat color="primary" icon="sym_r_download" label="Planilha (CSV)" no-caps :disable="!agrupadas.length" @click="baixarCsv" />
            </div>
          </div>

          <p v-if="!agrupadas.length" class="vazio">
            Nada para comparar em {{ exercicio }}. Lance a POS e a PLOA na aba "Valores por dotação"
            <template v-if="!dados.temLoa"> e cadastre a LOA</template>.
          </p>

          <template v-else-if="visao === 'grafico'">
            <div class="tipos-grafico" role="radiogroup" aria-label="Tipo de gráfico">
              <q-btn
                v-for="t in TIPOS_GRAFICO"
                :key="t.value"
                role="radio"
                :aria-checked="tipoGrafico === t.value"
                :outline="tipoGrafico !== t.value"
                :unelevated="tipoGrafico === t.value"
                color="primary"
                no-caps
                dense
                class="q-px-sm"
                :icon="t.icone"
                :label="t.label"
                @click="tipoGrafico = t.value"
              />
            </div>
            <p class="texto-secundario q-my-none">{{ ajudaGrafico }} Por {{ nomeAgrupamento.toLowerCase() }}. Passe o mouse para ver os valores.</p>
            <GraficoComparacao :tipo="tipoGrafico" :linhas="agrupadas" :titulo="`POS, PLOA e LOA ${exercicio} por ${nomeAgrupamento}`" />
          </template>

          <q-table
            v-else
            class="tabela-grp tabela-comparacao"
            flat
            bordered
            dense
            :rows="agrupadas"
            :columns="colunasComparacao"
            row-key="chave"
            :pagination="{ rowsPerPage: 0 }"
            hide-bottom
          >
            <template #header-cell-item="p">
              <q-th :props="p">{{ nomeAgrupamento }}</q-th>
            </template>
            <template #body="{ row: l }: { row: LinhaComparada }">
              <q-tr>
                <q-td :title="l.descricao">
                  <span class="codigo">{{ l.codigo }}</span>
                  <div v-if="l.descricao !== l.codigo" class="detalhe">{{ l.descricao }}</div>
                </q-td>
                <q-td class="text-right codigo">{{ valor(l.pos) }}</q-td>
                <q-td class="text-right codigo">{{ valor(l.ploa) }}</q-td>
                <q-td class="text-right codigo text-weight-bold">{{ valor(l.loa) }}</q-td>
                <q-td class="text-right codigo">
                  <span :class="classeDiferenca(l.pos, l.ploa)">{{ diferenca(l.pos, l.ploa) }}</span>
                  <div class="detalhe">{{ formatarVariacao(variacao(l.pos, l.ploa)) }}</div>
                </q-td>
                <q-td class="text-right codigo">
                  <span :class="classeDiferenca(l.ploa, l.loa)">{{ diferenca(l.ploa, l.loa) }}</span>
                  <div class="detalhe">{{ formatarVariacao(variacao(l.ploa, l.loa)) }}</div>
                </q-td>
                <q-td class="text-right codigo" :class="classeDiferenca(l.pos, l.loa)">{{ formatarVariacao(variacao(l.pos, l.loa)) }}</q-td>
              </q-tr>
            </template>
            <template #bottom-row>
              <q-tr class="linha-total">
                <q-td>Total</q-td>
                <q-td class="text-right codigo">{{ valor(totais.pos) }}</q-td>
                <q-td class="text-right codigo">{{ valor(totais.ploa) }}</q-td>
                <q-td class="text-right codigo">{{ valor(totais.loa) }}</q-td>
                <q-td class="text-right codigo">
                  {{ diferenca(totais.pos, totais.ploa) }}
                  <div class="detalhe">{{ formatarVariacao(variacao(totais.pos, totais.ploa)) }}</div>
                </q-td>
                <q-td class="text-right codigo">
                  {{ diferenca(totais.ploa, totais.loa) }}
                  <div class="detalhe">{{ formatarVariacao(variacao(totais.ploa, totais.loa)) }}</div>
                </q-td>
                <q-td class="text-right codigo">{{ formatarVariacao(variacao(totais.pos, totais.loa)) }}</q-td>
              </q-tr>
            </template>
          </q-table>
        </q-tab-panel>

        <!-- Valores por dotação: onde se lançam a POS e a PLOA -->
        <q-tab-panel name="valores" class="q-px-none q-gutter-y-md">
          <div class="row items-center justify-between q-col-gutter-md">
            <SelectPesquisavel v-model="ugFiltro" class="col-12 col-md-6" rotulo="Filtrar por Unidade Gestora" :opcoes="opcoesUg" />
            <div v-if="podeAlterar" class="col-auto">
              <q-btn unelevated color="primary" icon="sym_r_add" label="Adicionar dotação" @click="abrir(null)" />
            </div>
          </div>
          <p class="texto-secundario q-my-none">
            As dotações da LOA já aparecem aqui. <template v-if="podeAlterar">Clique numa linha para informar a POS e a PLOA.</template>
            Use "Adicionar dotação" para o que foi proposto e não entrou na LOA. "—" = não informado.
          </p>
          <p v-if="!linhas.length" class="vazio">Nenhuma dotação em {{ exercicio }}.</p>
          <q-table
            v-else
            class="tabela-grp"
            flat
            bordered
            dense
            :rows="linhas"
            :columns="colunasValores"
            :row-key="(l: LinhaProposta) => `${l.unidadeGestora.id}-${l.programaTrabalho}-${l.natureza.id}-${l.fonte.id}`"
            :pagination="{ rowsPerPage: 0 }"
            hide-bottom
          >
            <template #body="{ row: l }: { row: LinhaProposta }">
              <q-tr :class="{ 'cursor-pointer': podeAlterar }" :tabindex="podeAlterar ? 0 : -1" @click="abrir(l)" @keyup.enter="abrir(l)">
                <q-td class="codigo" :title="l.unidadeGestora.descricao">{{ l.unidadeGestora.codigo }}</q-td>
                <q-td :title="l.acao.descricao">
                  <span class="codigo">{{ l.programaTrabalho }}</span>
                  <div class="detalhe">{{ l.acao.descricao }}</div>
                </q-td>
                <q-td :title="l.natureza.descricao">
                  <span class="codigo">{{ l.natureza.codigo }}</span>
                  <div class="detalhe">{{ l.natureza.descricao }}</div>
                </q-td>
                <q-td class="codigo" :title="l.fonte.descricao">{{ l.fonte.codigo }}</q-td>
                <q-td class="text-right codigo">{{ valor(l.pos) }}</q-td>
                <q-td class="text-right codigo">{{ valor(l.ploa) }}</q-td>
                <q-td class="text-right codigo text-weight-bold">{{ valor(l.loa) }}</q-td>
              </q-tr>
            </template>
            <template #bottom-row>
              <q-tr class="linha-total">
                <q-td colspan="4">Total ({{ linhas.length }} dotações)</q-td>
                <q-td class="text-right codigo">{{ valor(totais.pos) }}</q-td>
                <q-td class="text-right codigo">{{ valor(totais.ploa) }}</q-td>
                <q-td class="text-right codigo">{{ valor(totais.loa) }}</q-td>
              </q-tr>
            </template>
          </q-table>
        </q-tab-panel>
      </q-tab-panels>
    </template>

    <DialogoProposta v-if="exercicio" v-model="dialogo" :exercicio="exercicio" :linha="linhaEditada" @salvo="aviso = $event" />
  </section>
</template>

<style scoped>
.total {
  border: 1px solid var(--grp-borda);
  border-left: 4px solid var(--grp-interface);
  border-radius: 8px;
  padding: 0.75rem 1rem;
  background: var(--grp-fundo);
  height: 100%;
}
.total .rotulo { font-size: 0.8rem; color: var(--grp-texto-secundario); margin: 0; }
.total .valor { font-size: 1.3rem; font-weight: 700; margin: 0; color: var(--grp-primario); }
.total .nota { font-size: 0.78rem; color: var(--grp-texto-secundario); margin: 0; }
.tipos-grafico { display: flex; flex-wrap: wrap; gap: 0.5rem; }
.alternador { border: 1px solid var(--grp-primario); }
.detalhe {
  font-family: inherit;
  font-size: 0.75rem;
  color: var(--grp-texto-secundario);
  max-width: 260px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.text-right .detalhe { margin-left: auto; }
.texto-verde { color: var(--grp-texto-verde); }
.linha-total td { font-weight: 700; border-top: 2px solid var(--grp-interface); background: var(--grp-fundo-creme); }
.vazio {
  border: 1px dashed var(--grp-interface);
  border-radius: 8px;
  padding: 2rem;
  text-align: center;
  color: var(--grp-texto-secundario);
}
</style>
