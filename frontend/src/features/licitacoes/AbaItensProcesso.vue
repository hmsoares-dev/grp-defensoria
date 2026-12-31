<script setup lang="ts">
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { criarOrdenacao, ordenarLista } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import DialogoBuscaPrecos from './DialogoBuscaPrecos.vue'
import { useAcesso, useAdministradorGeral } from '../inicio/usuario'
import { formatarData, formatarMoeda, formatarPrecoUnitario, hojeIso } from '../receita/formato'
import {
  type Cotacao,
  type DadosCotacao,
  type DadosItemProcesso,
  EXECUCOES,
  FONTES,
  type ItemProcesso,
  METODOS,
  type MetodoCalculo,
  opcoesPncp,
  type Processo,
  rotulos,
  SITUACOES_ITEM,
  TIPOS_ITEM,
  useAcaoProcesso,
  useDominios,
  useItensDisponiveis,
} from './licitacoes'

/** Itens do processo (do PCA ou fora dele) e a pesquisa de preços de cada um (IN SEGES 65/2021). */
const props = defineProps<{ processo: Processo }>()
const $q = useQuasar()
const acao = useAcaoProcesso(() => props.processo.resumo.id)
const dominios = useDominios()
const pode = useAcesso('licitacoes')
const geral = useAdministradorGeral()
const editavel = computed(
  () =>
    pode.editar.value &&
    (geral.value
      ? props.processo.resumo.situacao !== 'SUSPENSA'
      : props.processo.resumo.fase === 'PREPARATORIA' && props.processo.resumo.situacao === 'EM_ANDAMENTO'),
)
const erro = ref<string | null>(null)

/** Alteração: "versao" é a do item ou preço que a pessoa estava vendo. */
const alterar = (caminho: string, versao: string, corpo: unknown) => tentar(() => acao.mutateAsync({ metodo: 'PUT', caminho, versao, corpo }))

const executar = (metodo: 'POST' | 'DELETE', caminho: string, corpo?: unknown) => tentar(() => acao.mutateAsync({ metodo, caminho, corpo }))

async function tentar(fazer: () => Promise<unknown>) {
  erro.value = null
  try {
    await fazer()
    return true
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível concluir.'
    return false
  }
}

// ---------- Itens do PCA ----------
const escolhendo = ref(false)
const disponiveis = useItensDisponiveis(() => (escolhendo.value ? props.processo.resumo.unidadeGestora.id : null))
const selecionados = ref<number[]>([])
const livres = computed(() => (disponiveis.data.value ?? []).filter((i) => i.execucao === 'NAO_INICIADO'))

async function incluirDoPca() {
  if (await executar('POST', '/itens-pca', { itens: selecionados.value })) {
    escolhendo.value = false
    selecionados.value = []
  }
}

// ---------- Item fora do PCA ----------
const dialogoItem = ref(false)
const itemEditado = ref<ItemProcesso | null>(null)
const formItem = reactive<DadosItemProcesso>({
  pcaItemId: null,
  tipo: 'MATERIAL',
  codigoCatalogo: null,
  descricao: '',
  unidadeMedida: 'Unidade',
  quantidade: null,
  criterioJulgamento: null,
  tipoBeneficio: 5,
  orcamentoSigiloso: false,
})

function abrirItem(i: ItemProcesso | null) {
  itemEditado.value = i
  Object.assign(formItem, {
    pcaItemId: i?.pcaItemId ?? null,
    tipo: i?.tipo ?? 'MATERIAL',
    codigoCatalogo: i?.codigoCatalogo ?? null,
    descricao: i?.descricao ?? '',
    unidadeMedida: i?.unidadeMedida ?? 'Unidade',
    quantidade: i?.quantidade ?? null,
    criterioJulgamento: i?.criterioJulgamento ?? props.processo.criterioJulgamento,
    tipoBeneficio: i?.tipoBeneficio ?? 5,
    orcamentoSigiloso: i?.orcamentoSigiloso ?? false,
  })
  dialogoItem.value = true
}

async function gravarItem() {
  const ok = itemEditado.value
    ? await alterar(`/itens/${itemEditado.value.id}`, itemEditado.value.versao, formItem)
    : await executar('POST', '/itens', formItem)
  if (ok) dialogoItem.value = false
}

