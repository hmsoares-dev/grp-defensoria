<script setup lang="ts">
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { useOrdenacao } from '../../componentes/ordenacao'
import { computed, ref } from 'vue'
import { formatarData, formatarMoeda, MESES } from '../receita/formato'
import {
  anosRecentes,
  OPCOES_MES,
  type Painel,
  type SituacaoEntrega,
  SITUACOES_ENTREGA,
  TIPOS_ATESTADO,
  totalGasto,
  usePainelFrota,
} from './frota'
import GraficoGastos from './GraficoGastos.vue'

/** Frota › Painel: entregas dos atestados do mês, gastos com transporte e alertas de revisão (visão do DIM). */
const hoje = new Date()
const ano = ref(hoje.getFullYear())
const mes = ref(hoje.getMonth() + 1)
const filtro = computed(() => ({ ano: ano.value, mes: mes.value }))
const painel = usePainelFrota(filtro)
const soPendentes = ref(true)

const p = computed<Painel | undefined>(() => painel.data.value)
const gastoMes = computed(() => p.value?.meses.find((m) => m.mes === mes.value))
const gastoAno = computed(() => (p.value?.meses ?? []).reduce((s, m) => s + totalGasto(m.gasto), 0))
const contagem = computed(() => {
  const c: Partial<Record<SituacaoEntrega, number>> = {}
  for (const e of p.value?.entregas ?? []) c[e.situacao] = (c[e.situacao] ?? 0) + 1
  return c
})
const ordem: SituacaoEntrega[] = ['ATRASADO', 'PENDENTE', 'RASCUNHO', 'ENVIADO_COM_ATRASO', 'ENVIADO']
const entregas = computed(() =>
  [...(p.value?.entregas ?? [])]
    .filter((e) => !soPendentes.value || ['ATRASADO', 'PENDENTE', 'RASCUNHO'].includes(e.situacao))
    .sort((a, b) => ordem.indexOf(a.situacao) - ordem.indexOf(b.situacao) || a.unidade.localeCompare(b.unidade)),
)
const kmOuNada = (v: number) => (v ? `${v.toLocaleString('pt-BR')} km` : '—')

const { linhas: entregasOrdenadas, ordenacao: ordenacaoEntregas } = useOrdenacao(() => entregas.value, {
  unidade: (e) => e.unidade,
  atestado: (e) => TIPOS_ATESTADO[e.tipo].curto,
  referencia: (e) => e.referencia,
  prazo: (e) => e.prazo,
  situacao: (e) => SITUACOES_ENTREGA[e.situacao].rotulo,
})
const { linhas: gastosPorUnidade, ordenacao: ordenacaoGastos } = useOrdenacao(() => p.value?.unidades, {
  unidade: (u) => u.unidade,
  locacao: (u) => u.gasto.locacao,
  aplicativo: (u) => u.gasto.aplicativo,
  combustivel: (u) => u.gasto.combustivel,
  manutencao: (u) => u.gasto.manutencao,
  total: (u) => totalGasto(u.gasto),
})
</script>

