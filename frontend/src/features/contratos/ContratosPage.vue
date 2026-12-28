<script setup lang="ts">
import { colunasOrdenaveis, compararNumeroAno } from '../../componentes/ordenacao'
import { computed, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { opcoes, useUnidadesGestoras } from '../receita/arrecadacao'
import { formatarData, formatarMoeda, MESES } from '../receita/formato'
import {
  type ContratoResumo,
  type FiltrosContrato,
  filtrosVazios,
  formatarDocumento,
  legendaVencimento,
  opcoesApoio,
  SITUACOES_CONTRATO,
  type SituacaoContrato,
  useContratos,
  useFaixasVencimento,
  useItensApoio,
} from './contratos'
import SeloVencimento from './SeloVencimento.vue'

const router = useRouter()
const unidades = useUnidadesGestoras()
const classificacoes = useItensApoio('CLASSIFICACAO')
const modalidades = useItensApoio('MODALIDADE')
const centros = useItensApoio('CENTRO_CUSTO')

/** O formulário de filtros só vale quando o usuário clica em Pesquisar. */
const form = reactive<FiltrosContrato>(filtrosVazios())
const aplicados = ref<FiltrosContrato>(filtrosVazios())
const lista = useContratos(aplicados)

function pesquisar() {
  aplicados.value = JSON.parse(JSON.stringify(form))
}

function limpar() {
  Object.assign(form, filtrosVazios())
  pesquisar()
}

const opcoesUg = computed(() => opcoes(unidades.data.value, (u) => u.nome))
const opcoesSituacao = (Object.keys(SITUACOES_CONTRATO) as SituacaoContrato[]).map((s) => ({
  value: s,
  label: SITUACOES_CONTRATO[s],
}))
const opcoesVencimento = [
  { value: '', label: 'Qualquer' },
  { value: 'vencidos', label: 'Vencidos' },
  ...['15', '30', '60', '90', '120', '150', '180', '360'].map((d) => ({ value: d, label: `Vencem em até ${d} dias` })),
]
const opcoesGarantia = [
  { value: '', label: 'Qualquer' },
  { value: 'VENCIDA', label: 'Garantia vencida' },
  ...['30', '60', '90', '120', '150'].map((d) => ({ value: d, label: `Garantia vence em até ${d} dias` })),
  { value: 'TERMINA_ANTES_DO_CONTRATO', label: 'Garantia termina antes do contrato' },
  { value: 'SEM_VALIDADE', label: 'Garantia sem data de validade' },
]
const opcoesMes = MESES.map((m, i) => ({ value: i + 1, label: m }))

function abrir(c: ContratoResumo) {
  router.push(`/contratos/${c.id}`)
}

const faixas = useFaixasVencimento('CONTRATO')
const legenda = computed(() => legendaVencimento(faixas.value))

const colunas = colunasOrdenaveis([
  { name: 'numero', label: 'Número/Ano e processo', field: 'numeroFormatado', align: 'left' as const, sort: compararNumeroAno },
  { name: 'fornecedores', label: 'Fornecedores', field: (c: ContratoResumo) => c.fornecedores[0]?.nome, align: 'left' as const },
  { name: 'classificacao', label: 'Classificação', field: (c: ContratoResumo) => c.classificacao?.descricao, align: 'left' as const },
  { name: 'situacao', label: 'Status', field: (c: ContratoResumo) => SITUACOES_CONTRATO[c.situacao], align: 'left' as const },
  { name: 'vigencia', label: 'Vigência', field: 'dataFinalAtual', align: 'left' as const },
  { name: 'valor', label: 'Valor atualizado', field: 'valorAtual', align: 'right' as const },
  { name: 'centros', label: 'Centros de custo', field: (c: ContratoResumo) => c.centrosCusto.map((x) => x.descricao).join(', '), align: 'left' as const },
])
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between">
      <div>
        <p class="sobretitulo">Contratos</p>
        <h1 class="titulo-pagina">Pesquisa de contratos</h1>
      </div>
      <q-btn unelevated color="primary" icon="sym_r_add" label="Novo contrato" to="/contratos/novo" />
    </header>

    <q-form class="filtros bg-creme" role="search" aria-label="Filtros de contratos" @submit.prevent="pesquisar">
      <div class="row q-col-gutter-md">
        <SelectPesquisavel v-model="form.unidadeGestoraId" class="col-12 col-md-4" :opcoes="opcoesUg" rotulo="Unidade Gestora" />
        <q-input v-model="form.fornecedor" class="col-12 col-md-4" label="Fornecedor (nome ou CNPJ/CPF)" outlined dense clearable />
        <div class="col-12 col-md-4 row q-col-gutter-sm">
          <q-input v-model="form.numero" class="col-7" label="Nº do contrato" outlined dense inputmode="numeric" />
          <q-input v-model="form.ano" class="col-5" label="Ano" outlined dense inputmode="numeric" maxlength="4" />
        </div>
        <q-input v-model="form.processo" class="col-12 col-md-4" label="Processo administrativo" placeholder="Ex.: 2026/0014587" outlined dense />
        <q-select
          v-model="form.situacao"
          class="col-12 col-md-4"
          :options="opcoesSituacao"
          label="Status do contrato"
          multiple
          emit-value
          map-options
          use-chips
          outlined
          dense
        />
        <q-select
          v-model="form.vencimento"
          class="col-12 col-md-4"
          :options="opcoesVencimento"
          label="Vigência (dias para vencimento)"
          emit-value
          map-options
          outlined
          dense
        />
        <q-select
          v-model="form.garantia"
          class="col-12 col-md-4"
          :options="opcoesGarantia"
          label="Garantia"
          emit-value
          map-options
          outlined
          dense
        />
        <SelectPesquisavel
          v-model="form.classificacaoId"
          class="col-12 col-md-4"
          :opcoes="opcoesApoio(classificacoes.data.value, [form.classificacaoId])"
          rotulo="Classificação da despesa"
        />
        <SelectPesquisavel
          v-model="form.modalidadeId"
          class="col-12 col-md-4"
          :opcoes="opcoesApoio(modalidades.data.value, [form.modalidadeId])"
          rotulo="Modalidade"
        />
        <SelectPesquisavel
          v-model="form.centroCustoId"
          class="col-12 col-md-4"
          :opcoes="opcoesApoio(centros.data.value, [form.centroCustoId])"
          rotulo="Centro de custo"
          vazio="Nenhum centro de custo cadastrado"
        />
        <q-select
          v-model="form.mesReajuste"
          class="col-12 col-md-4"
          :options="opcoesMes"
          label="Mês de reajuste"
          emit-value
          map-options
          clearable
          outlined
          dense
        />
      </div>
      <div class="row justify-end q-gutter-sm q-mt-sm">
        <q-btn outline color="primary" label="Limpar" @click="limpar" />
        <q-btn type="submit" unelevated color="primary" icon="sym_r_search" label="Pesquisar" />
      </div>
    </q-form>

    <div v-if="legenda.length" class="legenda" aria-label="Legenda do aviso de vencimento">
      <span class="texto-secundario">Vigência do contrato:</span>
      <SeloVencimento v-for="[a, texto] in legenda" :key="a" :alerta="a" :dias="0" :rotulo="texto" />
    </div>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="lista.error.value" class="texto-alerta">Não foi possível carregar: {{ lista.error.value.message }}</p>
    <template v-else-if="lista.data.value">
      <p class="texto-secundario q-mb-none" aria-live="polite">
        {{ lista.data.value.length }} contrato(s) encontrado(s), do que vence primeiro para o último.
      </p>
      <p v-if="lista.data.value.length === 0" class="vazio">
        Nenhum contrato encontrado com esses filtros. Use “Novo contrato” para cadastrar.
      </p>
      <q-table
        v-else
        class="tabela-grp"
        flat
        bordered
        dense
        :rows="lista.data.value"
        :columns="colunas"
        row-key="id"
        :pagination="{ rowsPerPage: 15 }"
        :rows-per-page-options="[15, 30, 50, 0]"
        rows-per-page-label="Linhas por página"
      >
        <template #body="{ row: c }: { row: ContratoResumo }">
          <q-tr class="cursor-pointer" tabindex="0" @click="abrir(c)" @keyup.enter="abrir(c)">
            <q-td>
              <span class="codigo text-weight-bold">{{ c.numeroFormatado }}</span>
              <div class="texto-secundario pequeno">
                UG {{ c.unidadeGestora.codigo }} · Proc. <span class="codigo">{{ c.processoAdministrativo }}</span>
              </div>
            </q-td>
            <q-td class="quebra">
              <div v-for="f in c.fornecedores" :key="f.id">
                {{ f.nome }}
                <div class="texto-secundario pequeno codigo">{{ formatarDocumento(f.documento) }}</div>
              </div>
            </q-td>
            <q-td>{{ c.classificacao?.descricao ?? '—' }}</q-td>
            <q-td>{{ SITUACOES_CONTRATO[c.situacao] }}</q-td>
            <q-td>
              <div>{{ formatarData(c.dataInicioVigencia) }} a {{ formatarData(c.dataFinalAtual) }}</div>
              <SeloVencimento :alerta="c.alerta" :dias="c.diasParaVencimento" />
              <div v-if="c.garantia" class="pequeno garantia">
                <span class="texto-secundario">
                  Garantia {{ c.garantia.validade ? `até ${formatarData(c.garantia.validade)}` : 'sem data de validade' }}
                </span>
                <SeloVencimento :alerta="c.garantia.alerta" :dias="c.garantia.diasParaVencimento ?? 0" />
              </div>
            </q-td>
            <q-td class="text-right codigo">
              {{ formatarMoeda(c.valorAtual) }}
              <div v-if="c.valorAtual !== c.valorOriginal" class="texto-secundario valor-original">original {{ formatarMoeda(c.valorOriginal) }}</div>
            </q-td>
            <q-td class="quebra">{{ c.centrosCusto.map((x) => x.descricao).join(', ') || '—' }}</q-td>
          </q-tr>
        </template>
      </q-table>
    </template>
  </section>
</template>

<style scoped>
.valor-original { font-family: var(--grp-letra); font-size: 0.75rem; }
.filtros {
  padding: 1rem;
  border-radius: 8px;
  border: 1px solid var(--grp-interface);
}
.legenda { display: flex; flex-wrap: wrap; gap: 0.5rem; align-items: center; font-size: 0.85rem; }
.pequeno { font-size: 0.75rem; }
.garantia { display: flex; flex-direction: column; align-items: flex-start; gap: 0.1rem; margin-top: 0.2rem; }
.quebra { white-space: normal; min-width: 180px; }
.vazio {
  border: 1px dashed var(--grp-interface);
  border-radius: 8px;
  padding: 2rem;
  text-align: center;
  color: var(--grp-texto-secundario);
}
</style>
