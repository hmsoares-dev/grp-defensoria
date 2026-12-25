<script setup lang="ts">
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { computed, reactive, ref } from 'vue'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { useAcesso, useAdministradorGeral } from '../inicio/usuario'
import DialogoAlteracao from './DialogoAlteracao.vue'
import DialogoExclusao from './DialogoExclusao.vue'
import DialogoMovimento from './DialogoMovimento.vue'
import {
  type Arrecadacao,
  type Filtro,
  competenciaMovimento,
  nomeMovimento,
  opcoes,
  type PaginaMovimentos,
  SITUACOES,
  textoNatureza,
  TIPOS_DOCUMENTO,
  TIPOS_LANCAMENTO,
  useFontes,
  useNaturezas,
  usePesquisaArrecadacoes,
  usePesquisaMovimentos,
  useUnidadesGestoras,
} from './arrecadacao'
import { formatarData, formatarMoeda, MESES } from './formato'

defineProps<{ salvo?: boolean }>()

function primeiroDiaDoMes() {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-01`
}

const filtroInicial = (): Filtro => ({
  tipo: null,
  unidadeGestoraId: null,
  inicio: primeiroDiaDoMes(),
  fim: null,
  naturezaId: null,
  fonteId: null,
  situacao: null,
  pagina: 0,
})

const rascunho = reactive<Filtro>(filtroInicial())
const filtro = ref<Filtro>(filtroInicial())
/** Lista à vista: o que entrou ou o que saiu (estornos, restituições e deduções) no período. */
const lista = ref<'receitas' | 'movimentos'>('receitas')
const movimentando = ref<Arrecadacao | null>(null)
const registrado = ref<string | null>(null)
const excluindo = ref<Arrecadacao | null>(null)
const alterando = ref<Arrecadacao | null>(null)
const alteradaAgora = ref(false)
const excluidaAgora = ref(false)
/** Quem só consulta não vê os botões de incluir e estornar. */
const podeEditar = useAcesso('receita').editar
/** Excluir lançamento é a tarefa "Exclusão de lançamentos" do perfil de acesso. */
const podeExcluirLancamento = useAcesso('receita.exclusao').completo
const geral = useAdministradorGeral()

const unidades = useUnidadesGestoras()
const naturezas = useNaturezas()
const fontes = useFontes()
const pesquisa = usePesquisaArrecadacoes(filtro)
const saidas = usePesquisaMovimentos(filtro, () => lista.value === 'movimentos')

const opcoesUg = computed(() => opcoes(unidades.data.value, (u) => u.nome))
const opcoesNatureza = computed(() => opcoes(naturezas.data.value, (n) => n.descricao))
const opcoesFonte = computed(() => opcoes(fontes.data.value, (f) => f.descricao))
const opcoesTipo = Object.entries(TIPOS_LANCAMENTO).map(([value, label]) => ({ value, label }))
const opcoesSituacao = Object.entries(SITUACOES)
  .filter(([value]) => value !== 'EXCLUIDA')
  .map(([value, label]) => ({ value, label }))

const pagina = computed(() => pesquisa.data.value)
const totalPaginas = computed(() => {
  const p = lista.value === 'receitas' ? pagina.value : saidas.data.value
  return p ? Math.max(1, Math.ceil(p.total / p.tamanho)) : 1
})
const paginaAtual = computed({
  get: () => filtro.value.pagina + 1,
  set: (n: number) => (filtro.value = { ...filtro.value, pagina: n - 1 }),
})

function trocarLista(nova: 'receitas' | 'movimentos') {
  lista.value = nova
  filtro.value = { ...filtro.value, pagina: 0 }
}

function pesquisar() {
  filtro.value = { ...rascunho, pagina: 0 }
}

function limpar() {
  Object.assign(rascunho, filtroInicial())
  filtro.value = filtroInicial()
}

const colunas = colunasOrdenaveis([
  { name: 'credito', label: 'Crédito', field: 'dataCredito', align: 'left' as const },
  { name: 'competencia', label: 'Comp.', field: 'competencia', align: 'left' as const },
  { name: 'ug', label: 'UG', field: (a: Arrecadacao) => a.unidadeGestora.codigo, align: 'left' as const },
  { name: 'natureza', label: 'Natureza', field: (a: Arrecadacao) => textoNatureza(a), align: 'left' as const },
  { name: 'fonte', label: 'Fonte', field: (a: Arrecadacao) => a.fonte.codigo, align: 'left' as const },
  { name: 'documento', label: 'Documento', field: 'numeroDocumento', align: 'left' as const },
  { name: 'valor', label: 'Recebido', field: 'valor', align: 'right' as const },
  { name: 'liquido', label: 'Líquido', field: 'valorLiquido', align: 'right' as const },
  { name: 'situacao', label: 'Situação', field: (a: Arrecadacao) => SITUACOES[a.situacao], align: 'left' as const },
  { name: 'acoes', label: 'Ações', field: 'id', align: 'right' as const, headerClasses: 'sr-only' },
])

type Saida = PaginaMovimentos['itens'][number]
const colunasSaidas = colunasOrdenaveis([
  { name: 'data', label: 'Data', field: (s: Saida) => s.movimento.data, align: 'left' as const },
  { name: 'competencia', label: 'Comp.', field: (s: Saida) => s.movimento.competencia, align: 'left' as const },
  { name: 'tipo', label: 'Tipo', field: (s: Saida) => nomeMovimento(s.movimento.tipo, s.lancamento.tipo), align: 'left' as const },
  { name: 'credito', label: 'Crédito de', field: (s: Saida) => s.lancamento.dataCredito, align: 'left' as const },
  { name: 'ug', label: 'UG', field: (s: Saida) => s.lancamento.unidadeGestora.codigo, align: 'left' as const },
  { name: 'natureza', label: 'Natureza', field: (s: Saida) => textoNatureza(s.lancamento), align: 'left' as const },
  { name: 'fonte', label: 'Fonte', field: (s: Saida) => s.lancamento.fonte.codigo, align: 'left' as const },
  { name: 'motivo', label: 'Motivo', field: (s: Saida) => s.movimento.motivo, align: 'left' as const },
  { name: 'valor', label: 'Valor', field: (s: Saida) => s.movimento.valor, align: 'right' as const },
])
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between">
      <div>
        <p class="sobretitulo">Execução</p>
        <h1 class="titulo-pagina">Receitas arrecadadas</h1>
      </div>
      <div class="row q-gutter-sm">
        <q-btn outline color="primary" icon="sym_r_edit_calendar" label="Previsão de Receita" to="/previsoes/cadastro" />
        <q-btn v-if="podeEditar" unelevated color="primary" icon="sym_r_add" label="Nova receita" to="/receitas/nova" />
      </div>
    </header>

    <p v-if="salvo && !registrado" role="status" class="aviso"><q-icon name="sym_r_check_circle" class="icone-interface" />Receita salva.</p>
    <p v-if="alteradaAgora" role="status" class="aviso"><q-icon name="sym_r_check_circle" class="icone-interface" />Receita alterada.</p>
    <p v-if="excluidaAgora" role="status" class="aviso">
      <q-icon name="sym_r_check_circle" class="icone-interface" />Lançamento excluído. Ele continua no
      <router-link to="/receitas/exclusoes">Histórico de exclusões</router-link>.
    </p>

    <p v-if="registrado" role="status" class="aviso">
      <q-icon name="sym_r_check_circle" class="icone-interface" />Registrado: {{ registrado }}.
    </p>

    <q-form class="filtro bg-creme q-pa-md" @submit.prevent="pesquisar">
      <div class="row q-col-gutter-md">
        <SelectPesquisavel v-model="rascunho.unidadeGestoraId" class="col-12 col-md-4" rotulo="Unidade Gestora" :opcoes="opcoesUg" bg-color="white" />
        <q-input v-model="rascunho.inicio" class="col-6 col-md-2" type="date" label="Período de" stack-label outlined dense bg-color="white" />
        <q-input v-model="rascunho.fim" class="col-6 col-md-2" type="date" label="até" stack-label outlined dense bg-color="white" />
        <q-select
          v-model="rascunho.tipo"
          class="col-12 col-sm-6 col-md-2"
          :options="opcoesTipo"
          label="Tipo"
          emit-value
          map-options
          outlined
          dense
          clearable
          clear-icon="sym_r_close"
          bg-color="white"
        />
        <q-select
          v-model="rascunho.situacao"
          class="col-12 col-sm-6 col-md-2"
          :options="opcoesSituacao"
          label="Situação"
          emit-value
          map-options
          outlined
          dense
          clearable
          clear-icon="sym_r_close"
          bg-color="white"
        />
        <SelectPesquisavel v-model="rascunho.naturezaId" class="col-12 col-md-4" rotulo="Natureza de receita" :opcoes="opcoesNatureza" bg-color="white" />
        <SelectPesquisavel v-model="rascunho.fonteId" class="col-12 col-md-4" rotulo="Fonte de recurso" :opcoes="opcoesFonte" bg-color="white" />
        <div class="col-12 col-md-4 row justify-end items-center q-gutter-sm">
          <q-btn type="submit" unelevated color="primary" icon="sym_r_search" label="Pesquisar" />
          <q-btn outline color="primary" label="Limpar" @click="limpar" />
        </div>
      </div>
    </q-form>

    <p v-if="pesquisa.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="pesquisa.error.value" class="texto-alerta">Não foi possível pesquisar: {{ pesquisa.error.value.message }}</p>

    <template v-if="pagina">
      <dl class="totais">
        <div>
          <dt>Recebido</dt>
          <dd>{{ formatarMoeda(pagina.totalRecebido) }}</dd>
        </div>
        <div>
          <dt>Estornos, restituições e deduções</dt>
          <dd>{{ pagina.totalDevolvido ? '− ' : '' }}{{ formatarMoeda(pagina.totalDevolvido) }}</dd>
        </div>
        <div>
          <dt>Receita líquida</dt>
          <dd class="total">{{ formatarMoeda(pagina.totalValor) }}</dd>
        </div>
        <div class="totais__parte">
          <dt>Transferências do Tesouro (à parte)</dt>
          <dd>{{ formatarMoeda(pagina.totalTransferencias) }}</dd>
        </div>
      </dl>

      <q-tabs :model-value="lista" dense no-caps align="left" active-color="primary" indicator-color="secondary" @update:model-value="trocarLista">
        <q-tab name="receitas" label="Receitas e transferências" />
        <q-tab name="movimentos" label="Estornos, restituições e deduções" />
      </q-tabs>
    </template>

    <template v-if="lista === 'movimentos'">
      <p v-if="saidas.isPending.value" class="texto-secundario">Carregando…</p>
      <p v-else-if="saidas.error.value" class="texto-alerta">Não foi possível pesquisar: {{ saidas.error.value.message }}</p>
      <template v-else-if="saidas.data.value">
        <p class="texto-secundario q-mb-none">
          {{ saidas.data.value.total }} lançamento(s) com data no período, inclusive de receitas de outros meses
        </p>
        <p v-if="saidas.data.value.itens.length === 0" class="vazio">Nenhum estorno, restituição ou dedução no filtro.</p>
        <q-table
          v-else
          class="tabela-grp"
          flat
          bordered
          dense
          :rows="saidas.data.value.itens"
          :columns="colunasSaidas"
          :row-key="(s: Saida) => s.movimento.id"
          :pagination="{ rowsPerPage: 0 }"
          hide-bottom
        >
          <template #body="{ row: s }: { row: Saida }">
            <q-tr>
              <q-td class="text-no-wrap">{{ formatarData(s.movimento.data) }}</q-td>
              <q-td>{{ competenciaMovimento(s.movimento) }}</q-td>
              <q-td>{{ nomeMovimento(s.movimento.tipo, s.lancamento.tipo) }}</q-td>
              <q-td class="text-no-wrap">{{ formatarData(s.lancamento.dataCredito) }}</q-td>
              <q-td class="codigo" :title="s.lancamento.unidadeGestora.descricao">{{ s.lancamento.unidadeGestora.codigo }}</q-td>
              <q-td :class="{ codigo: s.lancamento.natureza }" :title="s.lancamento.natureza?.descricao">{{ textoNatureza(s.lancamento) }}</q-td>
              <q-td class="codigo" :title="s.lancamento.fonte.descricao">{{ s.lancamento.fonte.codigo }}</q-td>
              <q-td class="motivo">{{ s.movimento.motivo }}</q-td>
              <q-td class="text-right codigo">{{ formatarMoeda(s.movimento.valor) }}</q-td>
            </q-tr>
          </template>
        </q-table>
      </template>
    </template>

    <template v-else-if="pagina">
      <p class="texto-secundario q-mb-none">{{ pagina.total }} lançamento(s) encontrado(s)</p>

      <p v-if="pagina.itens.length === 0" class="vazio">Nenhuma receita no filtro.<template v-if="podeEditar"> Use “Nova receita” para lançar.</template></p>

      <q-table
        v-else
        class="tabela-grp tabela-justa"
        flat
        bordered
        dense
        :rows="pagina.itens"
        :columns="colunas"
        row-key="id"
        :pagination="{ rowsPerPage: 0 }"
        hide-bottom
      >
        <template #body="{ row: a }: { row: Arrecadacao }">
          <q-tr :class="{ 'linha-estornada': a.situacao === 'ESTORNADA' }">
            <q-td class="text-no-wrap">{{ formatarData(a.dataCredito) }}</q-td>
            <q-td>{{ MESES[a.competencia - 1]?.slice(0, 3) }}</q-td>
            <q-td class="codigo" :title="a.unidadeGestora.descricao">{{ a.unidadeGestora.codigo }}</q-td>
            <q-td :class="{ codigo: a.natureza }" :title="a.natureza?.descricao ?? textoNatureza(a)">{{ a.natureza?.codigo ?? 'Tesouro' }}</q-td>
            <q-td class="codigo" :title="a.fonte.descricao">{{ a.fonte.codigo }}</q-td>
            <q-td>{{ TIPOS_DOCUMENTO[a.tipoDocumento] }}{{ a.numeroDocumento ? ` ${a.numeroDocumento}` : '' }}</q-td>
            <q-td class="text-right valor codigo">{{ formatarMoeda(a.valor) }}</q-td>
            <q-td class="text-right codigo">{{ formatarMoeda(a.valorLiquido) }}</q-td>
            <q-td :title="a.motivoEstorno ? `Motivo: ${a.motivoEstorno}` : undefined">{{ SITUACOES[a.situacao] }}</q-td>
            <q-td class="text-right text-no-wrap">
              <q-btn
                v-if="geral && a.situacao !== 'ESTORNADA'"
                flat
                dense
                round
                color="primary"
                icon="sym_r_edit"
                aria-label="Alterar"
                @click="alterando = a"
              >
                <q-tooltip>Alterar</q-tooltip>
              </q-btn>
              <q-btn
                v-if="(podeEditar && a.valorLiquido > 0) || a.valorDevolvido > 0"
                flat
                dense
                round
                color="primary"
                :icon="podeEditar && a.valorLiquido > 0 ? 'sym_r_undo' : 'sym_r_history'"
                :aria-label="podeEditar && a.valorLiquido > 0 ? 'Estornar ou devolver' : 'Histórico'"
                @click="movimentando = a"
              >
                <q-tooltip>{{ podeEditar && a.valorLiquido > 0 ? 'Estornar, restituir ou deduzir' : 'Histórico' }}</q-tooltip>
              </q-btn>
              <q-btn
                v-if="podeExcluirLancamento && (geral || a.valorDevolvido === 0)"
                flat
                dense
                round
                color="negative"
                icon="sym_r_delete"
                aria-label="Excluir"
                @click="excluindo = a"
              >
                <q-tooltip>Excluir</q-tooltip>
              </q-btn>
            </q-td>
          </q-tr>
        </template>
      </q-table>
    </template>

    <nav v-if="totalPaginas > 1" class="row justify-end" aria-label="Paginação">
      <q-pagination v-model="paginaAtual" :max="totalPaginas" :max-pages="7" direction-links boundary-links color="primary" />
    </nav>

    <DialogoMovimento
      :receita="movimentando"
      :pode-lancar="podeEditar"
      @fechar="movimentando = null"
      @registrado="registrado = $event"
    />
    <DialogoAlteracao :receita="alterando" @fechar="alterando = null" @alterada="alteradaAgora = true" />
    <DialogoExclusao :receita="excluindo" @fechar="excluindo = null" @excluida="excluidaAgora = true" />
  </section>
</template>

<style scoped>
.filtro { border: 1px solid var(--grp-borda); border-radius: 8px; }
.totais { display: flex; flex-wrap: wrap; gap: 0.5rem 2rem; margin-bottom: 0; }
.totais dt { font-size: 0.8rem; color: var(--grp-texto-secundario); }
.totais dd { margin: 0; font-weight: 600; font-variant-numeric: tabular-nums; }
.totais .total { font-size: 1.1rem; color: var(--grp-texto); }
@media (min-width: 1024px) {
  .totais__parte { border-left: 1px solid var(--grp-borda); padding-left: 2rem; }
}
/* dez colunas: menos espaço entre elas para os botões não saírem da tela */
.tabela-justa :deep(th), .tabela-justa :deep(td) { padding-left: 5px; padding-right: 5px; }
.motivo { white-space: normal; min-width: 12rem; }
.vazio {
  border: 1px dashed var(--grp-interface);
  border-radius: 8px;
  padding: 2rem;
  text-align: center;
  color: var(--grp-texto-secundario);
}
</style>
