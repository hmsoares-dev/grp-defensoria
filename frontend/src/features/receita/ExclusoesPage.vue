<script setup lang="ts">
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { computed, ref } from 'vue'
import { useAcesso, useUsuarioAtual } from '../inicio/usuario'
import { type Exclusao, SITUACOES, textoNatureza, TIPOS_DOCUMENTO, useExclusoes } from './arrecadacao'
import { formatarData, formatarMoeda } from './formato'

const usuario = useUsuarioAtual()
const podeVerExclusoes = useAcesso('receita.exclusao').consultar
const pagina = ref(0)
const exclusoes = useExclusoes(pagina)

const dados = computed(() => exclusoes.data.value)
const totalPaginas = computed(() => (dados.value ? Math.max(1, Math.ceil(dados.value.total / dados.value.tamanho)) : 1))
const paginaAtual = computed({
  get: () => pagina.value + 1,
  set: (n: number) => (pagina.value = n - 1),
})

function formatarDataHora(iso: string) {
  return new Date(iso).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' })
}

const colunas = colunasOrdenaveis([
  { name: 'excluidoEm', label: 'Excluído em', field: 'excluidoEm', align: 'left' as const },
  { name: 'excluidoPor', label: 'Por', field: 'excluidoPor', align: 'left' as const },
  { name: 'motivo', label: 'Motivo', field: 'motivo', align: 'left' as const },
  { name: 'credito', label: 'Crédito', field: (e: Exclusao) => e.lancamento.dataCredito, align: 'left' as const },
  { name: 'ug', label: 'UG', field: (e: Exclusao) => e.lancamento.unidadeGestora.codigo, align: 'left' as const },
  { name: 'natureza', label: 'Natureza', field: (e: Exclusao) => textoNatureza(e.lancamento), align: 'left' as const },
  { name: 'fonte', label: 'Fonte', field: (e: Exclusao) => e.lancamento.fonte.codigo, align: 'left' as const },
  { name: 'documento', label: 'Documento', field: (e: Exclusao) => e.lancamento.numeroDocumento, align: 'left' as const },
  { name: 'valor', label: 'Valor', field: (e: Exclusao) => e.lancamento.valor, align: 'right' as const },
  { name: 'situacao', label: 'Situação antes', field: (e: Exclusao) => SITUACOES[e.situacaoAnterior], align: 'left' as const },
])
</script>

<template>
  <section class="q-gutter-y-md">
    <header>
      <p class="sobretitulo">Administração</p>
      <h1 class="titulo-pagina">Histórico de exclusões</h1>
      <p class="texto-secundario q-mb-none">
        Lançamentos de receita excluídos pelo Administrador. Eles não aparecem nas telas nem nos totais, mas os dados
        originais ficam guardados aqui.
      </p>
    </header>

    <p v-if="usuario.data.value && !podeVerExclusoes" class="texto-alerta">
      Só o perfil Administrador pode ver o histórico de exclusões.
    </p>
    <template v-else>
      <p v-if="exclusoes.isPending.value" class="texto-secundario">Carregando…</p>
      <p v-else-if="exclusoes.error.value" class="texto-alerta">
        Não foi possível carregar: {{ exclusoes.error.value.message }}
      </p>

      <template v-if="dados">
        <p class="texto-secundario q-mb-none">{{ dados.total }} lançamento(s) excluído(s)</p>
        <p v-if="dados.itens.length === 0" class="vazio">Nenhum lançamento foi excluído.</p>

        <q-table
          v-else
          class="tabela-grp"
          flat
          bordered
          dense
          :rows="dados.itens"
          :columns="colunas"
          :row-key="(e: Exclusao) => e.lancamento.id"
          :pagination="{ rowsPerPage: 0 }"
          hide-bottom
        >
          <template #body="{ row: e }: { row: Exclusao }">
            <q-tr>
              <q-td class="text-no-wrap">{{ formatarDataHora(e.excluidoEm) }}</q-td>
              <q-td>{{ e.excluidoPor }}</q-td>
              <q-td class="motivo">{{ e.motivo }}</q-td>
              <q-td class="text-no-wrap">{{ formatarData(e.lancamento.dataCredito) }}</q-td>
              <q-td class="codigo" :title="e.lancamento.unidadeGestora.descricao">{{ e.lancamento.unidadeGestora.codigo }}</q-td>
              <q-td class="codigo" :title="e.lancamento.natureza?.descricao">{{ textoNatureza(e.lancamento) }}</q-td>
              <q-td class="codigo" :title="e.lancamento.fonte.descricao">{{ e.lancamento.fonte.codigo }}</q-td>
              <q-td>
                {{ TIPOS_DOCUMENTO[e.lancamento.tipoDocumento] }}{{ e.lancamento.numeroDocumento ? ` ${e.lancamento.numeroDocumento}` : '' }}
              </q-td>
              <q-td class="text-right valor codigo">{{ formatarMoeda(e.lancamento.valor) }}</q-td>
              <q-td>{{ SITUACOES[e.situacaoAnterior] }}</q-td>
            </q-tr>
          </template>
        </q-table>

        <nav v-if="totalPaginas > 1" class="row justify-end" aria-label="Paginação">
          <q-pagination v-model="paginaAtual" :max="totalPaginas" :max-pages="7" direction-links boundary-links color="primary" />
        </nav>
      </template>
    </template>
  </section>
</template>

<style scoped>
.motivo { white-space: normal; min-width: 14rem; }
.vazio {
  border: 1px dashed var(--grp-interface);
  border-radius: 8px;
  padding: 2rem;
  text-align: center;
  color: var(--grp-texto-secundario);
}
</style>
