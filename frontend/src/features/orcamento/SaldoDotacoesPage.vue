<script setup lang="ts">
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { computed, reactive, ref } from 'vue'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { opcoes, useFontes, useUnidadesGestoras } from '../receita/arrecadacao'
import { formatarMoeda } from '../receita/formato'
import DialogoDetalheDotacao from './DialogoDetalheDotacao.vue'
import { type SaldoDotacao, useSaldos } from './execucao'
import { useClassificacoesDespesa } from './orcamento'
import SeletorExercicio from './SeletorExercicio.vue'

const exercicio = ref<number | null>(null)
const filtro = reactive({ unidadeGestoraId: null as number | null, naturezaId: null as number | null, fonteId: null as number | null })
const saldos = useSaldos(exercicio, () => ({ ...filtro }))
const seletor = ref<InstanceType<typeof SeletorExercicio> | null>(null)

const unidades = useUnidadesGestoras()
const naturezas = useClassificacoesDespesa('NATUREZA')
const fontes = useFontes()
const opcoesUg = computed(() => opcoes(unidades.data.value, (u) => u.nome))
const opcoesNatureza = computed(() => opcoes(naturezas.data.value, (n) => n.descricao))
const opcoesFonte = computed(() => opcoes(fontes.data.value, (f) => f.descricao))

const detalhe = ref<number | null>(null)
const aberto = computed({
  get: () => detalhe.value !== null,
  set: (v) => {
    if (!v) detalhe.value = null
  },
})

