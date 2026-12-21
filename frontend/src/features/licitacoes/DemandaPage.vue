<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ErroApi } from '../../api/cliente'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { useAcesso } from '../inicio/usuario'
import { opcoes, useUnidadesGestoras } from '../receita/arrecadacao'
import { formatarData, formatarMoeda } from '../receita/formato'
import {
  type DadosDemanda,
  dadosDaDemanda,
  type Decisao,
  demandaVazia,
  itemVazio,
  opcoesPncp,
  PRIORIDADES,
  rotulos,
  SITUACOES_DEMANDA,
  TIPOS_ITEM,
  totalItens,
  useAcaoDemanda,
  useDemanda,
  useDominios,
  useSalvarDemanda,
} from './licitacoes'

const props = defineProps<{ id?: number | null }>()
const router = useRouter()
const $q = useQuasar()

const demandaId = computed(() => props.id ?? null)
const consulta = useDemanda(demandaId)
const demanda = computed(() => consulta.data.value ?? null)
const unidades = useUnidadesGestoras()
const dominios = useDominios()
const salvar = useSalvarDemanda()
const acao = useAcaoDemanda()
const demandas = useAcesso('licitacoes.demandas')
const pca = useAcesso('licitacoes.pca')

const form = reactive<DadosDemanda>(demandaVazia(new Date().getFullYear() + 1))
const erro = ref<string | null>(null)
const aviso = ref<string | null>(null)

watch(
  demanda,
  (d) => {
    if (d) Object.assign(form, dadosDaDemanda(d))
  },
  { immediate: true },
)

const editavel = computed(
  () => demandas.editar.value && (!demanda.value || ['RASCUNHO', 'DEVOLVIDA'].includes(demanda.value.situacao)),
)
const total = computed(() => totalItens(form.itens))
const opcoesUg = computed(() => opcoes(unidades.data.value, (u) => u.nome))
const opcoesCategoria = computed(() => opcoesPncp(dominios.data.value, 'CATEGORIA_ITEM_PCA', form.categoriaPca))

async function gravar() {
  erro.value = null
  try {
    const d = await salvar.mutateAsync({ id: demandaId.value, dados: form })
    if (!demandaId.value) {
      router.push(`/licitacoes/demandas/${d.id}`)
      return
    }
    aviso.value = `Demanda ${d.numeroAno} salva.`
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
  }
}

async function executar(tipo: 'envio' | 'analise' | 'excluir', corpo?: unknown, sucesso?: string) {
  erro.value = null
  try {
    await acao.mutateAsync({ id: demandaId.value!, acao: tipo, corpo })
    if (tipo === 'excluir') router.push('/licitacoes/demandas')
    else aviso.value = sucesso ?? null
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível concluir.'
  }
}

function enviar() {
  $q.dialog({
    title: 'Enviar para análise?',
    message: 'Depois de enviada, a demanda não pode ser alterada, a não ser que seja devolvida para ajuste.',
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Enviar', unelevated: true, color: 'primary' },
  }).onOk(() => executar('envio', undefined, 'Demanda enviada para análise do setor de planejamento.'))
}

const textos: Record<Decisao, { titulo: string; ok: string; sucesso: string }> = {
  INCLUIR_NO_PCA: { titulo: 'Incluir no PCA', ok: 'Incluir', sucesso: 'Demanda incluída no PCA do ano.' },
  DEVOLVER: { titulo: 'Devolver para ajuste', ok: 'Devolver', sucesso: 'Demanda devolvida à Unidade.' },
  REJEITAR: { titulo: 'Rejeitar demanda', ok: 'Rejeitar', sucesso: 'Demanda rejeitada.' },
}

function analisar(decisao: Decisao) {
  const t = textos[decisao]
  $q.dialog({
    title: t.titulo,
    message: decisao === 'INCLUIR_NO_PCA' ? 'Parecer (opcional):' : 'Explique o motivo para a Unidade:',
    prompt: { model: '', type: 'textarea', outlined: true },
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: t.ok, unelevated: true, color: decisao === 'REJEITAR' ? 'negative' : 'primary' },
  }).onOk((parecer: string) => executar('analise', { decisao, parecer: parecer || null }, t.sucesso))
}