function excluirItem(i: ItemProcesso) {
  $q.dialog({
    title: `Tirar o item ${i.numeroItem} do processo?`,
    message: 'As cotações dele também são apagadas. Se veio do PCA, o item volta a ficar disponível.',
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Tirar', unelevated: true, color: 'negative' },
  }).onOk(() => executar('DELETE', `/itens/${i.id}`))
}

// ---------- Cotações ----------
const dialogoCotacao = ref(false)
const itemCotacao = ref<ItemProcesso | null>(null)
const cotacaoEditada = ref<Cotacao | null>(null)
const formCot = reactive<DadosCotacao>({
  fonte: 'PAINEL_PRECOS',
  origem: '',
  documento: null,
  dataCotacao: hojeIso(),
  valorUnitario: null,
  referencia: null,
  descartada: false,
  motivoDescarte: null,
})

function abrirCotacao(item: ItemProcesso, c: Cotacao | null) {
  itemCotacao.value = item
  cotacaoEditada.value = c
  Object.assign(formCot, {
    fonte: c?.fonte ?? 'PAINEL_PRECOS',
    origem: c?.origem ?? '',
    documento: c?.documento ?? null,
    dataCotacao: c?.dataCotacao ?? hojeIso(),
    valorUnitario: c?.valorUnitario ?? null,
    referencia: c?.referencia ?? null,
    descartada: c?.descartada ?? false,
    motivoDescarte: c?.motivoDescarte ?? null,
  })
  dialogoCotacao.value = true
}

async function gravarCotacao() {
  const base = `/itens/${itemCotacao.value!.id}/cotacoes`
  const ok = cotacaoEditada.value
    ? await alterar(`${base}/${cotacaoEditada.value.id}`, cotacaoEditada.value.versao, formCot)
    : await executar('POST', base, formCot)
  if (ok) dialogoCotacao.value = false
}

// ---------- Busca de preços ----------
const buscandoPara = ref<ItemProcesso | null>(null)
function precosIncluidos(quantos: number) {
  buscandoPara.value = null
  $q.notify({ type: 'positive', message: quantos === 1 ? 'Preço incluído na pesquisa.' : `${quantos} preços incluídos na pesquisa.` })
}

function excluirCotacao(item: ItemProcesso, c: Cotacao) {
  $q.dialog({
    title: 'Apagar este preço?',
    message: `${c.origem}: ${formatarPrecoUnitario(c.valorUnitario)}. Para manter o registro, prefira “desconsiderar”.`,
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Apagar', unelevated: true, color: 'negative' },
  }).onOk(() => executar('DELETE', `/itens/${item.id}/cotacoes/${c.id}`))
}

function mudarMetodo(item: ItemProcesso, metodo: MetodoCalculo) {
  alterar(`/itens/${item.id}/calculo`, item.versao, { metodo, justificativa: item.justificativaPesquisa })
}

function justificar(item: ItemProcesso) {
  $q.dialog({
    title: 'Justificativa da pesquisa de preços',
    message: 'Explique por que há poucos preços válidos ou outro ponto da pesquisa (IN SEGES 65/2021, art. 6º).',
    prompt: { model: item.justificativaPesquisa ?? '', type: 'textarea', outlined: true },
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Salvar', unelevated: true, color: 'primary' },
  }).onOk((j: string) => alterar(`/itens/${item.id}/calculo`, item.versao, { metodo: item.metodoCalculo, justificativa: j || null }))
}

const total = computed(() => props.processo.itens.reduce((s, i) => s + (i.valorTotalEstimado ?? 0), 0))

// Ordenação pelo cabeçalho dos preços pesquisados (vale para a tabela de cada item)
const ordenacaoCotacoes = criarOrdenacao()
const cotacoesOrdenadas = (cotacoes: Cotacao[]) =>
  ordenarLista(cotacoes, ordenacaoCotacoes, {
    parametro: (c) => FONTES[c.fonte],
    origem: (c) => c.origem,
    data: (c) => c.dataCotacao,
    preco: (c) => c.valorUnitario,
  })
</script>

