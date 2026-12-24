<script setup lang="ts">
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { useOrdenacao } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { useAcesso } from '../inicio/usuario'
import { formatarData, formatarMoeda, hojeIso } from '../receita/formato'
import {
  type DadosGasto,
  type GastoImovel,
  type Imovel,
  opcoesApoio,
  useApoioImoveis,
  useContratosDisponiveis,
  useExcluirRegistro,
  useGastos,
  useSalvarRegistro,
} from './imoveis'

/** Gastos para construir ou adaptar a Unidade: mobiliário, rede, divisórias, placas, sinalização, acessibilidade... */
const props = defineProps<{ imovel: Imovel }>()
const $q = useQuasar()
const acesso = useAcesso('imoveis')
const lista = useGastos(() => props.imovel.id)
const categorias = useApoioImoveis('CATEGORIA_GASTO')
const salvar = useSalvarRegistro(() => props.imovel.id)
const excluir = useExcluirRegistro(() => props.imovel.id)
const hoje = hojeIso()

const total = computed(() => (lista.data.value ?? []).reduce((s, g) => s + g.valor, 0))
const porCategoria = computed(() => {
  const m = new Map<string, number>()
  for (const g of lista.data.value ?? []) m.set(g.categoria, (m.get(g.categoria) ?? 0) + g.valor)
  return [...m.entries()].sort((a, b) => b[1] - a[1])
})

const aberto = ref(false)
const editando = ref<GastoImovel | null>(null)
const termoContrato = ref('')
const contratos = useContratosDisponiveis(termoContrato)
const form = reactive<DadosGasto>({ categoriaId: null, dataGasto: null, descricao: '', valor: null, fornecedor: null, documento: null, processo: null, contratoId: null, observacao: null })
const erro = ref<string | null>(null)
const opcoesContrato = computed(() => {
  const l = (contratos.data.value ?? []).map((c) => ({ value: c.id, label: `${c.numeroAno} · ${c.fornecedores.join(', ')}` }))
  const atual = editando.value
  if (atual?.contratoId && !l.some((o) => o.value === atual.contratoId)) l.unshift({ value: atual.contratoId, label: atual.contrato ?? '' })
  return l
})

function filtrarContrato(v: string, done: (fn: () => void) => void) {
  done(() => {
    termoContrato.value = v
  })
}

function abrir(g: GastoImovel | null) {
  editando.value = g
  Object.assign(form, g
    ? { ...g }
    : { categoriaId: null, dataGasto: hoje, descricao: '', valor: null, fornecedor: null, documento: null, processo: null, contratoId: null, observacao: null })
  erro.value = null
  aberto.value = true
}

async function gravar() {
  erro.value = null
  try {
    await salvar.mutateAsync({ base: 'gastos', id: editando.value?.id ?? null, versao: editando.value?.versao ?? null, dados: { ...form } })
    aberto.value = false
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
  }
}

