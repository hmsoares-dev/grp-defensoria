<script setup lang="ts">
import { onMounted, ref } from 'vue'
import ThOrdenavel from '../componentes/ThOrdenavel.vue'
import { useOrdenacao } from '../componentes/ordenacao'
import { formatarData, formatarMoeda } from '../features/receita/formato'
import { chamar, mensagemDe, type Pagamento } from './portal'

/** Só aparece depois que a Defensoria libera a consulta (Tabelas › Regras do sistema). A API confere de novo. */
const pagamentos = ref<Pagamento[] | undefined>()
const erro = ref<string | null>(null)

onMounted(async () => {
  try {
    pagamentos.value = await chamar<Pagamento[]>('GET', '/pagamentos')
  } catch (e) {
    erro.value = mensagemDe(e)
  }
})

const { linhas, ordenacao } = useOrdenacao(() => pagamentos.value, {
  data: (p) => p.dataPagamento,
  documento: (p) => p.numeroDocumento,
  origem: (p) => p.origem,
  bruto: (p) => p.valorBruto,
  retido: (p) => p.valorRetido,
  liquido: (p) => p.valorLiquido,
})
</script>

<template>
  <section class="q-gutter-y-md">
    <header><h1 class="titulo-pagina">Pagamentos</h1></header>
    <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>
    <p v-else-if="!pagamentos" class="texto-secundario">Carregando…</p>
    <p v-else-if="!pagamentos.length" class="texto-secundario">Nenhum pagamento registrado para a sua empresa.</p>
    <q-markup-table v-else flat bordered dense class="tabela-grp">
      <thead>
        <tr>
          <ThOrdenavel :ordenacao="ordenacao" chave="data">Pago em</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="documento">Documento</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="origem">Contrato ou processo</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="bruto" alinhar="right">Valor</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="retido" alinhar="right">Impostos retidos</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="liquido" alinhar="right">Valor recebido</ThOrdenavel>
        </tr>
      </thead>
      <tbody>
        <tr v-for="p in linhas" :key="p.id">
          <td>{{ formatarData(p.dataPagamento) }}</td>
          <td>{{ p.tipoDocumento }} {{ p.numeroDocumento }}</td>
          <td>{{ p.origem }}</td>
          <td class="text-right codigo">{{ formatarMoeda(p.valorBruto) }}</td>
          <td class="text-right codigo">{{ formatarMoeda(p.valorRetido) }}</td>
          <td class="text-right codigo">{{ formatarMoeda(p.valorLiquido) }}</td>
        </tr>
      </tbody>
    </q-markup-table>
  </section>
</template>
