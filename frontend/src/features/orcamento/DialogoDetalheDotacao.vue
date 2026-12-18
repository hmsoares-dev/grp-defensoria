<script setup lang="ts">
import { computed } from 'vue'
import { formatarData, formatarMoeda } from '../receita/formato'
import { descricaoDotacao, type EmpenhoDaDotacao, TIPOS_ALTERACAO, useDetalheDotacao, type Valores } from './execucao'

const props = defineProps<{ dotacaoId: number | null }>()
const aberto = defineModel<boolean>({ required: true })

const detalhe = useDetalheDotacao(() => props.dotacaoId)
const saldo = computed(() => detalhe.data.value?.saldo)

function linkOrigem(e: EmpenhoDaDotacao) {
  return e.origem === 'DESPESA' ? `/despesas/${e.origemId}` : `/contratos/${e.origemId}`
}

const LINHAS: [keyof Valores, string][] = [
  ['inicial', 'Valor inicial (LOA)'],
  ['suplementado', '+ Créditos e remanejamentos recebidos'],
  ['reduzido', '− Reduções'],
  ['atualizada', '= Dotação atualizada'],
  ['empenhado', '− Empenhado'],
  ['disponivel', '= Saldo disponível'],
]
</script>

<template>
  <q-dialog v-model="aberto">
    <q-card class="dialogo" role="dialog" aria-labelledby="titulo-detalhe-dotacao">
      <q-card-section class="row items-start justify-between no-wrap">
        <div>
          <h2 id="titulo-detalhe-dotacao" class="titulo-dialogo">Dotação</h2>
          <p v-if="saldo" class="codigo q-mb-none">{{ descricaoDotacao(saldo.dotacao) }}</p>
          <p v-if="saldo" class="texto-secundario q-mb-none">
            {{ saldo.dotacao.acao.descricao }} · {{ saldo.dotacao.natureza.descricao }}
          </p>
        </div>
        <q-btn v-close-popup flat round dense icon="sym_r_close" aria-label="Fechar" />
      </q-card-section>

      <q-card-section v-if="detalhe.isPending.value" class="texto-secundario">Carregando…</q-card-section>
      <template v-else-if="detalhe.data.value && saldo">
        <q-card-section class="row q-col-gutter-lg">
          <div class="col-12 col-md-5">
            <h3 class="subtitulo">Composição do saldo</h3>
            <table class="composicao">
              <tbody>
                <tr v-for="[campo, rotulo] in LINHAS" :key="campo" :class="{ forte: rotulo.startsWith('=') }">
                  <td>{{ rotulo }}</td>
                  <td class="text-right codigo">{{ formatarMoeda(saldo.valores[campo]) }}</td>
                </tr>
              </tbody>
            </table>
            <p class="texto-secundario q-mt-sm q-mb-none">
              Liquidado {{ formatarMoeda(saldo.valores.liquidado) }} · Pago {{ formatarMoeda(saldo.valores.pago) }}
            </p>
          </div>
          <div class="col-12 col-md-7">
            <h3 class="subtitulo">Créditos e remanejamentos</h3>
            <p v-if="!detalhe.data.value.movimentos.length" class="texto-secundario">Nenhuma alteração efetivada nesta dotação.</p>
            <q-markup-table v-else flat bordered dense class="tabela-grp">
              <thead>
                <tr>
                  <th class="text-left">Alteração</th>
                  <th class="text-left">Ato</th>
                  <th class="text-right">Valor</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="m in detalhe.data.value.movimentos" :key="`${m.alteracaoId}-${m.operacao}`">
                  <td>
                    <router-link :to="`/orcamento/alteracoes/${m.alteracaoId}`">nº {{ m.numero }}</router-link>
                    · {{ TIPOS_ALTERACAO[m.tipo].nome }}
                  </td>
                  <td>{{ m.ato ?? '—' }}<span v-if="m.dataAto"> de {{ formatarData(m.dataAto) }}</span></td>
                  <td class="text-right codigo" :class="m.operacao === 'REDUCAO' ? 'texto-alerta' : ''">
                    {{ m.operacao === 'REDUCAO' ? '−' : '+' }} {{ formatarMoeda(m.valor) }}
                  </td>
                </tr>
              </tbody>
            </q-markup-table>
          </div>
        </q-card-section>

        <q-card-section>
          <h3 class="subtitulo">Empenhos ({{ detalhe.data.value.empenhos.length }})</h3>
          <p v-if="!detalhe.data.value.empenhos.length" class="texto-secundario q-mb-none">Nenhum empenho nesta dotação.</p>
          <q-markup-table v-else flat bordered dense class="tabela-grp">
            <thead>
              <tr>
                <th class="text-left">Empenho</th>
                <th class="text-left">Emissão</th>
                <th class="text-left">Origem</th>
                <th class="text-left">Fornecedor</th>
                <th class="text-right">Empenhado</th>
                <th class="text-right">Liquidado</th>
                <th class="text-right">Pago</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="e in detalhe.data.value.empenhos" :key="e.id">
                <td class="codigo">{{ e.numero }}</td>
                <td>{{ formatarData(e.dataEmissao) }}</td>
                <td><router-link :to="linkOrigem(e)">{{ e.descricaoOrigem }}</router-link></td>
                <td class="quebra">{{ e.fornecedor }}</td>
                <td class="text-right codigo">{{ formatarMoeda(e.valor) }}</td>
                <td class="text-right codigo">{{ formatarMoeda(e.liquidado) }}</td>
                <td class="text-right codigo">{{ formatarMoeda(e.pago) }}</td>
              </tr>
            </tbody>
          </q-markup-table>
        </q-card-section>
      </template>
    </q-card>
  </q-dialog>
</template>

<style scoped>
.dialogo { width: 100%; max-width: 1100px; }
.subtitulo { font-size: 1rem; margin: 0 0 0.5rem; }
.composicao { width: 100%; border-collapse: collapse; }
.composicao td { padding: 0.3rem 0.25rem; border-bottom: 1px solid var(--grp-borda); }
.composicao .forte td { font-weight: 700; color: var(--grp-primario); border-bottom: 2px solid var(--grp-interface); }
.quebra { white-space: normal; max-width: 220px; }
</style>
