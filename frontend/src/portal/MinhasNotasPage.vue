<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { formatarData, formatarMoeda } from '../features/receita/formato'
import { BASE, chamar, type Envio, formatarInstante, formatarMes, mensagemDe, SITUACOES } from './portal'

const envios = ref<Envio[] | null>(null)
const erro = ref<string | null>(null)

onMounted(async () => {
  try {
    envios.value = await chamar<Envio[]>('GET', '/notas')
  } catch (e) {
    erro.value = mensagemDe(e)
  }
})
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-center justify-between q-gutter-y-sm">
      <h1 class="titulo-pagina">Minhas notas</h1>
      <q-btn to="/nova" unelevated color="primary" icon="sym_r_upload_file" label="Enviar nota" />
    </header>
    <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>
    <p v-else-if="!envios" class="texto-secundario">Carregando…</p>
    <p v-else-if="!envios.length" class="vazio">Você ainda não enviou nenhuma nota.</p>
    <ul v-else class="lista">
      <li v-for="e in envios" :key="e.id" class="envio">
        <div class="row items-start justify-between q-col-gutter-sm">
          <div class="col-12 col-sm">
            <h2 class="envio__titulo">Nota {{ e.numeroNota }}</h2>
            <p class="q-my-none">{{ e.unidade }} · {{ formatarMes(e.mesReferencia) }}</p>
            <p class="texto-secundario q-my-none">
              Emitida em {{ formatarData(e.dataEmissao) }}. Enviada em {{ formatarInstante(e.enviadoEm) }}. Protocolo {{ e.protocolo }}.
            </p>
          </div>
          <div class="col-12 col-sm-auto envio__valor">
            <strong>{{ formatarMoeda(e.valorTotal) }}</strong>
            <q-badge :color="SITUACOES[e.situacao].cor"><q-icon :name="SITUACOES[e.situacao].icone" class="q-mr-xs" />{{ SITUACOES[e.situacao].rotulo }}</q-badge>
          </div>
        </div>
        <p v-if="e.motivoDevolucao" class="aviso aviso--alerta q-mt-sm q-mb-none">
          <span><strong>Motivo da devolução:</strong> {{ e.motivoDevolucao }} Corrija e <router-link to="/nova">envie de novo</router-link>.</span>
        </p>
        <p class="arquivos">
          <a v-for="a in e.arquivos" :key="a.id" :href="`${BASE}/arquivos/${a.id}`" :title="a.nome">
            <q-icon name="sym_r_picture_as_pdf" /> {{ a.certidao ?? 'Nota fiscal' }}
          </a>
        </p>
      </li>
    </ul>
  </section>
</template>

<style scoped>
.lista { list-style: none; padding: 0; display: grid; gap: 0.75rem; }
.envio { border: 1px solid var(--grp-borda); border-radius: 8px; padding: 1rem; }
.envio__titulo { font-size: 1.05rem; line-height: 1.5rem; margin: 0; }
.envio__valor { display: flex; flex-direction: column; align-items: flex-end; gap: 0.35rem; }
.arquivos { display: flex; flex-wrap: wrap; gap: 0.25rem 1rem; margin: 0.6rem 0 0; font-size: 0.9rem; }
.vazio { border: 1px dashed var(--grp-interface); border-radius: 8px; padding: 2rem; text-align: center; color: var(--grp-texto-secundario); }
@media (max-width: 599px) { .envio__valor { flex-direction: row; align-items: center; justify-content: space-between; } }
</style>
