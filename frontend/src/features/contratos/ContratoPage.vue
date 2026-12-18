<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { formatarData, formatarMoeda } from '../receita/formato'
import AbaAditivos from './AbaAditivos.vue'
import AbaAnexos from './AbaAnexos.vue'
import AbaExecucao from './AbaExecucao.vue'
import AbaResponsaveis from './AbaResponsaveis.vue'
import { useAta, useVincularContrato } from '../atas/atas'
import { type Contrato, type DadosContrato, SITUACOES_CONTRATO, useContrato } from './contratos'
import FormularioContrato from './FormularioContrato.vue'
import SeloVencimento from './SeloVencimento.vue'

/** Sem id: novo contrato (só a aba Contrato). Com id: contrato existente com todas as abas. */
const props = defineProps<{ id?: number | null }>()
const router = useRouter()

const contratoId = computed(() => props.id ?? null)
const consulta = useContrato(contratoId)
const contrato = computed(() => consulta.data.value ?? null)
const aba = ref<'contrato' | 'aditivos' | 'execucao' | 'responsaveis' | 'anexos'>('contrato')
const aviso = ref<string | null>(null)

/** Novo contrato aberto a partir de uma Ata de Registro de Preço (?ata=id): já vem preenchido e fica vinculado. */
const ataOrigemId = computed(() => (!props.id && router.currentRoute.value.query.ata ? Number(router.currentRoute.value.query.ata) : null))
const ataOrigem = useAta(ataOrigemId)
const vincular = useVincularContrato(() => ataOrigemId.value ?? 0)
const inicial = computed<Partial<DadosContrato> | null>(() => {
  const a = ataOrigem.data.value
  if (!a) return null
  return {
    unidadeGestoraId: a.unidadeGestora.id,
    processoAdministrativo: a.processoAdministrativo,
    objeto: a.objeto,
    formaContratacao: a.formaContratacao,
    modalidadeId: a.modalidade?.id ?? null,
    numeroLicitacao: a.numeroLicitacao,
    fundamentacaoId: a.fundamentacao?.id ?? null,
    dispositivoLegalId: a.dispositivoLegal?.id ?? null,
    fornecedorIds: a.fornecedores.length === 1 ? [a.fornecedores[0]!.id] : [],
  }
})

async function salvo(c: Contrato) {
  if (!props.id) {
    if (ataOrigemId.value) {
      await vincular.mutateAsync(c.id).catch(() => undefined)
    }
    router.push({ path: `/contratos/${c.id}`, query: { salvo: '1' } })
    return
  }
  aviso.value = `Contrato ${c.numeroFormatado} salvo.`
}

if (router.currentRoute.value.query.salvo === '1') {
  aviso.value = 'Contrato cadastrado. Agora você pode incluir aditivos, empenhos, gestores/fiscais e anexos.'
}
</script>

