<script setup lang="ts">
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { useOrdenacao } from '../../componentes/ordenacao'
import { computed, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ErroApi } from '../../api/cliente'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { useAcesso } from '../inicio/usuario'
import { formatarData, formatarMoeda } from '../receita/formato'
import { useRegrasSistema, vigenteEm } from '../tabelas/regras'
import {
  anosRecentes,
  dispoe,
  type FiltrosAtestado,
  OPCOES_MES,
  periodo,
  prazoDoAtestado,
  regraDoPrazo,
  type ResumoAtestado,
  type TipoAtestado,
  TIPOS_ATESTADO,
  useAtestados,
  useCriarAtestado,
  useUnidadesFrota,
} from './frota'

/** Frota › Atestados: pesquisa dos atestados das Unidades e abertura de um novo atestado. */
const router = useRouter()
const podeEditar = useAcesso('frota').editar
const unidades = useUnidadesFrota()
const hoje = new Date()

function vazio(): FiltrosAtestado {
  return { ano: hoje.getFullYear(), mes: null, tipo: null, unidadeId: null, situacao: null }
}
const form = reactive<FiltrosAtestado>(vazio())
const aplicados = ref<FiltrosAtestado>(vazio())
const lista = useAtestados(aplicados)
const pesquisar = () => (aplicados.value = { ...form })
function limpar() {
  Object.assign(form, vazio())
  pesquisar()
}

const opcoesUnidade = computed(() => (unidades.data.value ?? []).map((u) => ({ value: u.id, label: u.nome })))
const opcoesTipo = (Object.keys(TIPOS_ATESTADO) as TipoAtestado[]).map((t) => ({
  value: t,
  label: `${TIPOS_ATESTADO[t].curto} (${TIPOS_ATESTADO[t].periodicidade.toLowerCase()})`,
}))
const opcoesSituacao = [
  { value: 'RASCUNHO', label: 'Em preenchimento' },
  { value: 'ENVIADO', label: 'Enviado' },
]

// ---------- Novo atestado ----------
const dialogo = ref(false)
const anterior = new Date(hoje.getFullYear(), hoje.getMonth() - 1, 1)
const novo = reactive({
  tipo: 'LOCACAO' as TipoAtestado,
  unidadeId: null as number | null,
  ano: anterior.getFullYear(),
  mes: anterior.getMonth() + 1,
  quinzena: 1 as number | null,
})
const erroNovo = ref<string | null>(null)
const criar = useCriarAtestado()
const unidadesDoTipo = computed(() =>
  (unidades.data.value ?? []).filter((u) => u.ativa && dispoe(u, novo.tipo)).map((u) => ({ value: u.id, label: u.nome })),
)
const previa = computed(() => periodo(novo.tipo, novo.ano, novo.mes, novo.quinzena))
/** Vale a regra do dia em que o período começa, como na API. */
const consultaRegras = useRegrasSistema()
const prazo = computed(() => {
  const codigo = regraDoPrazo(novo.tipo, novo.quinzena)
  const regra = consultaRegras.data.value?.regras?.find((r) => r.codigo === codigo)
  const dia = regra && vigenteEm(regra, previa.value.inicio)?.valor
  return dia ? prazoDoAtestado(novo.tipo, novo.ano, novo.mes, novo.quinzena, Number(dia)) : null
})
watch(
  () => novo.tipo,
  () => {
    if (novo.unidadeId && !unidadesDoTipo.value.some((o) => o.value === novo.unidadeId)) novo.unidadeId = null
  },
)

function abrirNovo() {
  erroNovo.value = null
  if (form.unidadeId) novo.unidadeId = form.unidadeId
  dialogo.value = true
}

async function confirmarNovo() {
  erroNovo.value = null
  if (!novo.unidadeId) return void (erroNovo.value = 'Escolha a unidade.')
  try {
    const a = await criar.mutateAsync({
      tipo: novo.tipo,
      unidadeId: novo.unidadeId,
      ano: novo.ano,
      mes: novo.mes,
      quinzena: novo.tipo === 'COMBUSTIVEL' ? novo.quinzena : null,
    })
    dialogo.value = false
    router.push(`/frota/atestados/${a.resumo.id}`)
  } catch (e) {
    erroNovo.value = e instanceof ErroApi ? e.message : 'Não foi possível abrir o atestado.'
  }
}

const abrir = (a: ResumoAtestado) => router.push(`/frota/atestados/${a.id}`)

