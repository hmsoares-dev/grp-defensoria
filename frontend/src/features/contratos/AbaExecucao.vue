<script setup lang="ts">
import { computed, ref } from 'vue'
import { formatarMoeda } from '../receita/formato'
import type { Contrato } from './contratos'
import { type OrigemExecucao, origemDoContrato, useExecucao } from './execucao'
import ExecEmpenhos from './ExecEmpenhos.vue'
import ExecNotas from './ExecNotas.vue'
import ExecPagamentos from './ExecPagamentos.vue'
import ExecProgramacoes from './ExecProgramacoes.vue'

/** Aba "Execução financeira": empenho, ateste, nota de lançamento, programação de desembolso e pagamento. */
const props = defineProps<{ contrato?: Contrato; origem?: OrigemExecucao }>()
const origem = computed(() => props.origem ?? origemDoContrato(props.contrato!))
const consulta = useExecucao(() => origem.value.base)
const execucao = computed(() => consulta.data.value ?? null)
const aba = ref<'empenhos' | 'notas' | 'programacoes' | 'pagamentos'>('empenhos')

const pct = (v: number, base: number | null) =>
  base ? `${((v * 100) / base).toLocaleString('pt-BR', { maximumFractionDigits: 1 })}%` : ''
</script>

<template>
  <div class="q-gutter-y-md">
    <p class="texto-secundario q-mb-none">
      Ordem da despesa: empenho, ateste da fatura, liquidação (nota de lançamento), programação de desembolso e pagamento, com a
      retenção de impostos quando houver. O ateste fica na aba Ateste de faturas.
    </p>
    <p v-if="consulta.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="consulta.error.value" class="texto-alerta">Não foi possível carregar: {{ consulta.error.value.message }}</p>
    <template v-else-if="execucao">
      <dl class="resumo" aria-label="Resumo da execução">
        <div v-if="execucao.resumo.valorAtual != null"><dt>Valor atualizado</dt><dd>{{ formatarMoeda(execucao.resumo.valorAtual) }}</dd></div>
        <div>
          <dt>Empenhado</dt>
          <dd>{{ formatarMoeda(execucao.resumo.empenhado) }} <span class="texto-secundario">{{ pct(execucao.resumo.empenhado, execucao.resumo.valorAtual) }}</span></dd>
        </div>
        <div><dt>Liquidado</dt><dd>{{ formatarMoeda(execucao.resumo.liquidado) }}</dd></div>
        <div>
          <dt>Pago</dt>
          <dd>{{ formatarMoeda(execucao.resumo.pago) }} <span class="texto-secundario">{{ pct(execucao.resumo.pago, execucao.resumo.valorAtual) }}</span></dd>
        </div>
        <div v-if="execucao.resumo.retido"><dt>Impostos retidos</dt><dd>{{ formatarMoeda(execucao.resumo.retido) }}</dd></div>
        <div v-if="execucao.resumo.saldoAEmpenhar != null" class="destaque"><dt>Saldo a empenhar</dt><dd>{{ formatarMoeda(execucao.resumo.saldoAEmpenhar) }}</dd></div>
        <div v-else class="destaque"><dt>Empenhado a liquidar</dt><dd>{{ formatarMoeda(execucao.resumo.aLiquidar) }}</dd></div>
        <div class="destaque"><dt>Liquidado a pagar</dt><dd>{{ formatarMoeda(execucao.resumo.aPagar) }}</dd></div>
      </dl>

      <q-tabs v-model="aba" align="left" no-caps dense active-color="primary" indicator-color="primary" class="sub-abas">
        <q-tab name="empenhos" :label="`Empenhos (${execucao.empenhos.length})`" />
        <q-tab name="notas" :label="`Notas de lançamento (${execucao.notas.length})`" />
        <q-tab name="programacoes" :label="`Programações de desembolso (${execucao.programacoes.length})`" />
        <q-tab name="pagamentos" :label="`Pagamentos (${execucao.pagamentos.length})`" />
      </q-tabs>
      <q-tab-panels v-model="aba" keep-alive>
        <q-tab-panel name="empenhos" class="q-px-none">
          <ExecEmpenhos :origem="origem" :execucao="execucao" />
        </q-tab-panel>
        <q-tab-panel name="notas" class="q-px-none">
          <ExecNotas :origem="origem" :execucao="execucao" />
        </q-tab-panel>
        <q-tab-panel name="programacoes" class="q-px-none">
          <ExecProgramacoes :origem="origem" :execucao="execucao" />
        </q-tab-panel>
        <q-tab-panel name="pagamentos" class="q-px-none">
          <ExecPagamentos :origem="origem" :execucao="execucao" />
        </q-tab-panel>
      </q-tab-panels>
    </template>
  </div>
</template>

<style scoped>
.resumo {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem 2rem;
  margin: 0;
  padding: 0.75rem 1rem;
  border: 1px solid var(--grp-interface);
  border-radius: 8px;
}
.resumo dt { font-size: 0.8rem; color: var(--grp-texto-secundario); }
.resumo dd { margin: 0; font-weight: 600; }
.resumo .destaque dd { color: var(--grp-primario); }
.sub-abas { border-bottom: 1px solid var(--grp-borda); }
</style>
