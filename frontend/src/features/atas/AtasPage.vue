<script setup lang="ts">
import { colunasOrdenaveis, compararNumeroAno } from '../../componentes/ordenacao'
import { computed, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { formatarDocumento, legendaVencimento, opcoesApoio, useFaixasVencimento, useItensApoio } from '../contratos/contratos'
import SeloVencimento from '../contratos/SeloVencimento.vue'
import { opcoes, useUnidadesGestoras } from '../receita/arrecadacao'
import { formatarData, formatarMoeda } from '../receita/formato'
import {
  type AtaResumo,
  type FiltrosAta,
  filtrosVazios,
  SITUACOES_ATA,
  type SituacaoAta,
  TIPOS_ATA,
  type TipoAta,
  useAtas,
} from './atas'

const router = useRouter()
const unidades = useUnidadesGestoras()
const modalidades = useItensApoio('MODALIDADE')

/** Os filtros só valem quando o usuário clica em Pesquisar. */
const form = reactive<FiltrosAta>(filtrosVazios())
const aplicados = ref<FiltrosAta>(filtrosVazios())
const lista = useAtas(aplicados)

function pesquisar() {
  aplicados.value = JSON.parse(JSON.stringify(form))
}

function limpar() {
  Object.assign(form, filtrosVazios())
  pesquisar()
}

const opcoesUg = computed(() => opcoes(unidades.data.value, (u) => u.nome))
const opcoesTipo = (Object.keys(TIPOS_ATA) as TipoAta[]).map((t) => ({ value: t, label: TIPOS_ATA[t] }))
const opcoesSituacao = (Object.keys(SITUACOES_ATA) as SituacaoAta[]).map((s) => ({ value: s, label: SITUACOES_ATA[s] }))
const opcoesVencimento = [
  { value: '', label: 'Qualquer' },
  { value: 'vigentes', label: 'Vigentes' },
  { value: 'vencidos', label: 'Vencidas' },
  { value: '30', label: 'Vencem em até 30 dias' },
  { value: '120', label: 'Vencem em até 120 dias' },
  { value: '150', label: 'Vencem em até 150 dias' },
]

function abrir(a: AtaResumo) {
  router.push(`/atas/${a.id}`)
}

const faixas = useFaixasVencimento('ATA')
const legenda = computed(() => legendaVencimento(faixas.value))

const colunas = colunasOrdenaveis([
  { name: 'numero', label: 'Número/Ano e processo', field: 'numeroFormatado', align: 'left' as const, sort: compararNumeroAno },
  { name: 'fornecedores', label: 'Fornecedores', field: (a: AtaResumo) => a.fornecedores[0]?.nome, align: 'left' as const },
  { name: 'tipo', label: 'Tipo', field: (a: AtaResumo) => TIPOS_ATA[a.tipo], align: 'left' as const },
  { name: 'situacao', label: 'Status', field: (a: AtaResumo) => SITUACOES_ATA[a.situacao], align: 'left' as const },
  { name: 'itens', label: 'Itens', field: 'quantidadeItens', align: 'right' as const },
  { name: 'valor', label: 'Registrado / pedido', field: 'valorRegistrado', align: 'right' as const },
  { name: 'vigencia', label: 'Vigência', field: 'dataFinal', align: 'left' as const },
])
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between">
      <div>
        <p class="sobretitulo">Atas de Registro de Preço</p>
        <h1 class="titulo-pagina">Pesquisa de ARPs</h1>
      </div>
      <q-btn unelevated color="primary" icon="sym_r_add" label="Nova ARP" to="/atas/nova" />
    </header>

    <q-form class="filtros bg-creme" role="search" aria-label="Filtros de ARPs" @submit.prevent="pesquisar">
      <div class="row q-col-gutter-md">
        <SelectPesquisavel v-model="form.unidadeGestoraId" class="col-12 col-md-4" :opcoes="opcoesUg" rotulo="Unidade Gestora" />
        <q-input v-model="form.fornecedor" class="col-12 col-md-4" label="Fornecedor (nome ou CNPJ/CPF)" outlined dense clearable />
        <div class="col-12 col-md-4 row q-col-gutter-sm">
          <q-input v-model="form.numero" class="col-7" label="Nº da ARP" outlined dense inputmode="numeric" />
          <q-input v-model="form.ano" class="col-5" label="Ano" outlined dense inputmode="numeric" maxlength="4" />
        </div>
        <q-input v-model="form.processo" class="col-12 col-md-4" label="Processo administrativo" outlined dense />
        <q-select
          v-model="form.tipo"
          class="col-6 col-md-2"
          :options="opcoesTipo"
          label="Tipo da ARP"
          emit-value
          map-options
          clearable
          outlined
          dense
        />
        <q-select
          v-model="form.situacao"
          class="col-6 col-md-3"
          :options="opcoesSituacao"
          label="Status da ARP"
          multiple
          emit-value
          map-options
          use-chips
          outlined
          dense
        />
        <q-select
          v-model="form.vencimento"
          class="col-12 col-md-3"
          :options="opcoesVencimento"
          label="Vigência"
          emit-value
          map-options
          outlined
          dense
        />
        <SelectPesquisavel
          v-model="form.modalidadeId"
          class="col-12 col-md-4"
          :opcoes="opcoesApoio(modalidades.data.value, [form.modalidadeId])"
          rotulo="Modalidade"
        />
      </div>
      <div class="row justify-end q-gutter-sm q-mt-sm">
        <q-btn outline color="primary" label="Limpar" @click="limpar" />
        <q-btn type="submit" unelevated color="primary" icon="sym_r_search" label="Pesquisar" />
      </div>
    </q-form>

    <div v-if="legenda.length" class="legenda" aria-label="Legenda do aviso de vencimento">
      <span class="texto-secundario">Legenda:</span>
      <SeloVencimento v-for="[a, texto] in legenda" :key="a" :alerta="a" :dias="0" :rotulo="texto" />
    </div>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="lista.error.value" class="texto-alerta">Não foi possível carregar: {{ lista.error.value.message }}</p>
    <template v-else-if="lista.data.value">
      <p class="texto-secundario q-mb-none" aria-live="polite">
        {{ lista.data.value.length }} ARP(s) encontrada(s), da que vence primeiro para a última.
      </p>
      <p v-if="lista.data.value.length === 0" class="vazio">
        Nenhuma ARP encontrada com esses filtros. Use “Nova ARP” para cadastrar.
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
        <template #body="{ row: a }: { row: AtaResumo }">
          <q-tr class="cursor-pointer" tabindex="0" @click="abrir(a)" @keyup.enter="abrir(a)">
            <q-td>
              <span class="codigo text-weight-bold">{{ a.numeroFormatado }}</span>
              <div class="texto-secundario pequeno">
                UG {{ a.unidadeGestora.codigo }} · Proc. <span class="codigo">{{ a.processoAdministrativo }}</span>
              </div>
            </q-td>
            <q-td class="quebra">
              <div v-for="f in a.fornecedores" :key="f.id">
                {{ f.nome }}
                <div class="texto-secundario pequeno codigo">{{ formatarDocumento(f.documento) }}</div>
              </div>
            </q-td>
            <q-td>{{ TIPOS_ATA[a.tipo] }}</q-td>
            <q-td>{{ SITUACOES_ATA[a.situacao] }}</q-td>
            <q-td class="text-right">{{ a.quantidadeItens }}</q-td>
            <q-td class="text-right codigo">
              {{ formatarMoeda(a.valorRegistrado) }}
              <div class="texto-secundario pequeno">pedido {{ formatarMoeda(a.valorPedido) }}</div>
            </q-td>
            <q-td>
              <div>{{ formatarData(a.dataInicioVigencia) }} a {{ formatarData(a.dataFinal) }}</div>
              <SeloVencimento :alerta="a.alerta" :dias="a.diasParaVencimento" />
            </q-td>
          </q-tr>
        </template>
      </q-table>
    </template>
  </section>
</template>

<style scoped>
.filtros {
  padding: 1rem;
  border-radius: 8px;
  border: 1px solid var(--grp-interface);
}
.legenda { display: flex; flex-wrap: wrap; gap: 0.5rem; align-items: center; font-size: 0.85rem; }
.pequeno { font-size: 0.75rem; font-family: Figtree, sans-serif; }
.quebra { white-space: normal; min-width: 180px; }
.vazio {
  border: 1px dashed var(--grp-interface);
  border-radius: 8px;
  padding: 2rem;
  text-align: center;
  color: var(--grp-texto-secundario);
}
</style>
