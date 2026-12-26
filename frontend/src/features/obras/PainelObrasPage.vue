<script setup lang="ts">
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { useOrdenacao } from '../../componentes/ordenacao'
import { computed, ref } from 'vue'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { opcoes, useUnidadesGestoras } from '../receita/arrecadacao'
import { formatarData, formatarMoeda, hojeIso } from '../receita/formato'
import { useNumeroRegra } from '../tabelas/regras'
import { etapaPainel, type LinhaPainel, usePainelObras } from './obras'
import SeloSituacao from './SeloSituacao.vue'

/** Obras › Painel de obras: andamento previsto × medido, prazos, recebimento e alertas de todas as obras. */
const unidades = useUnidadesGestoras()
const opcoesUg = computed(() => opcoes(unidades.data.value, (u) => u.nome))
const unidadeGestoraId = ref<number | null>(null)
const soAlertas = ref(false)
const painel = usePainelObras(unidadeGestoraId)
const desvio = useNumeroRegra('OBRA_ALERTA_DESVIO', hojeIso())

const todas = computed(() => painel.data.value ?? [])
const linhas = computed(() =>
  [...todas.value]
    .filter((l) => !soAlertas.value || l.alertas.length > 0)
    .sort((a, b) => b.alertas.length - a.alertas.length || a.nome.localeCompare(b.nome)),
)
const soma = (xs: number[]) => xs.reduce((a, b) => a + b, 0)
const resumo = computed(() => ({
  obras: todas.value.length,
  andamento: todas.value.filter((l) => etapaPainel(l) === 'Em andamento').length,
  comAlerta: todas.value.filter((l) => l.alertas.length > 0).length,
  contratado: soma(todas.value.map((l) => l.valorAtual)),
  medido: soma(todas.value.map((l) => l.valorMedido)),
}))
const pct = (v: number | null) => (v == null ? '—' : `${v.toLocaleString('pt-BR', { maximumFractionDigits: 1 })}%`)
const atrasada = (l: LinhaPainel) =>
  l.percentualPrevisto != null && l.percentualMedido != null && l.percentualPrevisto - l.percentualMedido > 10

const { linhas: linhasOrdenadas, ordenacao } = useOrdenacao(() => linhas.value, {
  obra: (l) => l.nome,
  situacao: (l) => l.situacao,
  termino: (l) => l.dataPrevistaTermino,
  andamento: (l) => l.percentualMedido,
  recebimento: (l) => l.recebimentoDefinitivo ?? l.recebimentoProvisorio,
  alertas: (l) => l.alertas.length,
})
</script>