<template>
  <section class="q-gutter-y-md">
    <header>
      <p class="sobretitulo">Frota</p>
      <h1 class="titulo-pagina">Painel da frota</h1>
      <p class="texto-secundario q-my-none">
        Quem já enviou os atestados, quanto se gastou com transporte e quais veículos próprios precisam de revisão.
      </p>
    </header>

    <div class="row q-col-gutter-md items-center">
      <q-select v-model="mes" class="col-6 col-md-2" :options="OPCOES_MES" emit-value map-options label="Mês" outlined dense />
      <q-select v-model="ano" class="col-6 col-md-2" :options="anosRecentes()" label="Ano" outlined dense />
    </div>

    <p v-if="painel.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="painel.error.value" class="texto-alerta">Não foi possível carregar: {{ painel.error.value.message }}</p>
    <template v-else-if="p">
      <h2 class="titulo-secao">Gastos em {{ MESES[mes - 1].toLowerCase() }}/{{ ano }}</h2>
      <div class="row q-gutter-md">
        <div class="cartao destaque"><span class="texto-secundario">Total do mês</span><strong>{{ formatarMoeda(gastoMes ? totalGasto(gastoMes.gasto) : 0) }}</strong></div>
        <div class="cartao"><span class="texto-secundario"><q-icon name="sym_r_car_rental" class="icone-interface" /> Locação</span><strong>{{ formatarMoeda(gastoMes?.gasto.locacao ?? 0) }}</strong><span class="pequeno texto-secundario">{{ kmOuNada(gastoMes?.kmLocacao ?? 0) }}</span></div>
        <div class="cartao"><span class="texto-secundario"><q-icon name="sym_r_local_taxi" class="icone-interface" /> Aplicativo</span><strong>{{ formatarMoeda(gastoMes?.gasto.aplicativo ?? 0) }}</strong><span class="pequeno texto-secundario">{{ gastoMes?.corridas ?? 0 }} corrida(s) · {{ kmOuNada(gastoMes?.kmAplicativo ?? 0) }}</span></div>
        <div class="cartao"><span class="texto-secundario"><q-icon name="sym_r_local_gas_station" class="icone-interface" /> Combustível</span><strong>{{ formatarMoeda(gastoMes?.gasto.combustivel ?? 0) }}</strong><span class="pequeno texto-secundario">{{ (gastoMes?.litros ?? 0).toLocaleString('pt-BR', { maximumFractionDigits: 1 }) }} litros</span></div>
        <div class="cartao"><span class="texto-secundario"><q-icon name="sym_r_build" class="icone-interface" /> Manutenção (próprios)</span><strong>{{ formatarMoeda(gastoMes?.gasto.manutencao ?? 0) }}</strong></div>
      </div>
      <p class="texto-secundario pequeno q-my-none">
        Contam só os atestados enviados. Locação pelo valor mensal de cada veículo; aplicativo e combustível pelos
        valores informados; manutenção pelas revisões e reparos concluídos no mês.
      </p>

      <h2 class="titulo-secao">Atestados do mês</h2>
      <div class="row q-gutter-sm items-center">
        <template v-for="s in ordem" :key="s">
          <div v-if="contagem[s]" class="selo">
            <q-icon :name="SITUACOES_ENTREGA[s].icone" :color="SITUACOES_ENTREGA[s].cor" />
            {{ SITUACOES_ENTREGA[s].rotulo }}: <strong>{{ contagem[s] }}</strong>
          </div>
        </template>
        <q-space />
        <q-toggle v-model="soPendentes" color="primary" label="Só os que faltam" />
      </div>
      <p v-if="!p.entregas.length" class="vazio">
        Nenhuma unidade com serviço de transporte para este mês. Cadastre em Frota › Unidades e serviços.
      </p>
      <p v-else-if="!entregas.length" class="vazio">Todos os atestados do mês foram enviados.</p>
      <div v-else class="tabela-rolagem">
        <q-markup-table flat bordered dense class="tabela-grp">
          <thead>
            <tr>
              <ThOrdenavel :ordenacao="ordenacaoEntregas" chave="unidade">Unidade</ThOrdenavel>
              <ThOrdenavel :ordenacao="ordenacaoEntregas" chave="atestado">Atestado</ThOrdenavel>
              <ThOrdenavel :ordenacao="ordenacaoEntregas" chave="referencia">Referência</ThOrdenavel>
              <ThOrdenavel :ordenacao="ordenacaoEntregas" chave="prazo">Prazo</ThOrdenavel>
              <ThOrdenavel :ordenacao="ordenacaoEntregas" chave="situacao">Situação</ThOrdenavel>
            </tr>
          </thead>
          <tbody>
            <tr v-for="e in entregasOrdenadas" :key="`${e.unidadeId}-${e.tipo}-${e.quinzena}`">
              <td>{{ e.unidade }}</td>
              <td><q-icon :name="TIPOS_ATESTADO[e.tipo].icone" class="icone-interface" /> {{ TIPOS_ATESTADO[e.tipo].curto }}</td>
              <td>{{ e.referencia }}</td>
              <td>{{ formatarData(e.prazo) }}</td>
              <td>
                <q-icon :name="SITUACOES_ENTREGA[e.situacao].icone" :color="SITUACOES_ENTREGA[e.situacao].cor" />
                {{ SITUACOES_ENTREGA[e.situacao].rotulo }}
                <router-link v-if="e.atestadoId" :to="`/frota/atestados/${e.atestadoId}`" class="link q-ml-sm">abrir</router-link>
              </td>
            </tr>
          </tbody>
        </q-markup-table>
      </div>

      <div class="row q-col-gutter-lg">
        <div class="col-12">
          <h2 class="titulo-secao">Gastos de {{ ano }} <span class="texto-secundario pequeno">({{ formatarMoeda(gastoAno) }} no ano)</span></h2>
          <GraficoGastos :meses="p.meses" />
        </div>
        <div class="col-12">
          <h2 class="titulo-secao">Gastos por unidade no mês</h2>
          <p v-if="!p.unidades.length" class="vazio">Nenhum gasto atestado no mês.</p>
          <q-markup-table v-else flat bordered dense class="tabela-grp">
            <thead>
              <tr>
                <ThOrdenavel :ordenacao="ordenacaoGastos" chave="unidade">Unidade</ThOrdenavel>
                <ThOrdenavel :ordenacao="ordenacaoGastos" chave="locacao" alinhar="right">Locação</ThOrdenavel>
                <ThOrdenavel :ordenacao="ordenacaoGastos" chave="aplicativo" alinhar="right">Aplicativo</ThOrdenavel>
                <ThOrdenavel :ordenacao="ordenacaoGastos" chave="combustivel" alinhar="right">Combustível</ThOrdenavel>
                <ThOrdenavel :ordenacao="ordenacaoGastos" chave="manutencao" alinhar="right">Manutenção</ThOrdenavel>
                <ThOrdenavel :ordenacao="ordenacaoGastos" chave="total" alinhar="right">Total</ThOrdenavel>
              </tr>
            </thead>
            <tbody>
              <tr v-for="u in gastosPorUnidade" :key="u.unidadeId">
                <td>{{ u.unidade }}</td>
                <td class="text-right codigo">{{ formatarMoeda(u.gasto.locacao) }}</td>
                <td class="text-right codigo">{{ formatarMoeda(u.gasto.aplicativo) }}</td>
                <td class="text-right codigo">{{ formatarMoeda(u.gasto.combustivel) }}</td>
                <td class="text-right codigo">{{ formatarMoeda(u.gasto.manutencao) }}</td>
                <td class="text-right codigo"><strong>{{ formatarMoeda(totalGasto(u.gasto)) }}</strong></td>
              </tr>
            </tbody>
          </q-markup-table>
        </div>
      </div>

      <h2 class="titulo-secao">Veículos próprios: revisões e oficina</h2>
      <p v-if="!p.alertas.length" class="vazio">Nenhum alerta de revisão.</p>
      <ul v-else class="alertas">
        <li v-for="(a, i) in p.alertas" :key="i">
          <q-icon name="sym_r_warning" color="warning" />
          <strong>{{ a.veiculo }}</strong> <span class="texto-secundario">({{ a.unidade }})</span>: {{ a.alerta }}
        </li>
      </ul>
      <q-btn outline color="primary" no-caps icon="sym_r_build" label="Revisões e reparos" to="/frota/manutencoes" />
    </template>
  </section>
</template>

<style scoped>
.titulo-secao { font-size: 1.1rem; font-weight: 600; margin: 1rem 0 0.25rem; }
.cartao {
  display: flex;
  flex-direction: column;
  padding: 0.5rem 1rem;
  border: 1px solid var(--grp-interface);
  border-radius: 8px;
  min-width: 170px;
}
.cartao.destaque { border-width: 2px; border-color: var(--q-primary); }
.selo {
  display: inline-flex;
  align-items: center;
  gap: 0.35rem;
  padding: 0.2rem 0.6rem;
  border: 1px solid var(--grp-interface);
  border-radius: 999px;
}
.pequeno { font-size: 0.8rem; }
.tabela-rolagem { overflow-x: auto; }
.alertas { margin: 0; padding: 0; list-style: none; display: grid; gap: 0.35rem; }
.link { color: var(--grp-texto-verde, #3E6B1F); font-weight: 600; }
.vazio {
  border: 1px dashed var(--grp-interface);
  border-radius: 8px;
  padding: 1.5rem;
  text-align: center;
  color: var(--grp-texto-secundario);
}
</style>
