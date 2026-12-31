<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ErroApi, getJson } from '../../api/cliente'
import { formatarDocumento } from '../../componentes/documento'
import { useOrdenacao } from '../../componentes/ordenacao'
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import CampoPdm from '../pca/CampoPdm.vue'
import { formatarData, formatarPrecoUnitario } from '../receita/formato'
import { cotacaoDoPreco, type ItemProcesso, mediana, type PrecoPublico, type ResultadoPrecos, useAcaoProcesso } from './licitacoes'

/** Procura preços já pagos por outros órgãos no Compras.gov.br. Só entra na pesquisa o que a pessoa marcar. */
const props = defineProps<{ processoId: number; item: ItemProcesso }>()
const emit = defineEmits<{ fechar: []; incluidos: [quantos: number] }>()
const acao = useAcaoProcesso(() => props.processoId)

const servico = props.item.tipo === 'SERVICO'
const por = ref<'ITEM' | 'PDM'>(!servico && !props.item.codigoCatalogo && props.item.pdmCodigo ? 'PDM' : 'ITEM')
const codigo = ref(props.item.codigoCatalogo ?? '')
const pdmCodigo = ref<string | null>(props.item.pdmCodigo)
const pdmNome = ref<string | null>(props.item.pdmNome)

const resultado = ref<ResultadoPrecos | null>(null)
const marcados = ref<string[]>([])
const unidade = ref<string | null>(null)
const termo = ref<string | null>(null)
const buscando = ref(false)
const erro = ref<string | null>(null)

/** Muda a cada busca e a cada troca de código: uma resposta atrasada, de outro código, é ignorada. */
let consulta = 0
function limpar() {
  consulta++
  resultado.value = null
  marcados.value = []
  unidade.value = null
  buscando.value = false
  erro.value = null
}
watch([por, codigo, pdmCodigo], limpar)

async function buscar(brasil = false) {
  const c = (por.value === 'PDM' ? pdmCodigo.value : codigo.value)?.trim() ?? ''
  limpar()
  const minha = consulta
  if (!/^\d{1,10}$/.test(c)) return void (erro.value = por.value === 'PDM' ? 'Escolha o PDM.' : 'Informe o código, só com números.')
  buscando.value = true
  try {
    const r = await getJson<ResultadoPrecos>(
      `/licitacoes/processos/${props.processoId}/itens/${props.item.id}/precos-publicos?por=${por.value}&codigo=${c}${brasil ? '&brasil=true' : ''}`,
    )
    if (minha === consulta) resultado.value = r
  } catch (e) {
    if (minha === consulta) erro.value = e instanceof ErroApi ? e.message : 'Não foi possível buscar os preços.'
  } finally {
    if (minha === consulta) buscando.value = false
  }
}

const unidades = computed(() => [...new Set(resultado.value?.precos.map((p) => p.unidade ?? 'Não informada'))].sort())
const filtrados = computed(() => {
  const t = termo.value?.trim().toLowerCase()
  return resultado.value?.precos.filter(
    (p) =>
      (!unidade.value || (p.unidade ?? 'Não informada') === unidade.value) &&
      (!t || [p.orgao, p.descricao, p.marca, p.fornecedor, p.uf].some((v) => v?.toLowerCase().includes(t))),
  )
})
const { linhas, ordenacao } = useOrdenacao(() => filtrados.value, {
  data: (p) => p.data,
  orgao: (p) => p.orgao,
  descricao: (p) => p.descricao,
  unidade: (p) => p.unidade,
  quantidade: (p) => p.quantidade,
  preco: (p) => p.valorUnitario,
})

const escolhidos = computed<PrecoPublico[]>(() => resultado.value?.precos.filter((p) => marcados.value.includes(p.referencia)) ?? [])
const unidadesMisturadas = computed(() => new Set(escolhidos.value.map((p) => p.unidade)).size > 1)

async function incluir() {
  erro.value = null
  try {
    await acao.mutateAsync({ metodo: 'POST', caminho: `/itens/${props.item.id}/cotacoes/lote`, corpo: escolhidos.value.map(cotacaoDoPreco) })
    emit('incluidos', escolhidos.value.length)
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível incluir os preços.'
  }
}
</script>