<template>
  <section class="q-gutter-y-md">
    <header>
      <p class="sobretitulo">Obras</p>
      <h1 class="titulo-pagina">Painel de obras</h1>
    </header>

    <div class="row q-col-gutter-md items-center">
      <SelectPesquisavel v-model="unidadeGestoraId" class="col-12 col-md-5" :opcoes="opcoesUg" rotulo="Unidade Gestora" />
      <q-toggle v-model="soAlertas" class="col-auto" color="primary" label="Só obras com alerta" />
    </div>

    <p v-if="painel.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="painel.error.value" class="texto-alerta">Não foi possível carregar: {{ painel.error.value.message }}</p>
    <template v-else>
      <div class="row q-gutter-md">
        <div class="cartao"><span class="texto-secundario">Obras</span><strong>{{ resumo.obras }}</strong></div>
        <div class="cartao"><span class="texto-secundario">Em andamento</span><strong>{{ resumo.andamento }}</strong></div>
        <div class="cartao" :class="{ alerta: resumo.comAlerta }">
          <span class="texto-secundario">Com alerta</span><strong>{{ resumo.comAlerta }}</strong>
        </div>
        <div class="cartao"><span class="texto-secundario">Valor contratado</span><strong>{{ formatarMoeda(resumo.contratado) }}</strong></div>
        <div class="cartao"><span class="texto-secundario">Medido (aprovado)</span><strong>{{ formatarMoeda(resumo.medido) }}</strong></div>
      </div>

      <p v-if="!linhas.length" class="vazio">{{ soAlertas ? 'Nenhuma obra com alerta.' : 'Nenhuma obra cadastrada.' }}</p>
      <div v-else class="tabela-rolagem">
        <q-markup-table flat bordered dense class="tabela-grp">
          <thead>
            <tr>
              <ThOrdenavel :ordenacao="ordenacao" chave="obra">Obra</ThOrdenavel>
              <ThOrdenavel :ordenacao="ordenacao" chave="situacao">Situação</ThOrdenavel>
              <ThOrdenavel :ordenacao="ordenacao" chave="termino">Término previsto</ThOrdenavel>
              <ThOrdenavel class=" andamento" :ordenacao="ordenacao" chave="andamento">Previsto × medido</ThOrdenavel>
              <ThOrdenavel :ordenacao="ordenacao" chave="recebimento">Recebimento</ThOrdenavel>
              <ThOrdenavel :ordenacao="ordenacao" chave="alertas">Alertas</ThOrdenavel>
            </tr>
          </thead>
          <tbody>
            <tr v-for="l in linhasOrdenadas" :key="l.id">
              <td class="quebra">
                <router-link :to="`/obras/${l.id}`" class="link">{{ l.nome }}</router-link>
                <div class="texto-secundario pequeno">
                  Contrato {{ l.contrato }} · UG {{ l.unidadeGestoraCodigo }}<template v-if="l.contratada"> · {{ l.contratada }}</template>
                </div>
                <div class="texto-secundario pequeno">{{ formatarMoeda(l.valorAtual) }}</div>
              </td>
              <td>
                <SeloSituacao :grupo="l.grupo" :descricao="l.situacao" />
                <div class="texto-secundario pequeno">{{ etapaPainel(l) }}</div>
              </td>
              <td>{{ l.dataPrevistaTermino ? formatarData(l.dataPrevistaTermino) : '—' }}</td>
              <td>
                <template v-if="l.percentualPrevisto != null || l.percentualMedido != null">
                  <div class="barra">
                    <span class="pequeno rotulo">Previsto</span>
                    <q-linear-progress :value="(l.percentualPrevisto ?? 0) / 100" color="info" track-color="grey-3" size="8px" rounded />
                    <span class="pequeno codigo valor">{{ pct(l.percentualPrevisto) }}</span>
                  </div>
                  <div class="barra">
                    <span class="pequeno rotulo">Medido</span>
                    <q-linear-progress :value="(l.percentualMedido ?? 0) / 100" :color="atrasada(l) ? 'negative' : 'primary'" track-color="grey-3" size="8px" rounded />
                    <span class="pequeno codigo valor">{{ pct(l.percentualMedido) }}</span>
                  </div>
                </template>
                <span v-else class="texto-secundario pequeno">Sem planilha</span>
              </td>
              <td class="pequeno">
                <div v-if="l.recebimentoProvisorio">Provisório {{ formatarData(l.recebimentoProvisorio) }}</div>
                <div v-if="l.recebimentoDefinitivo">Definitivo {{ formatarData(l.recebimentoDefinitivo) }}</div>
                <div v-if="l.garantiaAte" class="texto-secundario">Garantia até {{ formatarData(l.garantiaAte) }}</div>
                <span v-if="!l.recebimentoProvisorio" class="texto-secundario">—</span>
              </td>
              <td>
                <ul v-if="l.alertas.length" class="alertas">
                  <li v-for="a in l.alertas" :key="a"><q-icon name="sym_r_warning" color="warning" /> {{ a }}</li>
                </ul>
                <span v-else class="texto-secundario pequeno"><q-icon name="sym_r_check_circle" color="primary" /> Em dia</span>
              </td>
            </tr>
          </tbody>
        </q-markup-table>
      </div>
      <p class="texto-secundario pequeno q-my-none">
        Previsto: cronograma acumulado até o mês atual. Medido: medições aprovadas sobre o valor da planilha. 
        <template v-if="desvio !== null">Alerta de atraso quando o medido fica mais de {{ desvio }} pontos abaixo do previsto.</template>
      </p>
    </template>
  </section>
</template>

<style scoped>
.cartao {
  display: flex;
  flex-direction: column;
  padding: 0.5rem 1rem;
  border: 1px solid var(--grp-interface);
  border-radius: 8px;
  min-width: 160px;
}
.cartao.alerta { border-color: var(--grp-alerta, #A1260D); }
.tabela-rolagem { overflow-x: auto; }
.quebra { white-space: normal; min-width: 220px; }
.pequeno { font-size: 0.8rem; }
.andamento { min-width: 220px; }
.barra { display: grid; grid-template-columns: 56px 1fr 48px; align-items: center; gap: 0.5rem; }
.valor { text-align: right; }
.alertas { margin: 0; padding: 0; list-style: none; font-size: 0.85rem; white-space: normal; min-width: 240px; }
.link { color: var(--grp-texto-verde, #3E6B1F); font-weight: 600; }
.vazio {
  border: 1px dashed var(--grp-interface);
  border-radius: 8px;
  padding: 2rem;
  text-align: center;
  color: var(--grp-texto-secundario);
}
</style>
