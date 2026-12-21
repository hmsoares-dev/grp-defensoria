<script setup lang="ts">
import { colunasOrdenaveis, compararNumeroAno } from '../../componentes/ordenacao'
import { computed, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { opcoes, useUnidadesGestoras } from '../receita/arrecadacao'
import { formatarData, formatarMoeda } from '../receita/formato'
import { type FiltrosObra, GRUPOS_SITUACAO, type GrupoSituacao, type ObraResumo, useObras } from './obras'
import SeloSituacao from './SeloSituacao.vue'

/** Obras › Pesquisa de obras: lista das obras com a situação atual, filtrada por texto, situação e UG. */
const router = useRouter()
const unidades = useUnidadesGestoras()

function vazio(): FiltrosObra {
  return { texto: null, situacao: null, unidadeGestoraId: null }
}
const form = reactive<FiltrosObra>(vazio())
const aplicados = ref<FiltrosObra>(vazio())
const lista = useObras(aplicados)

function pesquisar() {
  aplicados.value = { ...form }
}
function limpar() {
  Object.assign(form, vazio())
  pesquisar()
}

const opcoesUg = computed(() => opcoes(unidades.data.value, (u) => u.nome))
const opcoesSituacao = (Object.keys(GRUPOS_SITUACAO) as GrupoSituacao[]).map((g) => ({
  value: g,
  label: GRUPOS_SITUACAO[g].rotulo,
}))

/** Contagem por situação, para os cartões do topo. */
const contagem = computed(() => {
  const c: Partial<Record<GrupoSituacao, number>> = {}
  for (const o of lista.data.value ?? []) c[o.grupo] = (c[o.grupo] ?? 0) + 1
  return c
})

function abrir(o: ObraResumo) {
  router.push(`/obras/${o.id}`)
}

const colunas = colunasOrdenaveis([
  { name: 'obra', label: 'Obra', field: 'nome', align: 'left' as const },
  { name: 'contrato', label: 'Contrato', field: (o: ObraResumo) => o.contrato.numeroAno, sort: compararNumeroAno, align: 'left' as const },
  { name: 'contratada', label: 'Contratada', field: (o: ObraResumo) => o.contrato.fornecedores.map((f) => f.nome).join(', '), align: 'left' as const },
  { name: 'valor', label: 'Valor atualizado', field: (o: ObraResumo) => o.contrato.valorAtual, align: 'right' as const },
  { name: 'situacao', label: 'Situação', field: (o: ObraResumo) => o.situacaoAtual?.descricao ?? o.grupo, align: 'left' as const },
])
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between">
      <div>
        <p class="sobretitulo">Obras</p>
        <h1 class="titulo-pagina">Pesquisa de obras</h1>
      </div>
      <div class="row q-gutter-sm">
        <q-btn outline color="primary" icon="sym_r_event_repeat" label="Atualização semestral" to="/obras/atualizacao-semestral" />
        <q-btn unelevated color="primary" icon="sym_r_add" label="Nova obra" to="/obras/nova" />
      </div>
    </header>

    <q-form class="filtros bg-creme" role="search" aria-label="Filtros de obras" @submit.prevent="pesquisar">
      <div class="row q-col-gutter-md">
        <q-input
          v-model="form.texto"
          class="col-12 col-md-5"
          label="Obra, contrato, processo ou contratada"
          outlined
          dense
          clearable
        />
        <q-select
          v-model="form.situacao"
          class="col-12 col-md-3"
          :options="opcoesSituacao"
          label="Situação"
          emit-value
          map-options
          outlined
          dense
          clearable
        />
        <SelectPesquisavel v-model="form.unidadeGestoraId" class="col-12 col-md-4" :opcoes="opcoesUg" rotulo="Unidade Gestora" />
      </div>
      <div class="row justify-end q-gutter-sm q-mt-sm">
        <q-btn outline color="primary" label="Limpar" @click="limpar" />
        <q-btn type="submit" unelevated color="primary" icon="sym_r_search" label="Pesquisar" />
      </div>
    </q-form>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="lista.error.value" class="texto-alerta">Não foi possível carregar: {{ lista.error.value.message }}</p>
    <template v-else-if="lista.data.value">
      <div v-if="lista.data.value.length" class="row q-gutter-sm" aria-label="Obras por situação">
        <template v-for="(qtd, grupo) in contagem" :key="grupo">
          <div class="cartao">
            <SeloSituacao :grupo="grupo as GrupoSituacao" />
            <strong class="q-ml-sm">{{ qtd }}</strong>
          </div>
        </template>
      </div>
      <p class="texto-secundario q-mb-none" aria-live="polite">{{ lista.data.value.length }} obra(s) encontrada(s).</p>
      <p v-if="lista.data.value.length === 0" class="vazio">
        Nenhuma obra encontrada. Use “Nova obra” para cadastrar a partir de um contrato.
      </p>
      <q-table
        v-else
        class="tabela-grp"
        flat
        bordered
        dense
        :rows="lista.data.value"
        :columns="colunas"
        row-key="id"
        :pagination="{ rowsPerPage: 15 }"
        :rows-per-page-options="[15, 30, 50, 0]"
        rows-per-page-label="Linhas por página"
      >
        <template #body="{ row: o }: { row: ObraResumo }">
          <q-tr class="cursor-pointer" tabindex="0" @click="abrir(o)" @keyup.enter="abrir(o)">
            <q-td class="quebra">
              <strong>{{ o.nome }}</strong>
              <div class="texto-secundario pequeno">
                {{ o.categoria.descricao }}<template v-if="o.local"> · {{ o.local }}</template>
              </div>
            </q-td>
            <q-td>
              <span class="codigo">{{ o.contrato.numeroAno }}</span>
              <div class="texto-secundario pequeno">UG {{ o.contrato.unidadeGestoraCodigo }}</div>
            </q-td>
            <q-td class="quebra">{{ o.contrato.fornecedores.map((f) => f.nome).join(', ') || '—' }}</q-td>
            <q-td class="text-right codigo">{{ formatarMoeda(o.contrato.valorAtual) }}</q-td>
            <q-td>
              <SeloSituacao :grupo="o.grupo" :descricao="o.situacaoAtual?.descricao" />
              <div v-if="o.situacaoAtual" class="texto-secundario pequeno">
                desde {{ formatarData(o.situacaoAtual.dataSituacao) }}
              </div>
            </q-td>
          </q-tr>
        </template>
      </q-table>
    </template>
  </section>
</template>

<style scoped>
.filtros {
  padding: 1rem;
  border-radius: 8px;
  border: 1px solid var(--grp-interface);
}
.cartao {
  display: flex;
  align-items: center;
  padding: 0.25rem 0.75rem;
  border: 1px solid var(--grp-interface);
  border-radius: 8px;
}
.pequeno { font-size: 0.75rem; }
.quebra { white-space: normal; min-width: 200px; }
.vazio {
  border: 1px dashed var(--grp-interface);
  border-radius: 8px;
  padding: 2rem;
  text-align: center;
  color: var(--grp-texto-secundario);
}
</style>
