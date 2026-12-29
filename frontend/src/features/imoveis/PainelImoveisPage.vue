<script setup lang="ts">
import { computed, ref } from 'vue'
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { criarOrdenacao, ordenarLista } from '../../componentes/ordenacao'
import { formatarMoeda } from '../receita/formato'
import { opcoesRegional, useUnidades } from '../unidades/unidades'
import { formatarNumero, type LinhaPainel, OCUPACOES, useApoioImoveis, usePainelImoveis } from './imoveis'

/** Painel de imóveis: quanto custa cada Unidade no ano, agrupado por regional, e os avisos de todas. */
const anoAtual = new Date().getFullYear()
const ano = ref(anoAtual)
const regionalId = ref<number | null>(null)
const regionais = useUnidades()
const painel = usePainelImoveis(() => ({ ano: ano.value, regionalId: regionalId.value }))
const anos = Array.from({ length: 8 }, (_, i) => anoAtual - i)
const verTodosAvisos = ref(false)

const unidades = computed(() => painel.data.value?.unidades ?? [])
const nomeRegional = (id: number | null) => regionais.data.value?.find((r) => r.id === id)?.nome ?? 'Sem regional'

// Ordenação pelo cabeçalho: ordena as Unidades dentro de cada regional
const ordenacao = criarOrdenacao()
const chavesOrdenacao = {
  unidade: (u: LinhaPainel) => u.nome,
  tipo: (u: LinhaPainel) => nomeTipo(u.tipoImovelId),
  area: (u: LinhaPainel) => u.areaConstruida,
  custeio: (u: LinhaPainel) => u.custeio,
  m2: (u: LinhaPainel) => u.custoM2,
  investimento: (u: LinhaPainel) => u.investimento,
  total: (u: LinhaPainel) => u.total,
  avisos: (u: LinhaPainel) => u.avisos,
}

const grupos = computed(() => {
  const m = new Map<string, LinhaPainel[]>()
  for (const u of unidades.value) {
    const r = nomeRegional(u.regionalId)
    m.set(r, [...(m.get(r) ?? []), u])
  }
  return [...m.entries()]
    .sort((a, b) => (a[0] === 'Sem regional' ? 1 : b[0] === 'Sem regional' ? -1 : a[0].localeCompare(b[0])))
    .map(([regional, linhas]) => ({ regional, linhas: ordenarLista(linhas, ordenacao, chavesOrdenacao), ...somar(linhas) }))
})

