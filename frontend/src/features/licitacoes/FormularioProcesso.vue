<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ErroApi } from '../../api/cliente'
import { useRegistroAberto } from '../../api/registroAberto'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { useAcesso, useAdministradorGeral } from '../inicio/usuario'
import { opcoes, useUnidadesGestoras } from '../receita/arrecadacao'
import {
  type DadosProcesso,
  dadosDoProcesso,
  encerrado,
  FORMAS,
  mascaraProcesso,
  modalidadesDaForma,
  opcoesPncp,
  type Processo,
  processoVazio,
  rotulos,
  useDominios,
  useSalvarProcesso,
} from './licitacoes'

const props = defineProps<{ processo: Processo | null }>()
const emit = defineEmits<{ salvo: [p: Processo]; cancelar: [] }>()

const unidades = useUnidadesGestoras()
const dominios = useDominios()
const salvar = useSalvarProcesso()
const pode = useAcesso('licitacoes')
const geral = useAdministradorGeral()
const form = reactive<DadosProcesso>(props.processo ? dadosDoProcesso(props.processo) : processoVazio())
const aberto = useRegistroAberto({
  registro: () => props.processo,
  versao: (r) => r.versao,
  dados: dadosDoProcesso,
  preencher: (r) => Object.assign(form, dadosDoProcesso(r)),
  estado: () => form,
})
const erro = ref<string | null>(null)

const editavel = computed(
  () => pode.editar.value && (!props.processo || props.processo.resumo.situacao === 'EM_ANDAMENTO' || (geral.value && encerrado(props.processo))),
)
const opcoesUg = computed(() => opcoes(unidades.data.value, (u) => u.nome))
const modalidades = computed(() =>
  modalidadesDaForma(form.forma, opcoesPncp(dominios.data.value, 'MODALIDADE', form.modalidade)),
)
const presencial = computed(() => form.modoDisputa === 5 || form.modoDisputa === 7)
const contratacaoDireta = computed(() => form.forma !== 'LICITACAO')

watch(
  () => form.forma,
  (f) => {
    if (f === 'DISPENSA') form.modalidade = 8
    else if (f === 'INEXIGIBILIDADE') form.modalidade = 9
    else if (form.modalidade === 8 || form.modalidade === 9) form.modalidade = 6
    form.instrumentoConvocatorio = f === 'LICITACAO' ? 1 : 3
  },
)

async function gravar() {
  erro.value = null
  try {
    const salvo = await salvar.mutateAsync({ id: props.processo?.resumo.id ?? null, versao: aberto.versao.value, dados: form })
    if (props.processo) aberto.gravado(salvo)
    emit('salvo', salvo)
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
  }
}
</script>

<template>
  <q-form class="q-gutter-y-md" @submit.prevent="gravar">
    <fieldset :disabled="!editavel" class="campos">
      <div class="row q-col-gutter-md">
        <SelectPesquisavel v-model="form.unidadeGestoraId" class="col-12 col-md-5" :opcoes="opcoesUg" rotulo="Unidade Gestora *" />
        <q-input
          :model-value="form.processoAdministrativo"
          class="col-6 col-md-3"
          label="Processo administrativo *"
          placeholder="2026/0014587"
          outlined
          dense
          @update:model-value="(v) => (form.processoAdministrativo = mascaraProcesso(String(v ?? '')))"
        />
        <q-select
          v-model="form.forma"
          class="col-6 col-md-4"
          :options="rotulos(FORMAS)"
          label="Forma de contratação *"
          emit-value
          map-options
          outlined
          dense
        />
        <q-input v-model="form.objeto" class="col-12" label="Objeto *" outlined dense counter maxlength="1000" />
        <q-select
          v-model="form.modalidade"
          class="col-12 col-md-4"
          :options="modalidades"
          label="Modalidade (PNCP) *"
          emit-value
          map-options
          outlined
          dense
        />
        <q-select
          v-model="form.instrumentoConvocatorio"
          class="col-12 col-md-4"
          :options="opcoesPncp(dominios.data.value, 'INSTRUMENTO_CONVOCATORIO', form.instrumentoConvocatorio)"
          label="Instrumento convocatório *"
          emit-value
          map-options
          outlined
          dense
        />
        <q-select
          v-model="form.modoDisputa"
          class="col-12 col-md-4"
          :options="opcoesPncp(dominios.data.value, 'MODO_DISPUTA', form.modoDisputa)"
          label="Modo de disputa *"
          emit-value
          map-options
          outlined
          dense
        />
        <q-select
          v-model="form.criterioJulgamento"
          class="col-12 col-md-4"
          :options="opcoesPncp(dominios.data.value, 'CRITERIO_JULGAMENTO', form.criterioJulgamento)"
          label="Critério de julgamento *"
          emit-value
          map-options
          outlined
          dense
        />
        <SelectPesquisavel
          v-model="form.amparoLegal"
          class="col-12 col-md-8"
          :opcoes="opcoesPncp(dominios.data.value, 'AMPARO_LEGAL', form.amparoLegal)"
          rotulo="Amparo legal *"
        />
        <q-input v-model="form.numeroCompra" class="col-6 col-md-3" label="Nº no sistema de compras" hint="Ex.: nº do pregão no Compras.gov.br" outlined dense />
        <q-input
          v-model="form.dataAberturaProposta"
          class="col-6 col-md-3"
          type="datetime-local"
          stack-label
          label="Abertura das propostas"
          outlined
          dense
        />
        <q-input
          v-model="form.dataEncerramentoProposta"
          class="col-6 col-md-3"
          type="datetime-local"
          stack-label
          label="Encerramento das propostas"
          outlined
          dense
        />
        <div class="col-6 col-md-3 row items-center">
          <q-checkbox v-model="form.srp" label="Registro de preços (gera ARP)" />
        </div>
        <q-input
          v-if="presencial"
          v-model="form.justificativaPresencial"
          class="col-12"
          type="textarea"
          autogrow
          label="Justificativa da forma presencial * (Lei 14.133, art. 17, §2º)"
          outlined
        />
        <q-input v-model="form.linkSistemaOrigem" class="col-12 col-md-6" label="Link no sistema de compras" outlined dense />
        <q-input
          v-model="form.agenteContratacao"
          class="col-12 col-md-6"
          :label="contratacaoDireta ? 'Responsável pela contratação' : 'Agente de contratação / pregoeiro'"
          outlined
          dense
        />
        <q-input v-model="form.equipeApoio" class="col-12" label="Equipe de apoio / comissão" outlined dense />
        <q-input v-model="form.informacaoComplementar" class="col-12" type="textarea" autogrow label="Informação complementar (vai ao PNCP)" outlined />
        <q-input
          v-model="form.justificativaForaPca"
          class="col-12"
          type="textarea"
          autogrow
          label="Justificativa para itens fora do PCA"
          hint="Só se a contratação tiver itens que não estão no Plano de Contratações Anual."
          outlined
        />
      </div>
    </fieldset>
    <p v-if="erro" role="alert" class="texto-alerta">{{ erro }}</p>
    <div class="row justify-end q-gutter-sm">
      <q-btn outline color="primary" label="Voltar" @click="emit('cancelar')" />
      <q-btn v-if="editavel" type="submit" unelevated color="primary" icon="sym_r_save" label="Salvar" :loading="salvar.isPending.value" />
    </div>
  </q-form>
</template>

<style scoped>
.campos { border: 0; padding: 0; margin: 0; }
</style>
