<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useAcesso } from '../inicio/usuario'
import { formatarMoeda } from '../receita/formato'
import { FORMAS, type ResumoProcesso, rotulos, SITUACOES_PROCESSO, type SituacaoProcesso, useProcessos } from './licitacoes'

const router = useRouter()
const lista = useProcessos()
const pode = useAcesso('licitacoes')
const texto = ref('')
const situacao = ref<SituacaoProcesso | null>('EM_ANDAMENTO')

const linhas = computed(() => {
  const t = texto.value.trim().toLowerCase()
  return (lista.data.value ?? []).filter(
    (p) =>
      (!situacao.value || p.situacao === situacao.value) &&
      (!t || `${p.numeroAno} ${p.processoAdministrativo} ${p.objeto} ${p.numeroCompra ?? ''}`.toLowerCase().includes(t)),
  )
})

const colunas = [
  { name: 'numero', label: 'Processo', field: (p: ResumoProcesso) => p.ano * 100000 + p.numero, align: 'left' as const, sortable: true },
  { name: 'objeto', label: 'Objeto', field: 'objeto', align: 'left' as const, sortable: true },
  { name: 'forma', label: 'Forma / modalidade', field: (p: ResumoProcesso) => `${FORMAS[p.forma]} ${p.modalidade}`, align: 'left' as const, sortable: true },
  { name: 'fase', label: 'Fase', field: 'faseNome', align: 'left' as const, sortable: true },
  { name: 'valor', label: 'Estimado / homologado', field: 'valorEstimado', align: 'right' as const, sortable: true },
  { name: 'pncp', label: 'PNCP', field: 'publicadoPncp', align: 'left' as const, sortable: true },
]

function abrir(p: ResumoProcesso) {
  router.push(`/licitacoes/processos/${p.id}`)
}
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between">
      <div>
        <p class="sobretitulo">Planejamento e Licitações</p>
        <h1 class="titulo-pagina">Processos de contratação</h1>
        <p class="texto-secundario q-mb-none">Licitações, dispensas e inexigibilidades, da fase preparatória à homologação.</p>
      </div>
      <q-btn v-if="pode.editar.value" unelevated color="primary" icon="sym_r_add" label="Novo processo" to="/licitacoes/processos/novo" />
    </header>

    <div class="row q-col-gutter-md">
      <q-input v-model="texto" class="col-12 col-md-6" label="Pesquisar (número, processo, objeto)" outlined dense clearable>
        <template #prepend><q-icon name="sym_r_search" /></template>
      </q-input>
      <q-select
        v-model="situacao"
        class="col-12 col-md-3"
        :options="rotulos(SITUACOES_PROCESSO)"
        label="Situação"
        emit-value
        map-options
        clearable
        outlined
        dense
      />
    </div>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="lista.error.value" class="texto-alerta">Não foi possível carregar: {{ lista.error.value.message }}</p>
    <p v-else-if="linhas.length === 0" class="vazio">Nenhum processo encontrado.</p>
    <q-table
      v-else
      class="tabela-grp"
      flat
      bordered
      dense
      :rows="linhas"
      :columns="colunas"
      row-key="id"
      :pagination="{ rowsPerPage: 20 }"
      rows-per-page-label="Linhas por página"
    >
      <template #body="{ row: p }: { row: ResumoProcesso }">
        <q-tr class="cursor-pointer" tabindex="0" @click="abrir(p)" @keyup.enter="abrir(p)">
          <q-td>
            <span class="codigo text-weight-bold">{{ p.numeroAno }}</span>
            <div class="texto-secundario pequeno">Proc. <span class="codigo">{{ p.processoAdministrativo }}</span> · UG {{ p.unidadeGestora.codigo }}</div>
          </q-td>
          <q-td class="quebra">{{ p.objeto }}</q-td>
          <q-td>
            {{ FORMAS[p.forma] }}
            <div class="texto-secundario pequeno">{{ p.modalidade }}<template v-if="p.numeroCompra"> nº {{ p.numeroCompra }}</template></div>
          </q-td>
          <q-td>
            {{ p.faseNome }}
            <div v-if="p.situacao !== 'EM_ANDAMENTO'" class="texto-secundario pequeno">{{ SITUACOES_PROCESSO[p.situacao] }}</div>
          </q-td>
          <q-td class="text-right codigo">
            {{ formatarMoeda(p.valorEstimado) }}
            <div v-if="p.valorHomologado" class="texto-secundario">{{ formatarMoeda(p.valorHomologado) }}</div>
          </q-td>
          <q-td>
            <template v-if="p.publicadoPncp">
              Publicado
              <q-badge v-if="p.pncpPendente" color="warning" text-color="black" label="a reenviar" />
            </template>
            <span v-else class="texto-secundario">—</span>
          </q-td>
        </q-tr>
      </template>
    </q-table>
  </section>
</template>

<style scoped>
.pequeno { font-size: 0.75rem; font-family: Figtree, sans-serif; }
.quebra { white-space: normal; min-width: 240px; }
.vazio {
  border: 1px dashed var(--grp-interface);
  border-radius: 8px;
  padding: 2rem;
  text-align: center;
  color: var(--grp-texto-secundario);
}
</style>
