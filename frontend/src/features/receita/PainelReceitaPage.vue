<script setup lang="ts">
import { computed, defineAsyncComponent, ref } from 'vue'
import { criarOrdenacao, ordenarLista } from '../../componentes/ordenacao'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import CartaoUltimasReceitas from '../inicio/cartoes/CartaoUltimasReceitas.vue'
import ComposicaoRealizado from '../previsao/ComposicaoRealizado.vue'
import { exercicios, formatarPercentual, useComparativo, useComparativoMensal } from '../previsao/previsao'
import { opcoes, useUnidadesGestoras } from './arrecadacao'
import { formatarData, formatarMoeda, hojeIso, MESES } from './formato'

/** Painel da receita: quanto se previa, quanto entrou, por fonte e mês a mês, e os meses ainda por fechar. */
const GraficoReceitaMensal = defineAsyncComponent(() => import('./GraficoReceitaMensal.vue'))

const [anoAtual, mesHoje] = hojeIso().split('-').map(Number)
const exercicio = ref(anoAtual)
const unidadeGestoraId = ref<number | null>(null)
const filtro = computed(() => ({ exercicio: exercicio.value, unidadeGestoraId: unidadeGestoraId.value }))

const unidades = useUnidadesGestoras()
const opcoesUg = computed(() => opcoes(unidades.data.value, (u) => u.nome))
const comparativo = useComparativo(filtro)
const mensal = useComparativoMensal(filtro)
const dados = computed(() => comparativo.data.value)
const meses = computed(() => mensal.data.value?.meses ?? [])
const semDados = computed(() => !!dados.value && dados.value.linhas.length === 0 && !dados.value.totalTransferencias)

/** Último mês que já começou no exercício escolhido: 12 nos anos passados, 0 num ano que ainda não chegou. */
const mesAtual = computed(() => (exercicio.value < anoAtual ? 12 : exercicio.value > anoAtual ? 0 : mesHoje))
const ateOMes = computed(() => meses.value.find((m) => m.mes === mesAtual.value) ?? null)
const diferencaAteOMes = computed(() => (ateOMes.value ? ateOMes.value.realizadoAcumulado - ateOMes.value.previstoAcumulado : 0))
/** Meses que já terminaram e continuam abertos para lançamento. */
const porFechar = computed(() => {
  const terminados = exercicio.value < anoAtual ? 12 : mesAtual.value - 1
  return meses.value.filter((m) => m.mes <= terminados && !m.fechado).map((m) => MESES[m.mes - 1])
})

