<script setup lang="ts">
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { formatarData, formatarMoeda } from '../receita/formato'
import { useAcesso } from '../inicio/usuario'
import DialogoDadosLei from './DialogoDadosLei.vue'
import { type Loa, SITUACOES_LOA, useLoas } from './orcamento'

const router = useRouter()
const lista = useLoas()
const criando = ref(false)
const podeImportar = useAcesso('orcamento.importacao').editar

function abrir(loa: Loa) {
  router.push(`/orcamento/loa/${loa.exercicio}`)
}

const colunas = colunasOrdenaveis([
  { name: 'exercicio', label: 'Exercício', field: 'exercicio', align: 'left' as const },
  { name: 'lei', label: 'Lei', field: 'numeroLei', align: 'left' as const },
  { name: 'publicacao', label: 'Publicação no DOE', field: 'dataPublicacao', align: 'left' as const },
  { name: 'dotacoes', label: 'Dotações', field: 'quantidadeDotacoes', align: 'center' as const },
  { name: 'despesa', label: 'Despesa fixada', field: 'despesaFixada', align: 'right' as const },
  { name: 'situacao', label: 'Situação', field: (l: Loa) => SITUACOES_LOA[l.situacao], align: 'left' as const },
  { name: 'acoes', label: 'Ações', field: 'id', align: 'right' as const, headerClasses: 'sr-only' },
])
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between">
      <div>
        <p class="sobretitulo">Orçamento</p>
        <h1 class="titulo-pagina">Lei Orçamentária Anual (LOA)</h1>
      </div>
      <div class="row q-gutter-sm">
        <q-btn
          v-if="podeImportar"
          outline
          color="primary"
          icon="sym_r_upload_file"
          label="Importar do PDF"
          to="/orcamento/loa/importar"
        />
        <q-btn unelevated color="primary" icon="sym_r_add" label="Nova LOA" @click="criando = true" />
      </div>
    </header>

    <p class="texto-secundario q-mb-none">
      Cada LOA reúne os dados da lei, a despesa fixada (dotações) e a receita estimada (Previsão de Receita).
    </p>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="lista.error.value" class="texto-alerta">Não foi possível carregar: {{ lista.error.value.message }}</p>

    <template v-else-if="lista.data.value">
      <p v-if="lista.data.value.length === 0" class="vazio">
        Nenhuma LOA cadastrada. Use “Nova LOA” para começar o orçamento de um exercício.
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
        :pagination="{ rowsPerPage: 0 }"
        hide-bottom
      >
        <template #body="{ row: l }: { row: Loa }">
          <q-tr class="cursor-pointer" @click="abrir(l)">
            <q-td class="codigo text-weight-bold">{{ l.exercicio }}</q-td>
            <q-td>{{ l.numeroLei ? `Lei nº ${l.numeroLei}` : '—' }}</q-td>
            <q-td>{{ l.dataPublicacao ? formatarData(l.dataPublicacao) : '—' }}</q-td>
            <q-td class="text-center">{{ l.quantidadeDotacoes }}</q-td>
            <q-td class="text-right codigo">{{ formatarMoeda(l.despesaFixada) }}</q-td>
            <q-td>
              <span class="situacao" :class="`situacao--${l.situacao.toLowerCase()}`">{{ SITUACOES_LOA[l.situacao] }}</span>
            </q-td>
            <q-td class="text-right">
              <q-btn flat dense no-caps color="primary" icon="sym_r_open_in_new" label="Abrir" @click.stop="abrir(l)" />
            </q-td>
          </q-tr>
        </template>
      </q-table>
    </template>

    <DialogoDadosLei v-model="criando" @salvo="abrir" />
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
