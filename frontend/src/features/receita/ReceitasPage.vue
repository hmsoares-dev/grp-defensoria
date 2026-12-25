<script setup lang="ts">
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { computed, reactive, ref } from 'vue'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { useAcesso, useAdministradorGeral } from '../inicio/usuario'
import DialogoAlteracao from './DialogoAlteracao.vue'
import DialogoEstorno from './DialogoEstorno.vue'
import DialogoExclusao from './DialogoExclusao.vue'
import {
  type Arrecadacao,
  type Filtro,
  opcoes,
  SITUACOES,
  TIPOS_DOCUMENTO,
  useFontes,
  useNaturezas,
  usePesquisaArrecadacoes,
  useUnidadesGestoras,
} from './arrecadacao'
import { formatarData, formatarMoeda, MESES } from './formato'

defineProps<{ salvo?: boolean }>()

function primeiroDiaDoMes() {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-01`
}

const filtroInicial = (): Filtro => ({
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
const estornando = ref<Arrecadacao | null>(null)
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

const opcoesUg = computed(() => opcoes(unidades.data.value, (u) => u.nome))
const opcoesNatureza = computed(() => opcoes(naturezas.data.value, (n) => n.descricao))
const opcoesFonte = computed(() => opcoes(fontes.data.value, (f) => f.descricao))
const opcoesSituacao = Object.entries(SITUACOES)
  .filter(([value]) => value !== 'EXCLUIDA')
  .map(([value, label]) => ({ value, label }))

const pagina = computed(() => pesquisa.data.value)
const totalPaginas = computed(() => (pagina.value ? Math.max(1, Math.ceil(pagina.value.total / pagina.value.tamanho)) : 1))
const paginaAtual = computed({
  get: () => filtro.value.pagina + 1,
  set: (n: number) => (filtro.value = { ...filtro.value, pagina: n - 1 }),
})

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
  { name: 'natureza', label: 'Natureza', field: (a: Arrecadacao) => a.natureza.codigo, align: 'left' as const },
  { name: 'fonte', label: 'Fonte', field: (a: Arrecadacao) => a.fonte.codigo, align: 'left' as const },
  { name: 'documento', label: 'Documento', field: 'numeroDocumento', align: 'left' as const },
  { name: 'valor', label: 'Valor', field: 'valor', align: 'right' as const },
  { name: 'situacao', label: 'Situação', field: (a: Arrecadacao) => SITUACOES[a.situacao], align: 'left' as const },
  { name: 'acoes', label: 'Ações', field: 'id', align: 'right' as const, headerClasses: 'sr-only' },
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

    <p v-if="salvo" role="status" class="aviso"><q-icon name="sym_r_check_circle" class="icone-interface" />Receita salva.</p>
    <p v-if="alteradaAgora" role="status" class="aviso"><q-icon name="sym_r_check_circle" class="icone-interface" />Receita alterada.</p>
    <p v-if="excluidaAgora" role="status" class="aviso">
      <q-icon name="sym_r_check_circle" class="icone-interface" />Lançamento excluído. Ele continua no
      <router-link to="/receitas/exclusoes">Histórico de exclusões</router-link>.
    </p>

    <q-form class="filtro bg-creme q-pa-md" @submit.prevent="pesquisar">
      <div class="row q-col-gutter-md">
        <SelectPesquisavel v-model="rascunho.unidadeGestoraId" class="col-12 col-md-4" rotulo="Unidade Gestora" :opcoes="opcoesUg" bg-color="white" />
        <q-input v-model="rascunho.inicio" class="col-6 col-md-2" type="date" label="Crédito de" stack-label outlined dense bg-color="white" />
        <q-input v-model="rascunho.fim" class="col-6 col-md-2" type="date" label="até" stack-label outlined dense bg-color="white" />
        <q-select
          v-model="rascunho.situacao"
          class="col-12 col-md-4"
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
      <div class="row items-baseline justify-between">
        <p class="texto-secundario q-mb-none">{{ pagina.total }} receita(s) encontrada(s)</p>
        <p class="q-mb-none">
          Total arrecadado (sem estornos): <strong class="total">{{ formatarMoeda(pagina.totalValor) }}</strong>
        </p>
      </div>

      <p v-if="pagina.itens.length === 0" class="vazio">Nenhuma receita no filtro.<template v-if="podeEditar"> Use “Nova receita” para lançar.</template></p>

      <q-table
        v-else
        class="tabela-grp"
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
            <q-td class="codigo" :title="a.natureza.descricao">{{ a.natureza.codigo }}</q-td>
            <q-td class="codigo" :title="a.fonte.descricao">{{ a.fonte.codigo }}</q-td>
            <q-td>{{ TIPOS_DOCUMENTO[a.tipoDocumento] }}{{ a.numeroDocumento ? ` ${a.numeroDocumento}` : '' }}</q-td>
            <q-td class="text-right valor codigo">{{ formatarMoeda(a.valor) }}</q-td>
            <q-td :title="a.motivoEstorno ? `Motivo: ${a.motivoEstorno}` : undefined">{{ SITUACOES[a.situacao] }}</q-td>
            <q-td class="text-right">
              <q-btn
                v-if="geral && a.situacao !== 'ESTORNADA'"
                flat
                dense
                no-caps
                color="primary"
                icon="sym_r_edit"
                label="Alterar"
                @click="alterando = a"
              />
              <q-btn
                v-if="podeEditar && a.situacao !== 'ESTORNADA'"
                flat
                dense
                no-caps
                color="negative"
                icon="sym_r_undo"
                label="Estornar"
                @click="estornando = a"
              />
              <q-btn
                v-if="podeExcluirLancamento && (geral || a.situacao !== 'ESTORNADA')"
                flat
                dense
                no-caps
                color="negative"
                icon="sym_r_delete"
                label="Excluir"
                @click="excluindo = a"
              />
            </q-td>
          </q-tr>
        </template>
      </q-table>

      <nav v-if="totalPaginas > 1" class="row justify-end" aria-label="Paginação">
        <q-pagination v-model="paginaAtual" :max="totalPaginas" :max-pages="7" direction-links boundary-links color="primary" />
      </nav>
    </template>

    <DialogoAlteracao :receita="alterando" @fechar="alterando = null" @alterada="alteradaAgora = true" />
    <DialogoEstorno :receita="estornando" @fechar="estornando = null" />
    <DialogoExclusao :receita="excluindo" @fechar="excluindo = null" @excluida="excluidaAgora = true" />
  </section>
</template>

<style scoped>
.filtro { border: 1px solid var(--grp-borda); border-radius: 8px; }
.total { font-size: 1.1rem; color: var(--grp-texto); }
.vazio {
  border: 1px dashed var(--grp-interface);
  border-radius: 8px;
  padding: 2rem;
  text-align: center;
  color: var(--grp-texto-secundario);
}
</style>
