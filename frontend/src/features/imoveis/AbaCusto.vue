<script setup lang="ts">
import { computed } from 'vue'
import { formatarMoeda } from '../receita/formato'
import GraficoCusto from './GraficoCusto.vue'
import { type Grupo, GRUPOS, type Imovel, useCusto } from './imoveis'

/** Quanto custa a Unidade: últimos 12 meses, custo por m², histórico por ano e acumulado por item. */
const props = defineProps<{ imovel: Imovel }>()
const consulta = useCusto(() => props.imovel.id)
const custo = computed(() => consulta.data.value?.custo ?? null)
const grupos = Object.keys(GRUPOS) as Grupo[]
const detalhesPorGrupo = computed(() =>
  grupos
    .map((g) => ({ grupo: g, itens: (custo.value?.detalhes ?? []).filter((d) => d.grupo === g) }))
    .filter((x) => x.itens.length),
)
</script>

<template>
  <section class="q-gutter-y-lg">
    <p v-if="consulta.isPending.value" class="texto-secundario">Calculando…</p>
    <template v-else-if="custo">
      <div class="row q-col-gutter-md">
        <div class="col-12 col-sm-6 col-md-3">
          <div class="cartao">
            <p class="rotulo">Custo de manutenção em 12 meses</p>
            <p class="valor">{{ formatarMoeda(custo.custeio12Meses) }}</p>
            <p class="texto-secundario q-my-none">{{ custo.periodo12Meses }}</p>
          </div>
        </div>
        <div class="col-12 col-sm-6 col-md-3">
          <div class="cartao">
            <p class="rotulo">Média por mês</p>
            <p class="valor">{{ formatarMoeda(custo.mediaMensal) }}</p>
            <p class="texto-secundario q-my-none">locação, contratos e contas</p>
          </div>
        </div>
        <div class="col-12 col-sm-6 col-md-3">
          <div class="cartao">
            <p class="rotulo">Custo por m² construído (12 meses)</p>
            <p class="valor">{{ custo.custoM2Ano != null ? formatarMoeda(custo.custoM2Ano) : '—' }}</p>
            <p class="texto-secundario q-my-none">{{ custo.custoM2Ano != null ? 'por m² no período' : 'informe a área construída' }}</p>
          </div>
        </div>
        <div class="col-12 col-sm-6 col-md-3">
          <div class="cartao">
            <p class="rotulo">Investido na Unidade (total)</p>
            <p class="valor">{{ formatarMoeda(custo.totalInvestimento) }}</p>
            <p class="texto-secundario q-my-none">obras, implantação e adaptação</p>
          </div>
        </div>
      </div>

      <p v-if="!custo.anos.length" class="vazio">
        Ainda não há valores. O custo aparece quando houver pagamentos nos contratos ligados, faturas das contas, gastos ou pagamentos de obras.
      </p>
      <template v-else>
        <GraficoCusto :anos="custo.anos" />

        <section>
          <h2 class="titulo-secao">Histórico por ano</h2>
          <q-markup-table flat bordered dense class="tabela-grp">
            <thead>
              <tr>
                <th class="text-left">Ano</th>
                <th v-for="g in grupos" :key="g" class="text-right">{{ GRUPOS[g].rotulo }}</th>
                <th class="text-right">Manutenção</th>
                <th class="text-right">Investimento</th>
                <th class="text-right">Total</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="a in custo.anos" :key="a.ano">
                <td><strong>{{ a.ano }}</strong></td>
                <td v-for="g in grupos" :key="g" class="text-right codigo">{{ a.porGrupo[g] ? formatarMoeda(a.porGrupo[g]) : '—' }}</td>
                <td class="text-right codigo">{{ formatarMoeda(a.custeio) }}</td>
                <td class="text-right codigo">{{ formatarMoeda(a.investimento) }}</td>
                <td class="text-right codigo"><strong>{{ formatarMoeda(a.total) }}</strong></td>
              </tr>
            </tbody>
            <tfoot>
              <tr>
                <td colspan="6" class="text-right"><strong>Desde o início</strong></td>
                <td class="text-right codigo"><strong>{{ formatarMoeda(custo.totalCusteio) }}</strong></td>
                <td class="text-right codigo"><strong>{{ formatarMoeda(custo.totalInvestimento) }}</strong></td>
                <td class="text-right codigo"><strong>{{ formatarMoeda(custo.total) }}</strong></td>
              </tr>
            </tfoot>
          </q-markup-table>
        </section>

        <section>
          <h2 class="titulo-secao">De onde vem o custo (acumulado)</h2>
          <div class="row q-col-gutter-md">
            <div v-for="d in detalhesPorGrupo" :key="d.grupo" class="col-12 col-md-6 col-lg-4">
              <q-list bordered separator class="lista-detalhe">
                <q-item-label header class="cabecalho-grupo">
                  <span class="marcador" :style="{ background: GRUPOS[d.grupo].cor }" />{{ GRUPOS[d.grupo].rotulo }}
                </q-item-label>
                <q-item v-for="i in d.itens" :key="i.descricao" dense>
                  <q-item-section>{{ i.descricao }}</q-item-section>
                  <q-item-section side class="codigo">{{ formatarMoeda(i.valor) }}</q-item-section>
                </q-item>
              </q-list>
            </div>
          </div>
        </section>
      </template>
      <p class="texto-secundario">
        Manutenção = locação, outros contratos (na parte da Unidade) e contas de consumo. Investimento = obras e gastos de implantação e adaptação.
        Contratos e obras entram pelo que foi pago (data do pagamento); contas, pela competência da fatura.
      </p>
    </template>
  </section>
</template>

<style scoped>
.cartao { border: 1px solid var(--grp-interface); border-radius: 8px; padding: 1rem; height: 100%; }
.rotulo { margin: 0; color: var(--grp-texto-secundario); font-size: 0.85rem; }
.valor { margin: 0.25rem 0; font-size: 1.5rem; font-weight: 600; color: var(--grp-primario); font-variant-numeric: tabular-nums; }
.titulo-secao { font-size: 1.05rem; font-weight: 600; margin: 0 0 0.75rem; color: var(--grp-primario); }
.lista-detalhe { border-radius: 8px; }
.cabecalho-grupo { font-weight: 600; color: var(--grp-texto); display: flex; align-items: center; gap: 0.5rem; }
.marcador { width: 12px; height: 12px; border-radius: 3px; display: inline-block; }
.vazio { border: 1px dashed var(--grp-interface); border-radius: 8px; padding: 2rem; text-align: center; color: var(--grp-texto-secundario); }
</style>