const { linhas: atestados, ordenacao } = useOrdenacao(() => lista.data.value, {
  unidade: (a) => a.unidade,
  atestado: (a) => TIPOS_ATESTADO[a.tipo].curto,
  referencia: (a) => a.referencia,
  prazo: (a) => a.prazo,
  valor: (a) => (a.houveUtilizacao && a.tipo !== 'LOCACAO' ? a.valor : null),
  situacao: (a) => `${a.situacao}-${a.atrasado}`,
})
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between">
      <div>
        <p class="sobretitulo">Frota</p>
        <h1 class="titulo-pagina">Atestados das Unidades</h1>
        <p class="texto-secundario q-my-none">
          Locação e aplicativo: um por mês. Cartão combustível: um por quinzena.
        </p>
      </div>
      <q-btn v-if="podeEditar" unelevated color="primary" no-caps icon="sym_r_add" label="Novo atestado" @click="abrirNovo" />
    </header>

    <q-form class="filtros bg-creme" role="search" aria-label="Filtros de atestados" @submit.prevent="pesquisar">
      <div class="row q-col-gutter-md">
        <q-select v-model="form.ano" class="col-6 col-md-2" :options="anosRecentes()" label="Ano" outlined dense />
        <q-select v-model="form.mes" class="col-6 col-md-2" :options="OPCOES_MES" emit-value map-options label="Mês" outlined dense clearable />
        <q-select v-model="form.tipo" class="col-12 col-md-3" :options="opcoesTipo" emit-value map-options label="Atestado" outlined dense clearable />
        <SelectPesquisavel v-model="form.unidadeId" class="col-12 col-md-3" :opcoes="opcoesUnidade" rotulo="Unidade" />
        <q-select v-model="form.situacao" class="col-12 col-md-2" :options="opcoesSituacao" emit-value map-options label="Situação" outlined dense clearable />
      </div>
      <div class="row justify-end q-gutter-sm q-mt-sm">
        <q-btn outline color="primary" no-caps label="Limpar" @click="limpar" />
        <q-btn type="submit" unelevated color="primary" no-caps icon="sym_r_search" label="Pesquisar" />
      </div>
    </q-form>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="lista.error.value" class="texto-alerta">Não foi possível carregar: {{ lista.error.value.message }}</p>
    <template v-else-if="lista.data.value">
      <p class="texto-secundario q-mb-none" aria-live="polite">{{ lista.data.value.length }} atestado(s).</p>
      <p v-if="!lista.data.value.length" class="vazio">Nenhum atestado encontrado.</p>
      <q-markup-table v-else flat bordered dense class="tabela-grp">
        <thead>
          <tr>
            <ThOrdenavel :ordenacao="ordenacao" chave="unidade">Unidade</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="atestado">Atestado</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="referencia">Referência</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="prazo">Prazo</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="valor" alinhar="right">Valor</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="situacao">Situação</ThOrdenavel>
          </tr>
        </thead>
        <tbody>
          <tr v-for="a in atestados" :key="a.id" class="cursor-pointer" tabindex="0" @click="abrir(a)" @keyup.enter="abrir(a)">
            <td>{{ a.unidade }}</td>
            <td><q-icon :name="TIPOS_ATESTADO[a.tipo].icone" class="icone-interface" /> {{ TIPOS_ATESTADO[a.tipo].curto }}</td>
            <td>{{ a.referencia }}</td>
            <td>{{ formatarData(a.prazo) }}</td>
            <td class="text-right codigo">{{ !a.houveUtilizacao ? 'Sem uso' : a.tipo === 'LOCACAO' ? '—' : formatarMoeda(a.valor) }}</td>
            <td>
              <q-badge v-if="a.situacao === 'ENVIADO'" :color="a.atrasado ? 'warning' : 'primary'" :label="a.atrasado ? 'Enviado com atraso' : 'Enviado'" />
              <q-badge v-else :color="a.atrasado ? 'negative' : 'info'" :label="a.atrasado ? 'Atrasado' : 'Em preenchimento'" />
              <q-icon v-if="a.devolucaoMotivo" name="sym_r_undo" color="negative" class="q-ml-xs">
                <q-tooltip>Devolvido pelo DIM: {{ a.devolucaoMotivo }}</q-tooltip>
              </q-icon>
            </td>
          </tr>
        </tbody>
      </q-markup-table>
    </template>

    <q-dialog v-model="dialogo">
      <q-card class="dialogo">
        <q-card-section><h2 class="titulo-dialogo">Novo atestado</h2></q-card-section>
        <q-card-section class="q-pt-none">
          <q-option-group v-model="novo.tipo" :options="opcoesTipo" color="primary" />
          <div class="row q-col-gutter-md q-mt-xs">
            <SelectPesquisavel v-model="novo.unidadeId" class="col-12" :opcoes="unidadesDoTipo" rotulo="Unidade *" vazio="Nenhuma unidade ativa dispõe deste serviço" />
            <q-select v-model="novo.mes" class="col-6 col-sm-4" :options="OPCOES_MES" emit-value map-options label="Mês *" outlined dense />
            <q-select v-model="novo.ano" class="col-6 col-sm-3" :options="anosRecentes()" label="Ano *" outlined dense />
            <q-select
              v-if="novo.tipo === 'COMBUSTIVEL'"
              v-model="novo.quinzena"
              class="col-12 col-sm-5"
              :options="[{ value: 1, label: '1ª quinzena (1 a 15)' }, { value: 2, label: '2ª quinzena (16 ao fim)' }]"
              emit-value
              map-options
              label="Quinzena *"
              outlined
              dense
            />
          </div>
          <p class="texto-secundario q-mt-md q-mb-none">
            Período de {{ formatarData(previa.inicio) }} a {{ formatarData(previa.fim) }}.
            <template v-if="prazo">Prazo para enviar: <strong>{{ formatarData(prazo) }}</strong>.</template>
          </p>
          <p v-if="erroNovo" role="alert" class="aviso aviso--alerta q-mt-md"><q-icon name="sym_r_error" />{{ erroNovo }}</p>
        </q-card-section>
        <q-card-actions align="right">
          <q-btn outline color="primary" no-caps label="Cancelar" @click="dialogo = false" />
          <q-btn unelevated color="primary" no-caps label="Abrir atestado" :loading="criar.isPending.value" @click="confirmarNovo" />
        </q-card-actions>
      </q-card>
    </q-dialog>
  </section>
</template>

<style scoped>
.filtros { padding: 1rem; border-radius: 8px; border: 1px solid var(--grp-interface); }
.dialogo { width: 600px; max-width: 95vw; }
.vazio {
  border: 1px dashed var(--grp-interface);
  border-radius: 8px;
  padding: 2rem;
  text-align: center;
  color: var(--grp-texto-secundario);
}
</style>