function excluir() {
  $q.dialog({
    title: 'Excluir demanda?',
    message: 'Só é possível enquanto ela for rascunho.',
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(() => executar('excluir'))
}
</script>

<template>
  <section class="q-gutter-y-md">
    <header>
      <q-btn flat dense no-caps color="primary" icon="sym_r_arrow_back" label="Voltar para as demandas" to="/licitacoes/demandas" />
      <p class="sobretitulo q-mt-sm">Planejamento e Licitações · Documento de Formalização da Demanda</p>
      <div class="row items-center justify-between">
        <h1 class="titulo-pagina">{{ demanda ? `Demanda ${demanda.numeroAno}` : 'Nova demanda' }}</h1>
        <q-chip v-if="demanda" color="primary" text-color="white">{{ SITUACOES_DEMANDA[demanda.situacao] }}</q-chip>
      </div>
    </header>

    <p v-if="id && consulta.isPending.value" class="texto-secundario">Carregando…</p>
    <template v-else>
      <div v-if="demanda?.parecerAnalise" class="cabecalho bg-creme">
        <span class="texto-secundario">Análise de {{ demanda.analisadaPor }}:</span> {{ demanda.parecerAnalise }}
      </div>
      <p v-if="aviso" role="status" class="aviso"><q-icon name="sym_r_check_circle" />{{ aviso }}</p>
      <p v-if="erro" role="alert" class="texto-alerta">{{ erro }}</p>

      <q-form class="q-gutter-y-md" @submit.prevent="gravar">
        <fieldset :disabled="!editavel" class="campos">
          <div class="row q-col-gutter-md">
            <SelectPesquisavel v-model="form.unidadeGestoraId" class="col-12 col-md-5" :opcoes="opcoesUg" rotulo="Unidade Gestora *" />
            <q-input v-model.number="form.ano" class="col-6 col-md-2" type="number" label="Ano do PCA *" outlined dense />
            <q-input v-model="form.unidadeRequisitante" class="col-12 col-md-5" label="Unidade requisitante *" outlined dense />
            <q-input v-model="form.responsavel" class="col-12 col-md-4" label="Responsável pela demanda *" outlined dense />
            <q-select
              v-model="form.categoriaPca"
              class="col-12 col-md-4"
              :options="opcoesCategoria"
              label="Categoria (PNCP) *"
              emit-value
              map-options
              outlined
              dense
            />
            <q-input v-model="form.dataDesejada" class="col-6 col-md-2" type="date" stack-label label="Precisa até *" outlined dense />
            <q-select
              v-model="form.prioridade"
              class="col-6 col-md-2"
              :options="rotulos(PRIORIDADES)"
              label="Prioridade"
              emit-value
              map-options
              outlined
              dense
            />
            <q-input v-model="form.objeto" class="col-12" label="Objeto (o que precisa) *" outlined dense counter maxlength="500" />
            <q-input
              v-model="form.justificativa"
              class="col-12"
              type="textarea"
              autogrow
              label="Justificativa da necessidade *"
              hint="Por que a Unidade precisa disso (Lei 14.133, art. 18, I)."
              outlined
            />
            <q-input
              v-model="form.contratacaoVigente"
              class="col-12"
              label="Contrato ou ARP vigente para o mesmo objeto (se houver)"
              outlined
              dense
            />
          </div>

          <h2 class="subtitulo q-mt-lg">Itens</h2>
          <div v-for="(item, i) in form.itens" :key="i" class="item row q-col-gutter-sm items-start">
            <q-select
              v-model="item.tipo"
              class="col-6 col-md-2"
              :options="rotulos(TIPOS_ITEM)"
              label="Tipo"
              emit-value
              map-options
              outlined
              dense
            />
            <q-input v-model="item.codigoCatalogo" class="col-6 col-md-2" label="Código CATMAT/CATSER" outlined dense />
            <q-input v-model="item.descricao" class="col-12 col-md-4" label="Descrição *" outlined dense />
            <q-input v-model="item.unidadeFornecimento" class="col-4 col-md-1" label="Unidade *" outlined dense />
            <q-input v-model.number="item.quantidade" class="col-4 col-md-1" type="number" step="any" label="Qtde *" outlined dense />
            <q-input v-model.number="item.valorUnitario" class="col-4 col-md-1" type="number" step="0.01" label="R$ unit. *" outlined dense />
            <div class="col-12 col-md-1 row items-center justify-end">
              <q-btn
                v-if="editavel && form.itens.length > 1"
                flat
                round
                dense
                color="primary"
                icon="sym_r_delete"
                :aria-label="`Remover item ${i + 1}`"
                @click="form.itens.splice(i, 1)"
              />
            </div>
          </div>
          <div class="row items-center justify-between q-mt-sm">
            <q-btn v-if="editavel" flat no-caps color="primary" icon="sym_r_add" label="Adicionar item" @click="form.itens.push(itemVazio())" />
            <span class="text-weight-bold">Valor estimado da demanda: {{ formatarMoeda(total) }}</span>
          </div>
        </fieldset>

        <div class="row justify-end q-gutter-sm">
          <q-btn v-if="demanda && demanda.situacao === 'RASCUNHO' && demandas.completo.value" flat no-caps color="primary" icon="sym_r_delete" label="Excluir" @click="excluir" />
          <q-btn v-if="editavel" type="submit" outline color="primary" icon="sym_r_save" label="Salvar" :loading="salvar.isPending.value" />
          <q-btn
            v-if="editavel && demanda"
            unelevated
            color="primary"
            icon="sym_r_send"
            label="Enviar para análise"
            :loading="acao.isPending.value"
            @click="enviar"
          />
        </div>
      </q-form>

      <div v-if="demanda && demanda.situacao === 'ENVIADA' && pca.editar.value" class="analise bg-creme">
        <h2 class="subtitulo">Análise do setor de planejamento</h2>
        <p class="texto-secundario">
          Enviada em {{ formatarData(demanda.enviadaEm!.slice(0, 10)) }}. Ao incluir, cada item vira um item do PCA {{ demanda.ano }} da UG.
        </p>
        <div class="row q-gutter-sm">
          <q-btn unelevated color="primary" icon="sym_r_playlist_add_check" label="Incluir no PCA" @click="analisar('INCLUIR_NO_PCA')" />
          <q-btn outline color="primary" icon="sym_r_undo" label="Devolver para ajuste" @click="analisar('DEVOLVER')" />
          <q-btn flat color="negative" icon="sym_r_block" label="Rejeitar" @click="analisar('REJEITAR')" />
        </div>
      </div>
    </template>
  </section>
</template>

<style scoped>
.cabecalho { padding: 0.75rem 1rem; border-radius: 8px; border-left: 4px solid var(--grp-interface); }
.campos { border: 0; padding: 0; margin: 0; }
.item { border-bottom: 1px dashed var(--grp-interface); padding-bottom: 0.5rem; margin-bottom: 0.5rem; }
.analise { padding: 1rem; border-radius: 8px; border: 1px solid var(--grp-interface); }
.subtitulo { font-size: 1.1rem; font-weight: 600; margin: 0 0 0.5rem; color: var(--q-primary); }
</style>