<template>
  <q-card class="dialogo" role="dialog" aria-labelledby="titulo-busca-precos">
    <q-card-section>
      <h2 id="titulo-busca-precos" class="titulo-dialogo">Buscar preços pagos por outros órgãos</h2>
      <p class="texto-secundario q-my-none">Item {{ item.numeroItem }}: {{ item.descricao }}. Unidade pedida: <strong>{{ item.unidadeMedida }}</strong>.</p>
    </q-card-section>
    <q-card-section class="q-pt-none corpo">
      <q-form class="row q-col-gutter-sm items-start" @submit.prevent="buscar()">
        <div v-if="!servico" class="col-12">
          <q-radio v-model="por" val="ITEM" color="primary" label="Pelo código do item (CATMAT)" />
          <q-radio v-model="por" val="PDM" color="primary" label="Por todos os itens do mesmo PDM" />
        </div>
        <q-input v-if="por === 'ITEM'" v-model="codigo" class="col-12 col-sm-5" :label="servico ? 'Código do serviço (CATSER)' : 'Código do item (CATMAT)'" inputmode="numeric" maxlength="10" outlined dense />
        <CampoPdm v-else v-model:codigo="pdmCodigo" v-model:nome="pdmNome" class="col-12 col-sm-8" />
        <div class="col-auto"><q-btn type="submit" unelevated color="primary" icon="sym_r_search" label="Buscar" :loading="buscando" /></div>
      </q-form>

      <p v-if="buscando" role="status" class="texto-secundario q-mt-md">Consultando o Compras.gov.br. Pode levar até um minuto…</p>
      <template v-if="resultado">
        <p role="status" class="q-mt-md q-mb-sm">
          <template v-if="resultado.precos.length">
            {{ resultado.precos.length < resultado.total ? `${resultado.precos.length} preços recentes, de ${resultado.total.toLocaleString('pt-BR')} encontrados` : `${resultado.precos.length} preço(s) encontrado(s)` }}
          </template>
          <template v-else>Nenhum preço encontrado</template>
          {{ resultado.brasil ? 'no Brasil' : 'em São Paulo' }}, em compras desde {{ formatarData(resultado.desde) }}.
          <q-btn v-if="!resultado.brasil && resultado.podeAmpliar" flat dense no-caps color="primary" label="Procurar no Brasil todo" @click="buscar(true)" />
        </p>
        <template v-if="resultado.precos.length">
          <div class="row q-col-gutter-sm q-mb-sm">
            <q-select v-model="unidade" class="col-12 col-sm-4" :options="unidades" label="Só esta unidade de fornecimento" outlined dense clearable clear-icon="sym_r_close" />
            <q-input v-model="termo" class="col-12 col-sm-8" label="Filtrar por órgão, descrição, marca, fornecedor ou UF" outlined dense clearable clear-icon="sym_r_close" />
          </div>
          <q-markup-table flat bordered dense class="tabela-grp tabela">
            <thead>
              <tr>
                <th><span class="sr-only">Escolher</span></th>
                <ThOrdenavel :ordenacao="ordenacao" chave="data">Data</ThOrdenavel>
                <ThOrdenavel :ordenacao="ordenacao" chave="orgao">Órgão e fornecedor</ThOrdenavel>
                <ThOrdenavel :ordenacao="ordenacao" chave="descricao">Descrição</ThOrdenavel>
                <ThOrdenavel :ordenacao="ordenacao" chave="unidade">Unidade</ThOrdenavel>
                <ThOrdenavel :ordenacao="ordenacao" chave="quantidade" alinhar="right">Quantidade</ThOrdenavel>
                <ThOrdenavel :ordenacao="ordenacao" chave="preco" alinhar="right">Preço unitário</ThOrdenavel>
              </tr>
            </thead>
            <tbody>
              <tr v-if="!linhas.length"><td colspan="7" class="texto-secundario">Nenhum preço com esse filtro.</td></tr>
              <tr v-for="p in linhas" :key="p.referencia">
                <td>
                  <q-icon v-if="p.incluido" name="sym_r_check" color="positive" size="20px"><q-tooltip>Já está na pesquisa</q-tooltip></q-icon>
                  <q-checkbox v-else v-model="marcados" :val="p.referencia" dense :aria-label="`Escolher ${formatarPrecoUnitario(p.valorUnitario)}, ${p.orgao}`" />
                </td>
                <td>{{ formatarData(p.data) }}</td>
                <td class="quebra">
                  {{ p.orgao }}<template v-if="p.uf"> ({{ p.uf }})</template>
                  <div v-if="p.fornecedor" class="texto-secundario">{{ p.fornecedor }}<template v-if="p.documento">, {{ formatarDocumento(p.documento) }}</template></div>
                  <div v-if="p.incluido" class="texto-secundario">Já está na pesquisa</div>
                </td>
                <td class="quebra descricao"><div class="limite" :title="p.descricao ?? undefined">{{ p.descricao ?? '—' }}</div><div v-if="p.marca" class="texto-secundario">Marca: {{ p.marca }}</div></td>
                <td class="quebra">{{ p.unidade ?? '—' }}</td>
                <td class="text-right codigo">{{ p.quantidade?.toLocaleString('pt-BR') ?? '—' }}</td>
                <td class="text-right codigo">{{ formatarPrecoUnitario(p.valorUnitario) }}</td>
              </tr>
            </tbody>
          </q-markup-table>
        </template>
      </template>
      <p v-if="unidadesMisturadas" role="alert" class="aviso aviso--alerta q-mt-md q-mb-none">
        <q-icon name="sym_r_warning" />Os preços marcados têm unidades diferentes, como caixa e unidade. Só compare preços da mesma unidade.
      </p>
      <p v-if="erro" role="alert" class="aviso aviso--alerta q-mt-md q-mb-none"><q-icon name="sym_r_error" />{{ erro }}</p>
    </q-card-section>
    <q-card-actions align="right">
      <span v-if="escolhidos.length" class="texto-secundario q-mr-md">Mediana dos marcados: <strong class="codigo">{{ formatarPrecoUnitario(mediana(escolhidos.map((p) => p.valorUnitario))) }}</strong></span>
      <q-btn outline color="primary" label="Fechar" @click="emit('fechar')" />
      <q-btn unelevated color="primary" :disable="!escolhidos.length" :loading="acao.isPending.value" :label="escolhidos.length ? `Incluir ${escolhidos.length} preço(s) na pesquisa` : 'Incluir na pesquisa'" @click="incluir" />
    </q-card-actions>
  </q-card>
</template>

<style scoped>
.dialogo { width: 1100px; max-width: 96vw; }
.corpo { max-height: 70vh; overflow-y: auto; }
.quebra { white-space: normal; min-width: 120px; }
.descricao { min-width: 220px; }
.limite { display: -webkit-box; -webkit-line-clamp: 3; -webkit-box-orient: vertical; overflow: hidden; }
</style>