function somar(l: LinhaPainel[]) {
  const area = l.reduce((s, u) => s + (u.areaConstruida ?? 0), 0)
  const custeio = l.reduce((s, u) => s + u.custeio, 0)
  return {
    area,
    custeio,
    investimento: l.reduce((s, u) => s + u.investimento, 0),
    total: l.reduce((s, u) => s + u.total, 0),
    custoM2: area ? custeio / area : null,
  }
}
const totais = computed(() => somar(unidades.value))
const tipos = useApoioImoveis('TIPO_IMOVEL')
function nomeTipo(id: number) {
  return tipos.data.value?.find((t) => t.id === id)?.descricao ?? ''
}
/** Quantas Unidades de cada tipo do imóvel (só os tipos que aparecem). */
const porTipo = computed(() => {
  const m = new Map<number, number>()
  for (const u of unidades.value) m.set(u.tipoImovelId, (m.get(u.tipoImovelId) ?? 0) + 1)
  return [...m.entries()].map(([id, n]) => ({ id, n, tipo: nomeTipo(id) })).sort((a, b) => a.tipo.localeCompare(b.tipo))
})
const avisos = computed(() => painel.data.value?.avisos ?? [])
const avisosExibidos = computed(() => (verTodosAvisos.value ? avisos.value : avisos.value.slice(0, 8)))
const vencidos = computed(() => avisos.value.filter((a) => a.gravidade === 'VENCIDO').length)
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between q-col-gutter-sm">
      <div class="col">
        <p class="sobretitulo">Imóveis</p>
        <h1 class="titulo-pagina">Painel de imóveis</h1>
        <p class="texto-secundario q-my-none">Quanto custa cada Unidade no ano e o que precisa de atenção.</p>
      </div>
      <q-select v-model="ano" :options="anos" label="Ano" outlined dense class="campo-ano" />
      <q-select
        v-model="regionalId"
        :options="opcoesRegional(regionais.data.value)"
        emit-value
        map-options
        clearable
        clear-icon="sym_r_close"
        label="Regional"
        outlined
        dense
        class="campo-regional"
      />
    </header>

    <p v-if="painel.isPending.value" class="texto-secundario">Calculando…</p>
    <template v-else-if="painel.data.value">
      <div class="row q-col-gutter-md">
        <div class="col-12 col-sm-6 col-md-3">
          <div class="cartao">
            <p class="rotulo">Unidades em uso</p>
            <p class="valor">{{ unidades.length }}</p>
            <p class="texto-secundario q-my-none">
              <template v-for="(c, i) in porTipo" :key="c.id">{{ i ? ' · ' : '' }}{{ c.tipo }}: {{ c.n }}</template>
            </p>
          </div>
        </div>
        <div class="col-12 col-sm-6 col-md-3">
          <div class="cartao">
            <p class="rotulo">Manutenção em {{ ano }}</p>
            <p class="valor">{{ formatarMoeda(totais.custeio) }}</p>
            <p class="texto-secundario q-my-none">locação, contratos e contas</p>
          </div>
        </div>
        <div class="col-12 col-sm-6 col-md-3">
          <div class="cartao">
            <p class="rotulo">Investimento em {{ ano }}</p>
            <p class="valor">{{ formatarMoeda(totais.investimento) }}</p>
            <p class="texto-secundario q-my-none">obras, implantação e adaptação</p>
          </div>
        </div>
        <div class="col-12 col-sm-6 col-md-3">
          <div class="cartao">
            <p class="rotulo">Manutenção por m² construído</p>
            <p class="valor">{{ totais.custoM2 != null ? formatarMoeda(totais.custoM2) : '—' }}</p>
            <p class="texto-secundario q-my-none">{{ formatarNumero(totais.area, ' m²') }} no total</p>
          </div>
        </div>
      </div>

      <section v-if="avisos.length" class="q-gutter-y-xs">
        <h2 class="titulo-secao">
          Avisos ({{ avisos.length }})
          <q-badge v-if="vencidos" color="negative" :label="`${vencidos} vencido${vencidos === 1 ? '' : 's'}`" class="q-ml-sm" />
        </h2>
        <p v-for="(a, i) in avisosExibidos" :key="i" class="aviso q-my-none" :class="{ 'aviso--alerta': a.gravidade === 'VENCIDO' }">
          <q-icon :name="a.gravidade === 'VENCIDO' ? 'sym_r_error' : 'sym_r_warning'" />
          <router-link :to="{ path: `/imoveis/${a.imovelId}`, query: { aba: a.aba } }"><strong>{{ a.imovel }}</strong></router-link>
          — {{ a.mensagem }}
        </p>
        <q-btn
          v-if="avisos.length > 8"
          flat
          dense
          no-caps
          color="primary"
          :label="verTodosAvisos ? 'Mostrar menos' : `Ver todos os ${avisos.length} avisos`"
          @click="verTodosAvisos = !verTodosAvisos"
        />
      </section>

      <p v-if="!unidades.length" class="vazio">Nenhum imóvel em uso cadastrado{{ regionalId ? ' nesta regional' : '' }}.</p>
      <q-markup-table v-else flat bordered dense class="tabela-grp">
        <thead>
          <tr>
            <ThOrdenavel :ordenacao="ordenacao" chave="unidade">Unidade</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="tipo">Tipo</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="area" alinhar="right">Área construída</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="custeio" alinhar="right">Manutenção {{ ano }}</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="m2" alinhar="right">Manutenção por m²</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="investimento" alinhar="right">Investimento {{ ano }}</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="total" alinhar="right">Total {{ ano }}</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="avisos" alinhar="center">Avisos</ThOrdenavel>
          </tr>
        </thead>
        <tbody>
          <template v-for="g in grupos" :key="g.regional">
            <tr class="linha-regional">
              <td colspan="2"><strong>{{ g.regional }}</strong> <span class="texto-secundario">({{ g.linhas.length }})</span></td>
              <td class="text-right">{{ formatarNumero(g.area, ' m²') }}</td>
              <td class="text-right codigo">{{ formatarMoeda(g.custeio) }}</td>
              <td class="text-right codigo">{{ g.custoM2 != null ? formatarMoeda(g.custoM2) : '—' }}</td>
              <td class="text-right codigo">{{ formatarMoeda(g.investimento) }}</td>
              <td class="text-right codigo"><strong>{{ formatarMoeda(g.total) }}</strong></td>
              <td></td>
            </tr>
            <tr v-for="u in g.linhas" :key="u.imovelId">
              <td class="q-pl-lg">
                <router-link :to="`/imoveis/${u.imovelId}?aba=custo`">{{ u.nome }}</router-link>
                <span class="texto-secundario"> · {{ u.municipio }}</span>
              </td>
              <td><q-icon :name="OCUPACOES[u.ocupacao].icone" color="primary" class="q-mr-xs" />{{ nomeTipo(u.tipoImovelId) }}</td>
              <td class="text-right">{{ formatarNumero(u.areaConstruida, ' m²') }}</td>
              <td class="text-right codigo">{{ formatarMoeda(u.custeio) }}</td>
              <td class="text-right codigo">{{ u.custoM2 != null ? formatarMoeda(u.custoM2) : '—' }}</td>
              <td class="text-right codigo">{{ formatarMoeda(u.investimento) }}</td>
              <td class="text-right codigo">{{ formatarMoeda(u.total) }}</td>
              <td class="text-center">
                <q-badge v-if="u.vencidos" color="negative" :label="u.avisos" :title="`${u.vencidos} vencido(s)`" />
                <q-badge v-else-if="u.avisos" color="orange-9" :label="u.avisos" />
                <q-icon v-else name="sym_r_check_circle" color="primary" aria-label="Sem avisos" />
              </td>
            </tr>
          </template>
        </tbody>
        <tfoot>
          <tr>
            <td colspan="2"><strong>Total</strong></td>
            <td class="text-right"><strong>{{ formatarNumero(totais.area, ' m²') }}</strong></td>
            <td class="text-right codigo"><strong>{{ formatarMoeda(totais.custeio) }}</strong></td>
            <td class="text-right codigo"><strong>{{ totais.custoM2 != null ? formatarMoeda(totais.custoM2) : '—' }}</strong></td>
            <td class="text-right codigo"><strong>{{ formatarMoeda(totais.investimento) }}</strong></td>
            <td class="text-right codigo"><strong>{{ formatarMoeda(totais.total) }}</strong></td>
            <td></td>
          </tr>
        </tfoot>
      </q-markup-table>
    </template>
  </section>
</template>

<style scoped>
.campo-ano { width: 110px; }
.campo-regional { width: 240px; }
.cartao { border: 1px solid var(--grp-interface); border-radius: 8px; padding: 1rem; height: 100%; }
.rotulo { margin: 0; color: var(--grp-texto-secundario); font-size: 0.85rem; }
.valor { margin: 0.25rem 0; font-size: 1.5rem; font-weight: 600; color: var(--grp-primario); font-variant-numeric: tabular-nums; }
.titulo-secao { font-size: 1.05rem; font-weight: 600; margin: 0 0 0.5rem; color: var(--grp-primario); }
.linha-regional td { background: var(--grp-fundo-creme); }
.vazio { border: 1px dashed var(--grp-interface); border-radius: 8px; padding: 2rem; text-align: center; color: var(--grp-texto-secundario); }
</style>
