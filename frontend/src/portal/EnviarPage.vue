<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import SelectPesquisavel from '../componentes/SelectPesquisavel.vue'
import CartaoEnvio from './CartaoEnvio.vue'
import FormularioDocumento from './FormularioDocumento.vue'
import FormularioNota from './FormularioNota.vue'
import { chamar, type Contrato, type Envio, type Formulario, formatarMes, mensagemDe } from './portal'

/**
 * Envio na ordem pedida pela Defensoria: o contrato, depois o mês de referência e só então as notas fiscais e, à parte,
 * os demais documentos. A escolha fica no endereço, para voltar ao mesmo lugar ao recarregar ou vindo de Meus envios.
 */
const rota = useRoute()
const router = useRouter()
const contratos = ref<Contrato[] | null>(null)
const opcoes = ref<Formulario | null>(null)
const envios = ref<Envio[]>([])
const erro = ref<string | null>(null)

onMounted(async () => {
  try {
    const [c, f, e] = await Promise.all([
      chamar<Contrato[]>('GET', '/contratos'),
      chamar<Formulario>('GET', '/formulario'),
      chamar<Envio[]>('GET', '/envios'),
    ])
    opcoes.value = f
    envios.value = e
    contratos.value = c
  } catch (e) {
    erro.value = mensagemDe(e)
  }
})

const contrato = computed(() => contratos.value?.find((c) => c.id === Number(rota.query.contrato)) ?? null)
const mes = computed(() => contrato.value?.meses.find((m) => m === rota.query.mes) ?? null)
const escolherContrato = (id: number | string | null) => router.replace({ query: id ? { contrato: id } : {} })
const escolherMes = (m: number | string | null) =>
  router.replace({ query: m ? { contrato: contrato.value!.id, mes: m } : { contrato: contrato.value!.id } })

const opcoesContrato = computed(() =>
  (contratos.value ?? []).map((c) => ({ value: c.id, label: `${c.numero} (${c.unidadeGestora}) · ${c.objeto}${c.vigente ? '' : ' · encerrado'}` })),
)
const opcoesMes = computed(() => (contrato.value?.meses ?? []).map((m) => ({ value: m, label: formatarMes(m) })))

const daqui = computed(() => envios.value.filter((e) => e.contratoId === contrato.value?.id && e.mesReferencia === mes.value))
const notas = computed(() => daqui.value.filter((e) => !e.documento))
const documentos = computed(() => daqui.value.filter((e) => e.documento))
/** Só avisa: não impede enviar a nota. */
const falta = computed(() => {
  const enviados = new Set(documentos.value.filter((e) => e.situacao !== 'DEVOLVIDA').map((e) => e.documentoCodigo))
  if (opcoes.value?.regraDocumentos === 'AO_MENOS_UMA') return enviados.size ? [] : ['ao menos um documento']
  if (opcoes.value?.regraDocumentos !== 'TODAS') return []
  return opcoes.value.documentos.filter((d) => d.codigo !== 'OUTRO' && !enviados.has(d.codigo)).map((d) => d.nome)
})
const incluir = (e: Envio) => (envios.value = [e, ...envios.value])
</script>

<template>
  <section class="q-gutter-y-md">
    <header><h1 class="titulo-pagina">Enviar documentos</h1></header>
    <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>
    <p v-else-if="!contratos || !opcoes" class="texto-secundario">Carregando…</p>
    <p v-else-if="!contratos.length" class="aviso">
      <q-icon name="sym_r_info" />Ainda não há contrato da sua empresa disponível para envio. Fale com a Defensoria.
    </p>
    <template v-else>
      <div class="passo">
        <h2 class="passo__titulo"><span class="passo__numero">1</span>Contrato</h2>
        <SelectPesquisavel :model-value="contrato?.id ?? null" :dense="false" :opcoes="opcoesContrato" rotulo="Escolha o contrato" vazio="Nenhum contrato encontrado" @update:model-value="escolherContrato" />
      </div>

      <div v-if="contrato" class="passo">
        <h2 class="passo__titulo"><span class="passo__numero">2</span>Mês e ano de referência</h2>
        <SelectPesquisavel :key="contrato.id" class="passo__mes" :model-value="mes" :dense="false" :opcoes="opcoesMes" rotulo="Escolha o mês e o ano" vazio="Fora da vigência do contrato" @update:model-value="escolherMes" />
      </div>

      <template v-if="contrato && mes">
        <div class="passo">
          <h2 class="passo__titulo"><span class="passo__numero">3</span>Notas fiscais</h2>
          <ul v-if="notas.length" class="lista"><CartaoEnvio v-for="e in notas" :key="e.id" :envio="e" /></ul>
          <FormularioNota :key="`${contrato.id}-${mes}`" :contrato-id="contrato.id" :mes="mes" :opcoes="opcoes" :primeira="!notas.length" @enviada="incluir" />
        </div>

        <div class="passo">
          <h2 class="passo__titulo"><span class="passo__numero">4</span>Demais documentos</h2>
          <p v-if="falta.length" class="aviso"><q-icon name="sym_r_info" /><span>Falta enviar: {{ falta.join('; ') }}.</span></p>
          <ul v-if="documentos.length" class="lista"><CartaoEnvio v-for="e in documentos" :key="e.id" :envio="e" /></ul>
          <FormularioDocumento :key="`${contrato.id}-${mes}`" :contrato-id="contrato.id" :mes="mes" :opcoes="opcoes" @enviado="incluir" />
        </div>
      </template>
    </template>
  </section>
</template>

<style scoped>
.passo { border: 1px solid var(--grp-borda); border-radius: 8px; padding: 1rem; }
.passo__titulo { display: flex; align-items: center; gap: 0.6rem; font-size: 1.1rem; line-height: 1.75rem; margin: 0 0 0.75rem; }
.passo__numero {
  display: inline-grid; place-items: center; width: 1.75rem; height: 1.75rem; border-radius: 50%;
  background: var(--grp-primario); color: var(--grp-texto-sobre-primario); font-size: 0.9rem;
}
.passo__mes { max-width: 320px; }
.lista { list-style: none; padding: 0; margin: 0 0 1rem; display: grid; gap: 0.5rem; }
</style>
