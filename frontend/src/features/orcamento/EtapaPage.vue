<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { useEhAdministrador, useUsuarioAtual } from '../inicio/usuario'
import { opcoes, useUnidadesGestoras } from '../receita/arrecadacao'
import { formatarMoeda } from '../receita/formato'
import ArquivosProposta from './ArquivosProposta.vue'
import DialogoProposta from './DialogoProposta.vue'
import { useLoas } from './orcamento'
import { ETAPAS, type EtapaCadastro, type LinhaProposta, listaExercicios, useComparacaoPropostas } from './propostas'

/** Cadastro de uma etapa: Lei Orçamentária > POS ou > PLOA. */
const props = defineProps<{ etapa: EtapaCadastro; exercicioInicial?: number }>()

const TEXTOS = {
  pos: {
    titulo: 'POS · Proposta Orçamentária Setorial',
    explicacao: 'Valores que a Defensoria propôs para cada dotação.',
    referencia: null,
  },
  ploa: {
    titulo: 'PLOA · Projeto da LOA',
    explicacao: 'Valores que o Governo enviou à ALESP para cada dotação. A coluna POS ajuda a conferir o que mudou.',
    referencia: 'pos' as const,
  },
}
const texto = computed(() => TEXTOS[props.etapa])
const sigla = computed(() => ETAPAS.find((e) => e.chave === props.etapa)!.sigla)
const cor = computed(() => ETAPAS.find((e) => e.chave === props.etapa)!.cor)

const loas = useLoas()
const exercicio = ref<number | null>(props.exercicioInicial ?? null)
const exercicios = computed(() => listaExercicios((loas.data.value ?? []).map((l) => l.exercicio), exercicio.value))
watch(
  () => loas.data.value,
  (lista) => {
    if (exercicio.value === null && lista) exercicio.value = lista[0]?.exercicio ?? new Date().getFullYear() + 1
  },
  { immediate: true },
)

const comparacao = useComparacaoPropostas(exercicio)
const dados = computed(() => comparacao.data.value)

const usuario = useUsuarioAtual()
const podeAlterar = computed(() => (usuario.data.value?.perfis ?? []).some((p) => p === 'GESTOR' || p === 'ADMINISTRADOR'))
const ehAdministrador = useEhAdministrador()
const aba = ref<'valores' | 'arquivos'>('valores')

const unidades = useUnidadesGestoras()
const opcoesUg = computed(() => opcoes(unidades.data.value, (u) => u.nome))
const ugFiltro = ref<number | null>(null)
const soComValor = ref(false)
const linhas = computed(() =>
  (dados.value?.linhas ?? []).filter(
    (l) => (!ugFiltro.value || l.unidadeGestora.id === ugFiltro.value) && (!soComValor.value || l[props.etapa] !== null),
  ),
)
const comValor = computed(() => linhas.value.filter((l) => l[props.etapa] !== null))
const total = computed(() => comValor.value.reduce((s, l) => s + (l[props.etapa] ?? 0), 0))
const totalReferencia = computed(() => {
  const r = texto.value.referencia
  return r ? linhas.value.reduce((s, l) => s + (l[r] ?? 0), 0) : 0
})

