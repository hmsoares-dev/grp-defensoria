<script setup lang="ts">
import { computed, ref } from 'vue'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { opcoes, useUnidadesGestoras } from '../receita/arrecadacao'
import { formatarMoeda } from '../receita/formato'
import { EXECUCOES, type Execucao, percentualEconomia, SITUACOES_DEMANDA, SITUACOES_PROCESSO, usePainel } from './licitacoes'

const ano = ref(new Date().getFullYear())
const ug = ref<number | null>(null)
const unidades = useUnidadesGestoras()
const painel = usePainel(ano, ug)
const p = computed(() => painel.data.value ?? null)
const anos = computed(() => {
  const a = new Date().getFullYear()
  return [a - 1, a, a + 1, a + 2]
})
const opcoesUg = computed(() => opcoes(unidades.data.value, (u) => u.nome))

const corDa: Record<Execucao, string> = {
  NAO_INICIADO: 'var(--grp-borda)',
  EM_CONTRATACAO: 'var(--grp-interface)',
  CONTRATADO: 'var(--grp-primario)',
  NAO_CONTRATADO: 'var(--grp-alerta)',
}
function largura(e: Execucao) {
  const total = p.value?.planejado.valor || 0
  return total ? `${((p.value!.execucao[e].valor / total) * 100).toFixed(1)}%` : '0%'
}
const estimadoHomologados = computed(() => (p.value ? p.value.valorHomologado + p.value.economia : 0))
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between">
      <div>
        <p class="sobretitulo">Planejamento e Licitações</p>
        <h1 class="titulo-pagina">Painel de contratações</h1>
      </div>
      <div class="row q-gutter-sm">
        <q-select v-model="ano" :options="anos" label="Ano" outlined dense style="width: 110px" />
        <SelectPesquisavel v-model="ug" :opcoes="opcoesUg" rotulo="Todas as UGs" style="width: 320px" />
      </div>
    </header>

    <p v-if="painel.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="painel.error.value" class="texto-alerta">Não foi possível carregar: {{ painel.error.value.message }}</p>
    <template v-else-if="p">
      <div v-if="p.avisos.length" class="avisos">
        <router-link v-for="(a, i) in p.avisos" :key="i" :to="a.link ?? '/licitacoes'" class="aviso-item">
          <q-icon :name="a.tipo === 'PNCP' ? 'sym_r_cloud_upload' : a.tipo === 'DEMANDAS' ? 'sym_r_inbox' : 'sym_r_schedule'" />
          {{ a.mensagem }}
        </router-link>
      </div>

      <div class="row q-col-gutter-md">
        <div class="col-12 col-md-3">
          <div class="cartao"><div class="rotulo">PCA {{ p.ano }} (planejado)</div><div class="numero">{{ formatarMoeda(p.planejado.valor) }}</div><div class="texto-secundario">{{ p.planejado.itens }} itens</div></div>
        </div>
        <div class="col-12 col-md-3">
          <div class="cartao"><div class="rotulo">Em contratação agora</div><div class="numero">{{ formatarMoeda(p.valorEmContratacao) }}</div><div class="texto-secundario">valor estimado dos processos abertos</div></div>
        </div>
        <div class="col-12 col-md-3">
          <div class="cartao"><div class="rotulo">Homologado no ano</div><div class="numero">{{ formatarMoeda(p.valorHomologado) }}</div></div>
        </div>
        <div class="col-12 col-md-3">
          <div class="cartao">
            <div class="rotulo">Economia nas licitações</div>
            <div class="numero">{{ formatarMoeda(p.economia) }}</div>
            <div class="texto-secundario">{{ percentualEconomia(estimadoHomologados, p.valorHomologado).toLocaleString('pt-BR') }}% abaixo do estimado</div>
          </div>
        </div>
      </div>

      <div class="cartao">
        <div class="rotulo q-mb-sm">Execução do PCA {{ p.ano }} (por valor)</div>
        <div class="barra" role="img" :aria-label="`Execução do PCA ${p.ano}`">
          <div v-for="e in (Object.keys(EXECUCOES) as Execucao[])" :key="e" :style="{ width: largura(e), background: corDa[e] }" />
        </div>
        <div class="legenda">
          <span v-for="e in (Object.keys(EXECUCOES) as Execucao[])" :key="e">
            <i :style="{ background: corDa[e] }" /> {{ EXECUCOES[e] }}: {{ p.execucao[e].itens }} itens · {{ formatarMoeda(p.execucao[e].valor) }}
          </span>
        </div>
      </div>

      <div class="row q-col-gutter-md">
        <div class="col-12 col-md-4">
          <div class="cartao">
            <div class="rotulo">Demandas das Unidades ({{ p.ano }})</div>
            <router-link
              v-for="(n, s) in p.demandas"
              :key="s"
              :to="`/pca/demandas?situacao=${s}`"
              class="row justify-between linha"
            >
              <span>{{ SITUACOES_DEMANDA[s] }}</span><strong>{{ n }}</strong>
            </router-link>
          </div>
        </div>
        <div class="col-12 col-md-4">
          <div class="cartao">
            <div class="rotulo">Processos abertos por fase</div>
            <p v-if="!Object.keys(p.processosPorFase).length" class="texto-secundario">Nenhum processo aberto.</p>
            <div v-for="(n, f) in p.processosPorFase" :key="f" class="row justify-between linha"><span>{{ f }}</span><strong>{{ n }}</strong></div>
          </div>
        </div>
        <div class="col-12 col-md-4">
          <div class="cartao">
            <div class="rotulo">Processos por situação</div>
            <p v-if="!Object.keys(p.processosPorSituacao).length" class="texto-secundario">Nenhum processo no ano.</p>
            <div v-for="(n, s) in p.processosPorSituacao" :key="s" class="row justify-between linha">
              <span>{{ SITUACOES_PROCESSO[s] }}</span><strong>{{ n }}</strong>
            </div>
          </div>
        </div>
      </div>
    </template>
  </section>
</template>

<style scoped>
.cartao { border: 1px solid var(--grp-interface); border-radius: 8px; padding: 1rem; height: 100%; background: var(--grp-fundo); }
.rotulo { font-size: 0.85rem; color: var(--grp-texto-secundario); }
.numero { font-size: 1.5rem; font-weight: 600; color: var(--q-primary); }
.linha { padding: 0.25rem 0; border-bottom: 1px dashed var(--grp-divisoria); color: inherit; text-decoration: none; }
.barra { display: flex; height: 18px; border-radius: 9px; overflow: hidden; background: var(--grp-preenchimento); }
.barra > div { gap: 2px; border-right: 2px solid var(--grp-fundo); }
.legenda { display: flex; flex-wrap: wrap; gap: 0.5rem 1.5rem; margin-top: 0.5rem; font-size: 0.85rem; }
.legenda i { display: inline-block; width: 10px; height: 10px; border-radius: 2px; margin-right: 4px; }
.avisos { display: flex; flex-direction: column; gap: 0.25rem; }
.aviso-item {
  display: flex;
  gap: 0.5rem;
  align-items: center;
  padding: 0.5rem 0.75rem;
  border-left: 4px solid var(--grp-alerta);
  background: color-mix(in srgb, var(--grp-alerta) 6%, var(--grp-fundo));
  border-radius: 4px;
  color: var(--grp-texto);
  text-decoration: none;
}
</style>