<template>
  <div class="q-gutter-y-md">
    <p v-if="!editavel && pode.editar.value" class="texto-secundario">
      Itens e pesquisa de preços só mudam na fase preparatória.
    </p>
    <div v-if="editavel" class="row q-gutter-sm">
      <q-btn unelevated color="primary" icon="sym_r_playlist_add" label="Incluir itens do PCA" @click="escolhendo = true" />
      <q-btn outline color="primary" icon="sym_r_add" label="Item fora do PCA" @click="abrirItem(null)" />
    </div>
    <p v-if="erro" role="alert" class="texto-alerta">{{ erro }}</p>

    <p v-if="processo.itens.length === 0" class="texto-secundario">Nenhum item ainda.</p>
    <q-list v-else bordered separator class="rounded-borders">
      <q-expansion-item v-for="i in processo.itens" :key="i.id" :default-opened="processo.itens.length <= 3" header-class="cabeca-item">
        <template #header>
          <q-item-section avatar><strong>{{ i.numeroItem }}</strong></q-item-section>
          <q-item-section>
            <q-item-label>{{ i.descricao }}</q-item-label>
            <q-item-label caption>
              {{ TIPOS_ITEM[i.tipo] }} · {{ i.quantidade.toLocaleString('pt-BR') }} {{ i.unidadeMedida }}
              <template v-if="i.pcaItem"> · {{ i.pcaItem }}</template>
              <template v-else> · fora do PCA</template>
              <template v-if="i.situacao !== 'EM_ANDAMENTO'"> · {{ SITUACOES_ITEM[i.situacao] }}</template>
            </q-item-label>
            <q-item-label v-if="i.pendenciaPesquisa" caption class="texto-alerta">
              <q-icon name="sym_r_warning" /> {{ i.pendenciaPesquisa }}
            </q-item-label>
          </q-item-section>
          <q-item-section side class="text-right">
            <div class="codigo">{{ i.valorUnitarioEstimado != null ? formatarPrecoUnitario(i.valorUnitarioEstimado) : '—' }} / un.</div>
            <div class="texto-secundario codigo">{{ i.valorTotalEstimado != null ? formatarMoeda(i.valorTotalEstimado) : '' }}</div>
          </q-item-section>
        </template>

        <div class="q-pa-md q-gutter-y-sm">
          <div class="row items-center q-gutter-sm">
            <span class="texto-secundario">Preço de referência pela</span>
            <q-btn-toggle
              :model-value="i.metodoCalculo"
              :options="rotulos(METODOS)"
              no-caps
              dense
              unelevated
              toggle-color="primary"
              color="white"
              text-color="primary"
              :disable="!editavel"
              @update:model-value="(m) => mudarMetodo(i, m)"
            />
            <span class="texto-secundario">dos preços válidos</span>
            <q-space />
            <template v-if="editavel">
              <q-btn flat dense no-caps color="primary" icon="sym_r_edit_note" label="Justificativa" @click="justificar(i)" />
              <q-btn flat dense no-caps color="primary" icon="sym_r_edit" label="Alterar item" @click="abrirItem(i)" />
              <q-btn flat dense no-caps color="primary" icon="sym_r_delete" label="Tirar do processo" @click="excluirItem(i)" />
            </template>
          </div>
          <p v-if="i.justificativaPesquisa" class="texto-secundario q-mb-none">Justificativa: {{ i.justificativaPesquisa }}</p>

          <q-markup-table flat bordered dense class="tabela-grp">
            <thead>
              <tr>
                <ThOrdenavel :ordenacao="ordenacaoCotacoes" chave="parametro">Parâmetro (art. 5º)</ThOrdenavel>
                <ThOrdenavel :ordenacao="ordenacaoCotacoes" chave="origem">Origem</ThOrdenavel>
                <ThOrdenavel :ordenacao="ordenacaoCotacoes" chave="data">Data</ThOrdenavel>
                <ThOrdenavel :ordenacao="ordenacaoCotacoes" chave="preco" alinhar="right">Preço unitário</ThOrdenavel>
                <th class="text-left">Observação</th>
                <th v-if="editavel" />
              </tr>
            </thead>
            <tbody>
              <tr v-if="i.cotacoes.length === 0">
                <td colspan="6" class="texto-secundario">Nenhum preço pesquisado. A IN 65/2021 pede ao menos 3, de preferência dos parâmetros I e II.</td>
              </tr>
              <tr v-for="c in cotacoesOrdenadas(i.cotacoes)" :key="c.id" :class="{ descartada: c.descartada || c.antiga }">
                <td>{{ FONTES[c.fonte] }}</td>
                <td class="quebra">
                  {{ c.origem }}
                  <div v-if="c.documento" class="texto-secundario">{{ c.documento }}</div>
                </td>
                <td>{{ formatarData(c.dataCotacao) }}</td>
                <td class="text-right codigo">{{ formatarPrecoUnitario(c.valorUnitario) }}</td>
                <td class="quebra">
                  <q-badge v-if="c.descartada" color="grey-7" label="desconsiderado" />
                  <q-badge v-else-if="c.antiga" color="grey-7" label="fora do prazo de validade" />
                  <q-badge v-else-if="c.destoa" color="warning" text-color="black" :label="`destoa dos demais (mais de ${processo.foraDaMedia.toLocaleString('pt-BR')}% da mediana)`" />
                  <div v-if="c.motivoDescarte" class="texto-secundario">{{ c.motivoDescarte }}</div>
                </td>
                <td v-if="editavel" class="text-right">
                  <q-btn flat dense round size="sm" color="primary" icon="sym_r_edit" aria-label="Alterar preço" @click="abrirCotacao(i, c)" />
                  <q-btn flat dense round size="sm" color="primary" icon="sym_r_delete" aria-label="Apagar preço" @click="excluirCotacao(i, c)" />
                </td>
              </tr>
            </tbody>
          </q-markup-table>
          <template v-if="editavel">
            <q-btn outline no-caps color="primary" icon="sym_r_travel_explore" label="Buscar preços pagos por outros órgãos" @click="buscandoPara = i" />
            <q-btn flat no-caps color="primary" icon="sym_r_add" label="Incluir preço pesquisado" @click="abrirCotacao(i, null)" />
          </template>
        </div>
      </q-expansion-item>
    </q-list>
    <div class="text-right text-weight-bold">Valor estimado da contratação: {{ formatarMoeda(total) }}</div>

    <q-dialog :model-value="!!buscandoPara" @update:model-value="buscandoPara = null">
      <DialogoBuscaPrecos v-if="buscandoPara" :processo-id="processo.resumo.id" :item="buscandoPara" @fechar="buscandoPara = null" @incluidos="precosIncluidos" />
    </q-dialog>

    <!-- Escolher itens do PCA -->
    <q-dialog v-model="escolhendo">
      <q-card style="min-width: min(860px, 95vw)">
        <q-card-section>
          <div class="text-h6">Itens do PCA ainda sem processo</div>
          <div class="texto-secundario">UG {{ processo.resumo.unidadeGestora.codigo }}</div>
        </q-card-section>
        <q-card-section style="max-height: 60vh; overflow: auto">
          <p v-if="disponiveis.isPending.value" class="texto-secundario">Carregando…</p>
          <p v-else-if="livres.length === 0" class="texto-secundario">Nenhum item livre no PCA desta UG.</p>
          <q-list v-else separator>
            <q-item v-for="d in livres" :key="d.id" tag="label" dense>
              <q-item-section avatar><q-checkbox v-model="selecionados" :val="d.id" /></q-item-section>
              <q-item-section>
                <q-item-label>PCA {{ d.pcaAno }} · item {{ d.numeroItem }} · {{ d.descricao }}</q-item-label>
                <q-item-label caption>
                  {{ d.categoria }} · {{ d.quantidade.toLocaleString('pt-BR') }} {{ d.unidadeFornecimento }} · {{ formatarMoeda(d.valorTotal) }}
                  <template v-if="d.unidadeRequisitante"> · {{ d.unidadeRequisitante }}</template> · {{ EXECUCOES[d.execucao] }}
                </q-item-label>
              </q-item-section>
            </q-item>
          </q-list>
        </q-card-section>
        <q-card-actions align="right">
          <q-btn v-close-popup outline color="primary" label="Cancelar" />
          <q-btn unelevated color="primary" :label="`Incluir ${selecionados.length} item(ns)`" :disable="!selecionados.length" @click="incluirDoPca" />
        </q-card-actions>
      </q-card>
    </q-dialog>

    <!-- Item -->
    <q-dialog v-model="dialogoItem">
      <q-card style="min-width: min(760px, 95vw)">
        <q-card-section><div class="text-h6">{{ itemEditado ? `Item ${itemEditado.numeroItem}` : 'Item fora do PCA' }}</div></q-card-section>
        <q-card-section>
          <div class="row q-col-gutter-sm">
            <q-select v-model="formItem.tipo" class="col-6 col-md-3" :options="rotulos(TIPOS_ITEM)" label="Tipo" emit-value map-options outlined dense />
            <q-input v-model="formItem.codigoCatalogo" class="col-6 col-md-3" label="CATMAT/CATSER" outlined dense />
            <q-input v-model="formItem.unidadeMedida" class="col-6 col-md-3" label="Unidade *" outlined dense />
            <q-input v-model.number="formItem.quantidade" class="col-6 col-md-3" type="number" step="any" label="Quantidade *" outlined dense />
            <q-input v-model="formItem.descricao" class="col-12" label="Descrição *" outlined dense />
            <q-select
              v-model="formItem.criterioJulgamento"
              class="col-12 col-md-6"
              :options="opcoesPncp(dominios.data.value, 'CRITERIO_JULGAMENTO', formItem.criterioJulgamento)"
              label="Critério de julgamento"
              emit-value
              map-options
              outlined
              dense
            />
            <q-select
              v-model="formItem.tipoBeneficio"
              class="col-12 col-md-6"
              :options="opcoesPncp(dominios.data.value, 'TIPO_BENEFICIO', formItem.tipoBeneficio)"
              label="Benefício ME/EPP"
              emit-value
              map-options
              outlined
              dense
            />
            <q-checkbox v-model="formItem.orcamentoSigiloso" class="col-12" label="Orçamento sigiloso (Lei 14.133, art. 24)" />
          </div>
          <p v-if="erro" role="alert" class="texto-alerta q-mt-sm">{{ erro }}</p>
        </q-card-section>
        <q-card-actions align="right">
          <q-btn v-close-popup outline color="primary" label="Cancelar" />
          <q-btn unelevated color="primary" label="Salvar" :loading="acao.isPending.value" @click="gravarItem" />
        </q-card-actions>
      </q-card>
    </q-dialog>

    <!-- Cotação -->
    <q-dialog v-model="dialogoCotacao">
      <q-card style="min-width: min(720px, 95vw)">
        <q-card-section>
          <div class="text-h6">{{ cotacaoEditada ? 'Alterar preço' : 'Novo preço pesquisado' }}</div>
          <div class="texto-secundario">Item {{ itemCotacao?.numeroItem }} · {{ itemCotacao?.descricao }}</div>
        </q-card-section>
        <q-card-section>
          <div class="row q-col-gutter-sm">
            <q-select v-model="formCot.fonte" class="col-12" :options="rotulos(FONTES)" label="Parâmetro *" emit-value map-options outlined dense />
            <q-input v-model="formCot.origem" class="col-12 col-md-8" label="Origem (órgão, fornecedor, site) *" outlined dense />
            <q-input v-model="formCot.documento" class="col-12 col-md-4" label="CNPJ ou CPF" outlined dense />
            <q-input v-model="formCot.dataCotacao" class="col-6 col-md-4" type="date" stack-label label="Data do preço *" outlined dense />
            <q-input v-model.number="formCot.valorUnitario" class="col-6 col-md-4" type="number" step="0.0001" label="Preço unitário *" outlined dense />
            <q-input v-model="formCot.referencia" class="col-12 col-md-4" label="Link ou referência" outlined dense />
            <q-checkbox v-model="formCot.descartada" class="col-12" label="Desconsiderar este preço no cálculo" />
            <q-input
              v-if="formCot.descartada"
              v-model="formCot.motivoDescarte"
              class="col-12"
              label="Motivo (ex.: inexequível ou excessivo) *"
              outlined
              dense
            />
          </div>
          <p v-if="erro" role="alert" class="texto-alerta q-mt-sm">{{ erro }}</p>
        </q-card-section>
        <q-card-actions align="right">
          <q-btn v-close-popup outline color="primary" label="Cancelar" />
          <q-btn unelevated color="primary" label="Salvar" :loading="acao.isPending.value" @click="gravarCotacao" />
        </q-card-actions>
      </q-card>
    </q-dialog>
  </div>
</template>

<style scoped>
.quebra { white-space: normal; }
.descartada { opacity: 0.6; }
</style>