const numero = new Intl.NumberFormat('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
const valor = (v: number | null) => (v === null ? '—' : numero.format(v))

const colunas = computed(() => [
  { name: 'ug', label: 'UG', field: (l: LinhaProposta) => l.unidadeGestora.codigo, align: 'left' as const },
  { name: 'pt', label: 'Programa de trabalho', field: 'programaTrabalho', align: 'left' as const },
  { name: 'natureza', label: 'Natureza', field: (l: LinhaProposta) => l.natureza.codigo, align: 'left' as const },
  { name: 'fonte', label: 'Fonte', field: (l: LinhaProposta) => l.fonte.codigo, align: 'left' as const },
  ...(texto.value.referencia ? [{ name: 'referencia', label: 'POS', field: 'pos', align: 'right' as const }] : []),
  { name: 'valor', label: sigla.value, field: props.etapa, align: 'right' as const },
])

const dialogo = ref(false)
const linhaEditada = ref<LinhaProposta | null>(null)
const aviso = ref<string | null>(null)
function abrir(l: LinhaProposta | null) {
  if (!podeAlterar.value) return
  linhaEditada.value = l
  dialogo.value = true
}
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between q-col-gutter-md">
      <div>
        <p class="sobretitulo">Orçamento · Lei Orçamentária</p>
        <h1 class="titulo-pagina">{{ texto.titulo }}</h1>
      </div>
      <div class="row q-gutter-sm items-center">
        <q-select v-model="exercicio" :options="exercicios" label="Exercício" outlined dense style="min-width: 140px" />
        <q-btn
          v-if="ehAdministrador"
          unelevated
          color="primary"
          icon="sym_r_upload_file"
          :label="etapa === 'pos' ? 'Importar PDF ou Excel' : 'Importar PDF'"
          :to="`/orcamento/${etapa}/importar${exercicio ? `?exercicio=${exercicio}` : ''}`"
        />
        <q-btn
          v-if="exercicio"
          outline
          color="primary"
          icon="sym_r_compare"
          label="Comparar POS, PLOA e LOA"
          :to="`/orcamento/propostas?exercicio=${exercicio}`"
        />
      </div>
    </header>

    <q-tabs v-model="aba" align="left" dense no-caps active-color="primary" indicator-color="primary" class="abas">
      <q-tab name="valores" icon="sym_r_table" label="Valores" />
      <q-tab name="arquivos" icon="sym_r_attach_file" :label="`Arquivos da ${sigla}`" />
    </q-tabs>

    <ArquivosProposta v-if="aba === 'arquivos' && exercicio" :exercicio="exercicio" :etapa="etapa" />

    <template v-if="aba === 'valores'">
    <p class="texto-secundario q-mb-none">
      {{ texto.explicacao }} As dotações da LOA e as já lançadas na outra etapa aparecem na lista para facilitar.
      <template v-if="podeAlterar">Clique numa linha para informar o valor; use "Adicionar dotação" para uma que ainda não está na lista.</template>
      "—" = não informado.
    </p>

    <p v-if="comparacao.isPending.value && exercicio" class="texto-secundario">Carregando…</p>
    <p v-else-if="comparacao.error.value" class="texto-alerta">Não foi possível carregar: {{ comparacao.error.value.message }}</p>

    <template v-else-if="dados">
      <div class="row">
        <div class="col-12 col-md-6">
          <div class="total" :style="{ borderLeftColor: cor }">
            <p class="rotulo">Total da {{ sigla }} {{ exercicio }}</p>
            <p class="valor codigo">{{ formatarMoeda(total) }}</p>
            <p class="nota">{{ comValor.length }} de {{ linhas.length }} dotações com valor</p>
          </div>
        </div>
      </div>

      <p v-if="aviso" role="status" class="aviso"><q-icon name="sym_r_check_circle" class="icone-interface" />{{ aviso }}</p>

      <div class="row items-center justify-between q-col-gutter-md">
        <SelectPesquisavel v-model="ugFiltro" class="col-12 col-md-5" rotulo="Filtrar por Unidade Gestora" :opcoes="opcoesUg" />
        <q-toggle v-model="soComValor" class="col-12 col-md" :label="`Mostrar só dotações com ${sigla}`" />
        <div v-if="podeAlterar" class="col-auto">
          <q-btn unelevated color="primary" icon="sym_r_add" label="Adicionar dotação" @click="abrir(null)" />
        </div>
      </div>

      <p v-if="!linhas.length" class="vazio">
        Nenhuma dotação {{ soComValor ? `com ${sigla} ` : '' }}em {{ exercicio }}.
        <template v-if="podeAlterar"> Use "Adicionar dotação" para começar.</template>
      </p>
      <q-table
        v-else
        class="tabela-grp"
        flat
        bordered
        dense
        :rows="linhas"
        :columns="colunas"
        :row-key="(l: LinhaProposta) => `${l.unidadeGestora.id}-${l.programaTrabalho}-${l.natureza.id}-${l.fonte.id}`"
        :pagination="{ rowsPerPage: 0 }"
        hide-bottom
      >
        <template #body="{ row: l }: { row: LinhaProposta }">
          <q-tr :class="{ 'cursor-pointer': podeAlterar }" :tabindex="podeAlterar ? 0 : -1" @click="abrir(l)" @keyup.enter="abrir(l)">
            <q-td class="codigo" :title="l.unidadeGestora.descricao">{{ l.unidadeGestora.codigo }}</q-td>
            <q-td :title="l.acao.descricao">
              <span class="codigo">{{ l.programaTrabalho }}</span>
              <div class="detalhe">{{ l.acao.descricao }}</div>
            </q-td>
            <q-td :title="l.natureza.descricao">
              <span class="codigo">{{ l.natureza.codigo }}</span>
              <div class="detalhe">{{ l.natureza.descricao }}</div>
            </q-td>
            <q-td class="codigo" :title="l.fonte.descricao">{{ l.fonte.codigo }}</q-td>
            <q-td v-if="texto.referencia" class="text-right codigo texto-secundario">{{ valor(l[texto.referencia]) }}</q-td>
            <q-td class="text-right codigo text-weight-bold">{{ valor(l[etapa]) }}</q-td>
          </q-tr>
        </template>
        <template #bottom-row>
          <q-tr class="linha-total">
            <q-td colspan="4">Total ({{ linhas.length }} dotações)</q-td>
            <q-td v-if="texto.referencia" class="text-right codigo">{{ valor(totalReferencia) }}</q-td>
            <q-td class="text-right codigo">{{ valor(total) }}</q-td>
          </q-tr>
        </template>
      </q-table>
    </template>
    </template>

    <DialogoProposta v-if="exercicio" v-model="dialogo" :exercicio="exercicio" :linha="linhaEditada" :etapa="etapa" @salvo="aviso = $event" />
  </section>
</template>

<style scoped>
.total {
  border: 1px solid var(--grp-borda);
  border-left: 4px solid var(--grp-interface);
  border-radius: 8px;
  padding: 0.75rem 1rem;
  background: var(--grp-fundo);
  height: 100%;
}
.total .rotulo { font-size: 0.8rem; color: var(--grp-texto-secundario); margin: 0; }
.total .valor { font-size: 1.3rem; font-weight: 700; margin: 0; color: var(--grp-primario); }
.total .nota { font-size: 0.78rem; color: var(--grp-texto-secundario); margin: 0; }
.detalhe {
  font-size: 0.75rem;
  color: var(--grp-texto-secundario);
  max-width: 220px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.linha-total td { font-weight: 700; border-top: 2px solid var(--grp-interface); background: var(--grp-fundo-creme); }
.abas { border-bottom: 1px solid var(--grp-borda); }
.vazio {
  border: 1px dashed var(--grp-interface);
  border-radius: 8px;
  padding: 2rem;
  text-align: center;
  color: var(--grp-texto-secundario);
}
</style>
