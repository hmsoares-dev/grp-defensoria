<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ErroApi } from '../../api/cliente'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { useAcesso } from '../inicio/usuario'
import { opcoes, useUnidadesGestoras } from '../receita/arrecadacao'
import { formatarData, formatarMoeda } from '../receita/formato'
import { type ResumoPca, SITUACOES_PCA, useCriarPca, usePcas } from '../licitacoes/licitacoes'

const router = useRouter()
const $q = useQuasar()
const lista = usePcas()
const unidades = useUnidadesGestoras()
const criar = useCriarPca()
const pode = useAcesso('pca')

const novo = ref(false)
const ug = ref<number | null>(null)
const ano = ref<number>(new Date().getFullYear() + 1)
const opcoesUg = computed(() => opcoes(unidades.data.value, (u) => u.nome))

async function criarPca() {
  try {
    const p = await criar.mutateAsync({ unidadeGestoraId: ug.value, ano: ano.value })
    router.push(`/pca/planos/${p.resumo.id}`)
  } catch (e) {
    $q.notify({ type: 'negative', message: e instanceof ErroApi ? e.message : 'Não foi possível criar.' })
  }
}

const colunas = [
  { name: 'ano', label: 'PCA', field: 'ano', align: 'left' as const, sortable: true },
  { name: 'ug', label: 'Unidade Gestora', field: (p: ResumoPca) => p.unidadeGestora.codigo, align: 'left' as const, sortable: true },
  { name: 'itens', label: 'Itens', field: 'itens', align: 'right' as const, sortable: true },
  { name: 'valor', label: 'Valor total / no exercício', field: 'valorTotal', align: 'right' as const, sortable: true },
  { name: 'situacao', label: 'Situação', field: (p: ResumoPca) => SITUACOES_PCA[p.situacao], align: 'left' as const, sortable: true },
  { name: 'pncp', label: 'PNCP', field: (p: ResumoPca) => p.pncpSequencial ?? 0, align: 'left' as const, sortable: true },
]

function abrir(p: ResumoPca) {
  router.push(`/pca/planos/${p.id}`)
}
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between">
      <div>
        <p class="sobretitulo">Plano de Contratações Anual</p>
        <h1 class="titulo-pagina">Plano de Contratações Anual (PCA)</h1>
        <p class="texto-secundario q-mb-none">
          Um PCA por Unidade Gestora e ano (Lei 14.133, art. 12, VII). Os itens vêm das demandas aprovadas ou são incluídos aqui.
        </p>
      </div>
      <q-btn v-if="pode.editar.value" unelevated color="primary" icon="sym_r_add" label="Novo PCA" @click="novo = true" />
    </header>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="lista.error.value" class="texto-alerta">Não foi possível carregar: {{ lista.error.value.message }}</p>
    <p v-else-if="lista.data.value?.length === 0" class="vazio">
      Nenhum PCA ainda. Ele é criado sozinho quando a primeira demanda do ano é aprovada, ou pelo botão “Novo PCA”.
    </p>
    <q-table
      v-else
      class="tabela-grp"
      flat
      bordered
      dense
      :rows="lista.data.value ?? []"
      :columns="colunas"
      row-key="id"
      :pagination="{ rowsPerPage: 20 }"
      rows-per-page-label="Linhas por página"
    >
      <template #body="{ row: p }: { row: ResumoPca }">
        <q-tr class="cursor-pointer" tabindex="0" @click="abrir(p)" @keyup.enter="abrir(p)">
          <q-td class="text-weight-bold">{{ p.ano }}</q-td>
          <q-td>{{ p.unidadeGestora.codigo }} · {{ p.unidadeGestora.nome }}</q-td>
          <q-td class="text-right">{{ p.itens }}</q-td>
          <q-td class="text-right codigo">
            {{ formatarMoeda(p.valorTotal) }}
            <div class="texto-secundario">{{ formatarMoeda(p.valorExercicio) }}</div>
          </q-td>
          <q-td>
            {{ SITUACOES_PCA[p.situacao] }}
            <div v-if="p.dataAprovacao" class="texto-secundario">{{ formatarData(p.dataAprovacao) }} · {{ p.atoAprovacao }}</div>
          </q-td>
          <q-td>
            <template v-if="p.pncpSequencial">
              Publicado (nº {{ p.pncpSequencial }})
              <q-badge v-if="p.pncpPendente" color="warning" text-color="black" label="alterações a enviar" />
            </template>
            <span v-else class="texto-secundario">Não publicado</span>
          </q-td>
        </q-tr>
      </template>
    </q-table>

    <q-dialog v-model="novo">
      <q-card style="min-width: 420px">
        <q-card-section><div class="text-h6">Novo PCA</div></q-card-section>
        <q-card-section class="q-gutter-y-md">
          <SelectPesquisavel v-model="ug" :opcoes="opcoesUg" rotulo="Unidade Gestora" />
          <q-input v-model.number="ano" type="number" label="Ano" outlined dense />
        </q-card-section>
        <q-card-actions align="right">
          <q-btn v-close-popup outline color="primary" label="Cancelar" />
          <q-btn unelevated color="primary" label="Criar" :loading="criar.isPending.value" @click="criarPca" />
        </q-card-actions>
      </q-card>
    </q-dialog>
  </section>
</template>

<style scoped>
.vazio {
  border: 1px dashed var(--grp-interface);
  border-radius: 8px;
  padding: 2rem;
  text-align: center;
  color: var(--grp-texto-secundario);
}
</style>