function confirmarExclusao(g: GastoImovel) {
  $q.dialog({
    title: `Excluir o gasto “${g.descricao}”?`,
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(async () => {
    try {
      await excluir.mutateAsync({ base: 'gastos', id: g.id })
    } catch (e) {
      $q.notify({ message: e instanceof ErroApi ? e.message : 'Não foi possível excluir.', color: 'negative' })
    }
  })
}

const { linhas: gastos, ordenacao } = useOrdenacao(() => lista.data.value, {
  data: (g) => g.dataGasto,
  categoria: (g) => g.categoria,
  descricao: (g) => g.descricao,
  fornecedor: (g) => g.fornecedor,
  documento: (g) => [g.documento, g.processo].filter(Boolean).join(' · '),
  valor: (g) => g.valor,
})
</script>

<template>
  <section class="q-gutter-y-md">
    <div class="row items-center justify-between">
      <p class="texto-secundario q-my-none">
        Quanto custou construir ou adaptar a Unidade. Contratos e obras já ligados nas outras abas entram no custo sozinhos: não lance de novo aqui.
      </p>
      <q-btn v-if="acesso.editar.value" unelevated color="primary" no-caps icon="sym_r_add" label="Novo gasto" @click="abrir(null)" />
    </div>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="!lista.data.value?.length" class="vazio">Nenhum gasto de implantação ou adaptação registrado.</p>
    <template v-else>
      <div class="row q-gutter-sm">
        <q-chip v-for="[c, v] in porCategoria" :key="c" square outline color="primary" class="q-ma-none">
          {{ c }}: <strong class="q-ml-xs">{{ formatarMoeda(v) }}</strong>
        </q-chip>
      </div>
      <q-markup-table flat bordered dense class="tabela-grp">
        <thead>
          <tr>
            <ThOrdenavel :ordenacao="ordenacao" chave="data">Data</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="categoria">Categoria</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="descricao">Descrição</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="fornecedor">Fornecedor</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="documento">Documento / processo</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="valor" alinhar="right">Valor</ThOrdenavel>
            <th></th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="g in gastos" :key="g.id">
            <td>{{ formatarData(g.dataGasto!) }}</td>
            <td>{{ g.categoria }}</td>
            <td class="descricao">{{ g.descricao }}<div v-if="g.contrato" class="texto-secundario">Contrato {{ g.contrato }}</div></td>
            <td>{{ g.fornecedor ?? '—' }}</td>
            <td>{{ [g.documento, g.processo].filter(Boolean).join(' · ') || '—' }}</td>
            <td class="text-right codigo">{{ formatarMoeda(g.valor) }}</td>
            <td class="text-right acoes">
              <q-btn v-if="acesso.editar.value" flat dense round color="primary" icon="sym_r_edit" aria-label="Alterar" @click="abrir(g)" />
              <q-btn v-if="acesso.completo.value" flat dense round color="negative" icon="sym_r_delete" aria-label="Excluir" @click="confirmarExclusao(g)" />
            </td>
          </tr>
        </tbody>
        <tfoot>
          <tr>
            <td colspan="5" class="text-right"><strong>Total</strong></td>
            <td class="text-right"><strong class="codigo">{{ formatarMoeda(total) }}</strong></td>
            <td></td>
          </tr>
        </tfoot>
      </q-markup-table>
    </template>

    <q-dialog v-model="aberto">
      <q-card class="dialogo">
        <q-card-section><h2 class="titulo-dialogo">{{ editando ? 'Alterar gasto' : 'Novo gasto' }}</h2></q-card-section>
        <q-card-section class="q-pt-none">
          <div class="row q-col-gutter-md">
            <q-select v-model="form.categoriaId" class="col-12 col-sm-7" :options="opcoesApoio(categorias.data.value, editando?.categoriaId)" emit-value map-options label="Categoria *" outlined dense />
            <q-input v-model="form.dataGasto" class="col-6 col-sm-5" type="date" stack-label label="Data *" :max="hoje" outlined dense />
            <q-input v-model="form.descricao" class="col-12" label="Descrição *" maxlength="500" outlined dense />
            <q-input v-model.number="form.valor" class="col-6 col-sm-4" type="number" min="0.01" step="0.01" label="Valor (R$) *" outlined dense />
            <q-input v-model="form.fornecedor" class="col-12 col-sm-8" label="Fornecedor" maxlength="200" outlined dense />
            <q-input v-model="form.documento" class="col-6" label="Nota fiscal / empenho" maxlength="60" outlined dense />
            <q-input v-model="form.processo" class="col-6" label="Processo" maxlength="30" outlined dense />
            <q-select
              v-model="form.contratoId"
              class="col-12"
              :options="opcoesContrato"
              emit-value
              map-options
              use-input
              input-debounce="300"
              clearable
              clear-icon="sym_r_close"
              label="Contrato de origem (opcional)"
              outlined
              dense
              @filter="filtrarContrato"
            />
            <q-input v-model="form.observacao" class="col-12" label="Observação" maxlength="1000" outlined dense />
          </div>
          <p v-if="erro" role="alert" class="aviso aviso--alerta q-mt-md"><q-icon name="sym_r_error" />{{ erro }}</p>
        </q-card-section>
        <q-card-actions align="right">
          <q-btn outline color="primary" no-caps label="Cancelar" @click="aberto = false" />
          <q-btn unelevated color="primary" no-caps label="Salvar" :loading="salvar.isPending.value" @click="gravar" />
        </q-card-actions>
      </q-card>
    </q-dialog>
  </section>
</template>

<style scoped>
.dialogo { width: 620px; max-width: 95vw; }
.descricao { white-space: normal; max-width: 360px; }
.acoes { white-space: nowrap; }
.vazio { border: 1px dashed var(--grp-interface); border-radius: 8px; padding: 2rem; text-align: center; color: var(--grp-texto-secundario); }
</style>