/** Valor na tabela, sem "R$" (o cabeçalho já diz que é em reais) para caber na tela. */
const numero = new Intl.NumberFormat('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
const valor = (v: number) => numero.format(v)

/** Créditos menos reduções, com sinal ("+ R$ 50.000,00"); traço quando não houve alteração. */
function liquidoAlteracoes(v: { suplementado: number; reduzido: number }) {
  const l = v.suplementado - v.reduzido
  if (!v.suplementado && !v.reduzido) return '—'
  return `${l < 0 ? '−' : '+'} ${valor(Math.abs(l))}`
}

const totais = computed(() => saldos.data.value?.totais)
const percentual = (parte: number, todo: number) =>
  todo > 0 ? `${((parte / todo) * 100).toLocaleString('pt-BR', { maximumFractionDigits: 1 })}%` : '—'

const colunas = colunasOrdenaveis([
  { name: 'pt', label: 'Programa de trabalho · UG · fonte', field: (s: SaldoDotacao) => s.dotacao.programaTrabalho, align: 'left' as const },
  { name: 'natureza', label: 'Natureza', field: (s: SaldoDotacao) => s.dotacao.natureza.codigo, align: 'left' as const },
  { name: 'inicial', label: 'Inicial (LOA)', field: (s: SaldoDotacao) => s.valores.inicial, align: 'right' as const },
  { name: 'alteracoes', label: 'Créditos − reduções', field: (s: SaldoDotacao) => s.valores.suplementado - s.valores.reduzido, align: 'right' as const },
  { name: 'atualizada', label: 'Dotação atualizada', field: (s: SaldoDotacao) => s.valores.atualizada, align: 'right' as const },
  { name: 'empenhado', label: 'Empenhado', field: (s: SaldoDotacao) => s.valores.empenhado, align: 'right' as const },
  { name: 'liquidado', label: 'Liquidado', field: (s: SaldoDotacao) => s.valores.liquidado, align: 'right' as const },
  { name: 'pago', label: 'Pago', field: (s: SaldoDotacao) => s.valores.pago, align: 'right' as const },
  { name: 'disponivel', label: 'Saldo disponível', field: (s: SaldoDotacao) => s.valores.disponivel, align: 'right' as const },
])
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between q-col-gutter-md">
      <div>
        <p class="sobretitulo">Orçamento · Execução orçamentária</p>
        <h1 class="titulo-pagina">Saldo das dotações</h1>
      </div>
      <div class="row q-gutter-sm items-center">
        <SeletorExercicio ref="seletor" v-model="exercicio" />
        <q-btn outline color="primary" icon="sym_r_swap_horiz" label="Alterações orçamentárias" to="/orcamento/alteracoes" />
      </div>
    </header>

    <p class="texto-secundario q-mb-none">
      Valores em R$. Dotação atualizada = valor da LOA + créditos adicionais − reduções (só alterações efetivadas). Saldo disponível =
      dotação atualizada − empenhado nos Contratos, ARP e Despesas sem contrato. Clique numa linha para ver os
      créditos e os empenhos.
    </p>

    <p v-if="seletor?.vazio" class="vazio">
      Nenhuma LOA publicada. A execução orçamentária começa depois de publicar a LOA em
      <router-link to="/orcamento/loa">Orçamento &gt; LOA</router-link>.
    </p>

    <template v-else-if="exercicio">
      <div class="row q-col-gutter-md">
        <SelectPesquisavel v-model="filtro.unidadeGestoraId" class="col-12 col-md-4" rotulo="Unidade Gestora" :opcoes="opcoesUg" />
        <SelectPesquisavel v-model="filtro.naturezaId" class="col-12 col-md-4" rotulo="Natureza da despesa" :opcoes="opcoesNatureza" />
        <SelectPesquisavel v-model="filtro.fonteId" class="col-12 col-md-4" rotulo="Fonte de recurso" :opcoes="opcoesFonte" />
      </div>

      <div v-if="totais" class="row q-col-gutter-md">
        <div class="col-6 col-md">
          <div class="total">
            <p class="rotulo">Dotação atualizada</p>
            <p class="valor codigo">{{ formatarMoeda(totais.atualizada) }}</p>
            <p class="nota">LOA {{ formatarMoeda(totais.inicial) }}</p>
          </div>
        </div>
        <div class="col-6 col-md">
          <div class="total">
            <p class="rotulo">Empenhado</p>
            <p class="valor codigo">{{ formatarMoeda(totais.empenhado) }}</p>
            <p class="nota">{{ percentual(totais.empenhado, totais.atualizada) }} da dotação</p>
          </div>
        </div>
        <div class="col-6 col-md">
          <div class="total">
            <p class="rotulo">Liquidado</p>
            <p class="valor codigo">{{ formatarMoeda(totais.liquidado) }}</p>
            <p class="nota">{{ percentual(totais.liquidado, totais.empenhado) }} do empenhado</p>
          </div>
        </div>
        <div class="col-6 col-md">
          <div class="total">
            <p class="rotulo">Pago</p>
            <p class="valor codigo">{{ formatarMoeda(totais.pago) }}</p>
            <p class="nota">{{ percentual(totais.pago, totais.liquidado) }} do liquidado</p>
          </div>
        </div>
        <div class="col-12 col-md">
          <div class="total total--destaque">
            <p class="rotulo">Saldo disponível</p>
            <p class="valor codigo">{{ formatarMoeda(totais.disponivel) }}</p>
            <p class="nota">para novos empenhos</p>
          </div>
        </div>
      </div>

      <p v-if="saldos.isPending.value" class="texto-secundario">Carregando…</p>
      <p v-else-if="saldos.error.value" class="texto-alerta">Não foi possível carregar: {{ saldos.error.value.message }}</p>
      <template v-else-if="saldos.data.value">
        <p v-if="saldos.data.value.itens.length === 0" class="vazio">Nenhuma dotação com esses filtros.</p>
        <q-table
          v-else
          class="tabela-grp tabela-saldos"
          flat
          bordered
          dense
          :rows="saldos.data.value.itens"
          :columns="colunas"
          :row-key="(s: SaldoDotacao) => String(s.dotacao.id)"
          :pagination="{ rowsPerPage: 0 }"
          hide-bottom
        >
          <template #body="{ row: s }: { row: SaldoDotacao }">
            <q-tr class="cursor-pointer" tabindex="0" @click="detalhe = s.dotacao.id" @keyup.enter="detalhe = s.dotacao.id">
              <q-td :title="`${s.dotacao.acao.descricao} · ${s.dotacao.unidadeGestora.descricao} · ${s.dotacao.fonte.descricao}`">
                <span class="codigo">{{ s.dotacao.programaTrabalho }}</span>
                <div class="detalhe codigo">UG {{ s.dotacao.unidadeGestora.codigo }} · fonte {{ s.dotacao.fonte.codigo }}</div>
                <div v-if="s.dotacao.criadaPorAlteracao" class="detalhe texto-verde">
                  <q-icon name="sym_r_add_circle" /> criada pela alteração nº {{ s.dotacao.criadaPorAlteracao }}
                </div>
              </q-td>
              <q-td :title="s.dotacao.natureza.descricao">
                <span class="codigo">{{ s.dotacao.natureza.codigo }}</span>
                <div class="detalhe">{{ s.dotacao.natureza.descricao }}</div>
              </q-td>
              <q-td class="text-right codigo">{{ valor(s.valores.inicial) }}</q-td>
              <q-td class="text-right codigo">{{ liquidoAlteracoes(s.valores) }}</q-td>
              <q-td class="text-right codigo text-weight-bold">{{ valor(s.valores.atualizada) }}</q-td>
              <q-td class="text-right codigo">{{ valor(s.valores.empenhado) }}</q-td>
              <q-td class="text-right codigo">{{ valor(s.valores.liquidado) }}</q-td>
              <q-td class="text-right codigo">{{ valor(s.valores.pago) }}</q-td>
              <q-td class="text-right codigo text-weight-bold" :class="{ 'texto-alerta': s.valores.disponivel <= 0 }">
                {{ valor(s.valores.disponivel) }}
              </q-td>
            </q-tr>
          </template>
          <template v-if="totais" #bottom-row>
            <q-tr class="linha-total">
              <q-td colspan="2">Total ({{ saldos.data.value.itens.length }} dotações)</q-td>
              <q-td class="text-right codigo">{{ valor(totais.inicial) }}</q-td>
              <q-td class="text-right codigo">{{ liquidoAlteracoes(totais) }}</q-td>
              <q-td class="text-right codigo">{{ valor(totais.atualizada) }}</q-td>
              <q-td class="text-right codigo">{{ valor(totais.empenhado) }}</q-td>
              <q-td class="text-right codigo">{{ valor(totais.liquidado) }}</q-td>
              <q-td class="text-right codigo">{{ valor(totais.pago) }}</q-td>
              <q-td class="text-right codigo">{{ valor(totais.disponivel) }}</q-td>
            </q-tr>
          </template>
        </q-table>
      </template>
    </template>

    <DialogoDetalheDotacao v-model="aberto" :dotacao-id="detalhe" />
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
.total--destaque { border-left-color: var(--grp-primario); background: var(--grp-fundo-creme); }
.total .rotulo { font-size: 0.8rem; color: var(--grp-texto-secundario); margin: 0; }
.total .valor { font-size: 1.2rem; font-weight: 700; margin: 0; color: var(--grp-primario); }
.total .nota { font-size: 0.78rem; color: var(--grp-texto-secundario); margin: 0; }
.detalhe {
  font-family: inherit;
  font-size: 0.75rem;
  color: var(--grp-texto-secundario);
  max-width: 170px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.detalhe.codigo { max-width: none; }
.tabela-saldos :deep(td),
.tabela-saldos :deep(th) { font-size: 0.8rem; padding-left: 8px; padding-right: 8px; }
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
