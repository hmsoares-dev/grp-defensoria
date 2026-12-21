<script setup lang="ts">
import { formatarData, formatarMoeda } from '../receita/formato'
import { type Processo, useInstrumentos } from './licitacoes'

/** Contratos e ARPs cadastrados com o mesmo processo administrativo: a ponte para a execução. */
const props = defineProps<{ processo: Processo }>()
const lista = useInstrumentos(() => props.processo.resumo.id)
</script>

<template>
  <div class="q-gutter-y-md">
    <p class="texto-secundario">
      Aparecem aqui os contratos e atas de registro de preço cadastrados com o processo administrativo
      <span class="codigo">{{ processo.resumo.processoAdministrativo }}</span>.
    </p>
    <div v-if="processo.resumo.situacao === 'HOMOLOGADA'" class="row q-gutter-sm">
      <q-btn
        unelevated
        color="primary"
        icon="sym_r_contract"
        label="Cadastrar contrato"
        :to="`/contratos/novo?processo=${encodeURIComponent(processo.resumo.processoAdministrativo)}`"
      />
      <q-btn
        v-if="processo.srp"
        outline
        color="primary"
        icon="sym_r_receipt_long"
        label="Cadastrar ARP"
        :to="`/atas/nova?processo=${encodeURIComponent(processo.resumo.processoAdministrativo)}`"
      />
    </div>
    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="!lista.data.value?.length" class="texto-secundario">Nenhum contrato ou ARP com este processo ainda.</p>
    <q-list v-else bordered separator class="rounded-borders">
      <q-item v-for="i in lista.data.value" :key="`${i.tipo}-${i.id}`" clickable :to="i.tipo === 'ATA' ? `/atas/${i.id}` : `/contratos/${i.id}`">
        <q-item-section avatar>
          <q-icon :name="i.tipo === 'ATA' ? 'sym_r_receipt_long' : 'sym_r_contract'" color="primary" />
        </q-item-section>
        <q-item-section>
          <q-item-label>{{ i.tipo === 'ATA' ? 'ARP' : 'Contrato' }} {{ i.numeroAno }} · {{ i.objeto }}</q-item-label>
          <q-item-label caption>{{ i.fornecedores.join('; ') }} · até {{ formatarData(i.dataFinal) }}</q-item-label>
        </q-item-section>
        <q-item-section side class="codigo">{{ formatarMoeda(i.valor) }}</q-item-section>
      </q-item>
    </q-list>
  </div>
</template>