interface LinhaFonte {
  id: number
  codigo: string
  descricao: string
  previsto: number
  arrecadado: number
  percentual: number | null
}
const porFonte = computed<LinhaFonte[]>(() => {
  const m = new Map<number, LinhaFonte>()
  for (const l of dados.value?.linhas ?? []) {
    const f = m.get(l.fonte.id) ?? { ...l.fonte, previsto: 0, arrecadado: 0, percentual: null }
    f.previsto += l.previstoAtualizado
    f.arrecadado += l.realizado
    m.set(l.fonte.id, f)
  }
  return [...m.values()]
    .map((f) => ({ ...f, percentual: f.previsto ? (f.arrecadado / f.previsto) * 100 : null }))
    .sort((a, b) => b.previsto - a.previsto || b.arrecadado - a.arrecadado)
})
const ordenacao = criarOrdenacao()
const fontes = computed(() =>
  ordenarLista(porFonte.value, ordenacao, {
    fonte: (f) => f.codigo,
    previsto: (f) => f.previsto,
    arrecadado: (f) => f.arrecadado,
    percentual: (f) => f.percentual,
  }),
)
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between q-col-gutter-sm">
      <div class="col-12 col-md">
        <p class="sobretitulo">Receita</p>
        <h1 class="titulo-pagina">Painel da receita</h1>
        <p class="texto-secundario q-my-none">Quanto se previa, quanto entrou e o que falta fechar.</p>
      </div>
      <q-select v-model="exercicio" class="col-4 col-md-2" :options="exercicios()" label="Exercício" outlined dense />
      <SelectPesquisavel v-model="unidadeGestoraId" class="col-8 col-md-4" rotulo="Unidade Gestora" :opcoes="opcoesUg" />
    </header>

    <p v-if="comparativo.isPending.value || mensal.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="comparativo.error.value || mensal.error.value" class="texto-alerta" role="alert">
      Não foi possível carregar o painel: {{ (comparativo.error.value ?? mensal.error.value)?.message }}
    </p>

    <template v-else-if="dados">
      <p v-if="semDados" class="vazio">
        Sem previsão nem receita lançada em {{ exercicio }}. Cadastre a
        <router-link to="/previsoes">previsão do exercício</router-link> ou uma
        <router-link to="/receitas">receita arrecadada</router-link>.
      </p>
      <template v-else>
        <div class="indicadores">
          <div class="indicador">
            <span class="indicador__rotulo">Previsão para {{ exercicio }}</span>
            <strong class="indicador__valor codigo">{{ formatarMoeda(dados.totalPrevistoAtualizado) }}</strong>
            <span class="texto-secundario">na LOA: {{ formatarMoeda(dados.totalPrevistoInicial) }}</span>
          </div>
          <div class="indicador">
            <span class="indicador__rotulo">Arrecadado até {{ formatarData(dados.ate) }}</span>
            <strong class="indicador__valor codigo">{{ formatarMoeda(dados.totalRealizado) }}</strong>
            <span class="texto-secundario">
              {{ dados.percentualRealizado === null ? 'sem previsão no exercício' : `${formatarPercentual(dados.percentualRealizado)} da previsão do ano` }}
            </span>
            <ComposicaoRealizado :dados="dados" />
          </div>
          <div v-if="ateOMes" class="indicador">
            <span class="indicador__rotulo">Previsto até {{ MESES[ateOMes.mes - 1].toLowerCase() }}</span>
            <strong class="indicador__valor codigo">{{ formatarMoeda(ateOMes.previstoAcumulado) }}</strong>
            <span :class="diferencaAteOMes < 0 ? 'texto-alerta' : 'texto-verde'">
              {{ diferencaAteOMes === 0 ? 'arrecadação igual ao previsto' : `${formatarMoeda(Math.abs(diferencaAteOMes))} ${diferencaAteOMes < 0 ? 'abaixo' : 'acima'} do previsto` }}
            </span>
          </div>
          <div v-if="dados.totalTransferencias" class="indicador">
            <span class="indicador__rotulo">Transferências do Tesouro</span>
            <strong class="indicador__valor codigo">{{ formatarMoeda(dados.totalTransferencias) }}</strong>
            <span class="texto-secundario">à parte, não somam no arrecadado</span>
          </div>
          <div class="indicador">
            <span class="indicador__rotulo">Meses por fechar</span>
            <strong class="indicador__valor">{{ porFechar.length }}</strong>
            <span class="texto-secundario">
              {{ porFechar.length ? porFechar.join(', ') : 'nenhum mês encerrado ficou aberto' }}
            </span>
          </div>
        </div>

        <div class="row q-col-gutter-md blocos">
          <div class="col-12 col-md-8">
            <div class="bloco">
              <div class="row items-center justify-between">
                <h2 class="titulo-bloco">Mês a mês</h2>
                <router-link to="/previsoes/comparativo">Ver Previsto x realizado</router-link>
              </div>
              <GraficoReceitaMensal :meses="meses" :mes-atual="mesAtual" />
            </div>
          </div>
          <div class="col-12 col-md-4">
            <div class="bloco">
              <div class="row items-center justify-between">
                <h2 class="titulo-bloco">Últimas receitas lançadas</h2>
                <router-link to="/receitas">Ver todas</router-link>
              </div>
              <CartaoUltimasReceitas :unidade-gestora-id="unidadeGestoraId" />
            </div>
          </div>
        </div>

        <div class="bloco">
          <h2 class="titulo-bloco">Por fonte de recurso</h2>
          <q-markup-table flat bordered dense class="tabela-grp">
            <thead>
              <tr>
                <ThOrdenavel :ordenacao="ordenacao" chave="fonte">Fonte</ThOrdenavel>
                <ThOrdenavel :ordenacao="ordenacao" chave="previsto" alinhar="right">Previsão atualizada</ThOrdenavel>
                <ThOrdenavel :ordenacao="ordenacao" chave="arrecadado" alinhar="right">Arrecadado</ThOrdenavel>
                <ThOrdenavel :ordenacao="ordenacao" chave="percentual" alinhar="right">% arrecadado</ThOrdenavel>
              </tr>
            </thead>
            <tbody>
              <tr v-for="f in fontes" :key="f.id">
                <td><span class="codigo">{{ f.codigo }}</span> {{ f.descricao }}</td>
                <td class="text-right codigo">{{ formatarMoeda(f.previsto) }}</td>
                <td class="text-right codigo">{{ formatarMoeda(f.arrecadado) }}</td>
                <td class="text-right codigo">{{ f.percentual === null ? 'sem previsão' : formatarPercentual(f.percentual) }}</td>
              </tr>
            </tbody>
          </q-markup-table>
        </div>
      </template>
    </template>
  </section>
</template>

<style scoped>
.indicadores { display: grid; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); gap: 1rem; }
.indicador {
  display: flex;
  flex-direction: column;
  gap: 0.15rem;
  padding: 1rem;
  border: 1px solid var(--grp-borda);
  border-top: 3px solid var(--grp-interface);
  border-radius: 8px;
  font-size: 0.85rem;
}
.indicador__rotulo { font-size: 0.8rem; color: var(--grp-texto-secundario); }
.indicador__valor { font-size: 1.35rem; color: var(--grp-texto); }
.bloco { border: 1px solid var(--grp-borda); border-radius: 8px; padding: 1rem; height: 100%; }
.titulo-bloco { font-size: 1.05rem; line-height: 1.5; margin: 0 0 0.5rem; }
/* a margem negativa da grade encostava os blocos nos indicadores */
.blocos { margin-top: 0; }
.tabela-grp td { white-space: normal; }
.vazio {
  border: 1px dashed var(--grp-interface);
  border-radius: 8px;
  padding: 2rem;
  text-align: center;
  color: var(--grp-texto-secundario);
}
</style>
