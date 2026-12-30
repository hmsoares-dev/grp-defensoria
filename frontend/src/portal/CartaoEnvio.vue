<script setup lang="ts">
import { formatarData, formatarMoeda } from '../features/receita/formato'
import { BASE, type Envio, formatarInstante, formatarMes, SITUACOES, tituloDoEnvio } from './portal'

/** Uma nota ou documento já enviado. "comOrigem" mostra também o contrato e o mês. */
defineProps<{ envio: Envio; comOrigem?: boolean }>()
</script>

<template>
  <li class="envio">
    <div class="row items-start justify-between q-col-gutter-sm">
      <div class="col-12 col-sm">
        <h3 class="envio__titulo">{{ tituloDoEnvio(envio) }}</h3>
        <p v-if="comOrigem" class="q-my-none">Contrato {{ envio.contrato }} · {{ formatarMes(envio.mesReferencia) }}</p>
        <p v-if="envio.dataEmissao" class="q-my-none">Emitida em {{ formatarData(envio.dataEmissao) }} · {{ envio.unidades.join(', ') }}</p>
        <p class="texto-secundario q-my-none">Enviado em {{ formatarInstante(envio.enviadoEm) }}. Protocolo {{ envio.protocolo }}.</p>
      </div>
      <div class="col-12 col-sm-auto envio__valor">
        <strong v-if="envio.valorTotal !== null">{{ formatarMoeda(envio.valorTotal) }}</strong>
        <q-badge :color="SITUACOES[envio.situacao].cor"><q-icon :name="SITUACOES[envio.situacao].icone" class="q-mr-xs" />{{ SITUACOES[envio.situacao].rotulo }}</q-badge>
        <a :href="`${BASE}/arquivos/${envio.arquivo.id}`" :title="envio.arquivo.nome"><q-icon name="sym_r_download" /> Baixar PDF</a>
        <a v-if="envio.xml" :href="`${BASE}/arquivos/${envio.xml.id}`" :title="envio.xml.nome"><q-icon name="sym_r_download" /> Baixar XML</a>
      </div>
    </div>
    <p v-if="envio.motivoDevolucao" class="aviso aviso--alerta q-mt-sm q-mb-none">
      <span>
        <strong>Motivo da devolução:</strong> {{ envio.motivoDevolucao }}
        <router-link v-if="comOrigem" :to="{ name: 'enviar', query: { contrato: envio.contratoId, mes: envio.mesReferencia } }">Enviar corrigido</router-link>
      </span>
    </p>
  </li>
</template>

<style scoped>
.envio { border: 1px solid var(--grp-borda); border-radius: 8px; padding: 0.75rem 1rem; }
.envio__titulo { font-size: 1rem; line-height: 1.5rem; margin: 0; }
.envio__valor { display: flex; flex-direction: column; align-items: flex-end; gap: 0.35rem; font-size: 0.9rem; }
@media (max-width: 599px) { .envio__valor { flex-flow: row wrap; align-items: center; justify-content: space-between; } }
</style>
