<script setup lang="ts">
import { useOrdenacao } from '../../componentes/ordenacao'
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { formatarData } from '../receita/formato'
import { type Registro, SITUACOES } from './controleInterno'
import PrazoTexto from './PrazoTexto.vue'

/** Apontamentos ou pedidos em tabela. */
const props = defineProps<{ registros: Registro[]; pedidos?: boolean; semProcesso?: boolean }>()
const { linhas, ordenacao } = useOrdenacao(() => props.registros, {
  titulo: (r) => r.titulo,
  processo: (r) => (props.pedidos ? r.orgaoNome : r.exercicio),
  assunto: (r) => r.assuntoNome,
  data: (r) => r.dataDocumento,
  responsavel: (r) => r.responsavel ?? r.unidadeNome,
  prazo: (r) => r.prazo,
  situacao: (r) => SITUACOES[r.situacao],
})
</script>

<template>
  <q-markup-table flat bordered dense wrap-cells class="tabela-grp">
    <thead>
      <tr>
        <ThOrdenavel :ordenacao="ordenacao" chave="titulo">{{ pedidos ? 'Pedido' : 'Apontamento' }}</ThOrdenavel>
        <ThOrdenavel v-if="!semProcesso" :ordenacao="ordenacao" chave="processo">{{ pedidos ? 'Quem pediu' : 'Exercício e processo' }}</ThOrdenavel>
        <ThOrdenavel :ordenacao="ordenacao" chave="assunto">Assunto</ThOrdenavel>
        <ThOrdenavel :ordenacao="ordenacao" chave="data">Documento</ThOrdenavel>
        <ThOrdenavel :ordenacao="ordenacao" chave="responsavel">Responsável</ThOrdenavel>
        <ThOrdenavel :ordenacao="ordenacao" chave="prazo">Prazo</ThOrdenavel>
        <ThOrdenavel :ordenacao="ordenacao" chave="situacao">Situação</ThOrdenavel>
      </tr>
    </thead>
    <tbody>
      <tr v-for="r in linhas" :key="r.id">
        <td>
          <router-link :to="`/controle-interno/registros/${r.id}`" class="nome">{{ r.titulo }}</router-link>
          <div class="texto-secundario detalhe">
            {{ r.tipoNome }}<template v-if="r.anteriorId"> · <strong>repete apontamento anterior</strong></template>
          </div>
        </td>
        <td v-if="!semProcesso">
          <template v-if="pedidos">{{ r.orgaoNome }}</template>
          <template v-else>
            {{ r.exercicio ?? 'Sem exercício' }}
            <div class="texto-secundario detalhe text-no-wrap">{{ r.processoNumero }}</div>
          </template>
        </td>
        <td>{{ r.assuntoNome }}</td>
        <td>
          {{ formatarData(r.dataDocumento) }}
          <div class="texto-secundario detalhe">{{ pedidos ? r.numeroDocumento : r.documentoNome }}</div>
        </td>
        <td>
          {{ r.responsavel ?? r.unidadeNome }}<span v-if="!r.responsavel && !r.unidadeNome" class="texto-secundario">Sem responsável</span>
        </td>
        <td><PrazoTexto :prazo="r.prazo" :situacao="r.situacaoPrazo" /></td>
        <td>{{ SITUACOES[r.situacao] }}</td>
      </tr>
    </tbody>
  </q-markup-table>
</template>

<style scoped>
.nome { font-weight: 600; }
.detalhe { font-size: 0.85em; }
</style>