<template>
  <section class="q-gutter-y-md">
    <header>
      <q-btn flat dense no-caps color="primary" icon="sym_r_arrow_back" label="Voltar para a pesquisa" to="/contratos" />
      <p class="sobretitulo q-mt-sm">Contratos</p>
      <h1 class="titulo-pagina">
        {{ id ? (contrato ? `Contrato ${contrato.numeroFormatado}` : 'Contrato') : 'Novo contrato' }}
      </h1>
    </header>

    <p v-if="id && consulta.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="id && consulta.error.value" class="texto-alerta">
      Não foi possível carregar: {{ consulta.error.value.message }}
    </p>

    <template v-else>
      <div v-if="contrato" class="cabecalho-contrato bg-creme">
        <div><span class="texto-secundario">Processo</span> <span class="codigo">{{ contrato.processoAdministrativo }}</span></div>
        <div><span class="texto-secundario">Status</span> {{ SITUACOES_CONTRATO[contrato.situacao] }}</div>
        <div>
          <span class="texto-secundario">Vigência</span> {{ formatarData(contrato.dataInicioVigencia) }} a
          {{ formatarData(contrato.dataFinalAtual) }}
          <span v-if="contrato.dataFinalAtual !== contrato.dataFinal" class="texto-secundario">(prorrogada)</span>
          <SeloVencimento :alerta="contrato.alerta" :dias="contrato.diasParaVencimento" />
        </div>
        <div><span class="texto-secundario">Valor original</span> {{ formatarMoeda(contrato.valorOriginal) }}</div>
        <div v-if="contrato.valorAtual !== contrato.valorOriginal">
          <span class="texto-secundario">Valor atualizado</span> <strong>{{ formatarMoeda(contrato.valorAtual) }}</strong>
        </div>
        <div class="col-12 objeto"><span class="texto-secundario">Objeto</span> {{ contrato.objeto }}</div>
      </div>

      <p v-if="aviso" role="status" class="aviso"><q-icon name="sym_r_check_circle" />{{ aviso }}</p>

      <q-tabs v-model="aba" align="left" no-caps active-color="primary" indicator-color="primary" class="abas">
        <q-tab name="contrato" icon="sym_r_description" label="Contrato" />
        <q-tab name="aditivos" icon="sym_r_post_add" label="Aditivos e reajustes" :disable="!contrato" />
        <q-tab name="execucao" icon="sym_r_payments" label="Execução financeira" :disable="!contrato" />
        <q-tab name="responsaveis" icon="sym_r_badge" label="Gestores e fiscais" :disable="!contrato" />
        <q-tab name="anexos" icon="sym_r_attach_file" label="Anexos" :disable="!contrato" />
      </q-tabs>
      <p v-if="!contrato" class="texto-secundario q-mt-sm">
        Salve o contrato para incluir aditivos, empenhos, gestores/fiscais e anexos.
      </p>

      <q-tab-panels v-model="aba" animated keep-alive>
        <q-tab-panel name="contrato" class="q-px-none q-pt-lg">
          <p v-if="ataOrigem.data.value" class="aviso q-mb-md">
            <q-icon name="sym_r_inventory_2" />Contrato a partir da ARP {{ ataOrigem.data.value.numeroFormatado }}: os dados
            da ata já vêm preenchidos e o contrato fica vinculado a ela ao salvar.
          </p>
          <FormularioContrato
            v-if="!ataOrigemId || ataOrigem.data.value"
            :key="contrato?.id ?? `novo-${ataOrigemId ?? ''}`"
            :contrato="contrato"
            :inicial="inicial"
            @salvo="salvo"
            @cancelar="router.push('/contratos')"
          />
          <p v-if="contrato" class="texto-secundario q-mt-md">
            Cadastrado por {{ contrato.criadoPor }} em {{ formatarData(contrato.criadoEm.slice(0, 10)) }}
            <template v-if="contrato.alteradoEm && contrato.alteradoEm.slice(0, 19) !== contrato.criadoEm.slice(0, 19)">
              · alterado por {{ contrato.alteradoPor }} em {{ formatarData(contrato.alteradoEm.slice(0, 10)) }}
            </template>
          </p>
        </q-tab-panel>
        <q-tab-panel v-if="contrato" name="aditivos" class="q-px-none q-pt-lg">
          <AbaAditivos :contrato="contrato" />
        </q-tab-panel>
        <q-tab-panel v-if="contrato" name="execucao" class="q-px-none q-pt-lg">
          <AbaExecucao :contrato="contrato" />
        </q-tab-panel>
        <q-tab-panel v-if="contrato" name="responsaveis" class="q-px-none q-pt-lg">
          <AbaResponsaveis :contrato-id="contrato.id" />
        </q-tab-panel>
        <q-tab-panel v-if="contrato" name="anexos" class="q-px-none q-pt-lg">
          <AbaAnexos :contrato-id="contrato.id" />
        </q-tab-panel>
      </q-tab-panels>
    </template>
  </section>
</template>

<style scoped>
.cabecalho-contrato {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem 2rem;
  padding: 0.75rem 1rem;
  border-radius: 8px;
  border-left: 4px solid var(--grp-interface);
}
.objeto { flex-basis: 100%; }
.abas { border-bottom: 1px solid var(--grp-interface); }
</style>
