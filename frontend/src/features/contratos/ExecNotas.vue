<script setup lang="ts">
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { computed, reactive, ref, watch } from 'vue'
import { ErroApi } from '../../api/cliente'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { moduloDaBase, useAcesso, useAdministradorGeral } from '../inicio/usuario'
import { formatarData, formatarMoeda, hojeIso, MESES } from '../receita/formato'
import { useValorRegra } from '../tabelas/regras'
import { useTiposDocumento } from '../tabelas/listas'
import { formatarCompetencia } from './fiscalizacao'
import MovimentosDocumento from './MovimentosDocumento.vue'
import {
  type DadosNota,
  type Execucao,
  type FaturaParaPagar,
  type OrigemExecucao,
  lerNumeroOuNulo,
  type NotaLancamento,
  textoValor,
  useExcluirExecucao,
  useSalvarExecucao,
  valorOriginal,
} from './execucao'

/**
 * Notas de lançamento (liquidação): cada uma liquida uma fatura atestada, até o programado no mês do empenho.
 * O Administrador Geral pode liquidar antes do ateste, com justificativa.
 */
const props = defineProps<{ origem: OrigemExecucao; execucao: Execucao }>()
const $q = useQuasar()
const podeExcluir = useAcesso(() => moduloDaBase(props.origem.base)).completo
const geral = useAdministradorGeral()
const salvar = useSalvarExecucao<DadosNota>('nota')
const excluir = useExcluirExecucao('nota')

const aberto = ref(false)
const editando = ref<NotaLancamento | null>(null)
const empenhoId = ref<number | null>(null)
const form = reactive<DadosNota>({ ano: null, numero: '', data: null, mesReferencia: null, valor: null, observacao: null, atesteId: null })
const valorTexto = ref('')
const regraOrdem = useValorRegra('DESPESA_ATESTE_ANTES_DA_LIQUIDACAO', () => form.data || hojeIso())
const erros = ref<Record<string, string>>({})
const erroGeral = ref<string | null>(null)

const exigeAteste = computed(() => regraOrdem.value === 'EXIGE')
const tipos = useTiposDocumento()
const nomeFatura = (f: FaturaParaPagar) => `${tipos.nome(f.tipoDocumento, f.dataEmissao)} ${f.numeroDocumento}`
/** Valor atestado ainda não liquidado, sem contar a nota que está sendo alterada. */
const saldoFatura = (f: FaturaParaPagar) =>
  Math.round((f.saldoALiquidar + (editando.value?.atesteId === f.atesteId ? editando.value.valor : 0)) * 100) / 100
const opcoesFatura = computed(() =>
  props.execucao.faturas
    .filter((f) => f.atestada && saldoFatura(f) > 0)
    .map((f) => ({ value: f.atesteId, label: `${nomeFatura(f)} · ${formatarCompetencia(f.competencia)} · a liquidar ${formatarMoeda(saldoFatura(f))}` })),
)
const fatura = computed(() => props.execucao.faturas.find((f) => f.atesteId === form.atesteId) ?? null)
const aguardando = computed(() => props.execucao.faturas.filter((f) => !f.atestada))

/** Sugere o mês da competência e o valor atestado que falta liquidar. */
function escolherFatura(id: number | null) {
  form.atesteId = id
  const f = fatura.value
  if (!f || editando.value) return
  const mes = Number(f.competencia.slice(5, 7))
  valorTexto.value = textoValor(saldoFatura(f))
  if (!form.mesReferencia && saldoMes(mes) > 0) form.mesReferencia = mes
}

const empenho = computed(() => props.execucao.empenhos.find((e) => e.id === empenhoId.value) ?? null)
const opcoesEmpenho = computed(() =>
  props.execucao.empenhos.map((e) => ({ value: e.id, label: `${e.numeroFormatado} · a liquidar ${formatarMoeda(e.valor - e.liquidado)}` })),
)
/** Saldo do mês: programado menos o já liquidado (sem a própria nota, quando alterando). */
function saldoMes(mes: number) {
  const e = empenho.value
  if (!e) return 0
  const proprio = editando.value && editando.value.mesReferencia === mes ? editando.value.valor : 0
  return (e.meses[String(mes)] ?? 0) - (e.liquidadoPorMes[String(mes)] ?? 0) + proprio
}
const opcoesMes = computed(() =>
  Object.keys(empenho.value?.meses ?? {}).map(Number).sort((a, b) => a - b)
    .map((m) => ({ value: m, label: `${MESES[m - 1]} · saldo ${formatarMoeda(saldoMes(m))}` })),
)

watch(() => form.mesReferencia, (m) => {
  if (m && !editando.value && !valorTexto.value) valorTexto.value = textoValor(saldoMes(m))
})

function abrir(n: NotaLancamento | null) {
  editando.value = n
  empenhoId.value = n?.empenhoId ?? (props.execucao.empenhos.length === 1 ? props.execucao.empenhos[0]!.id : null)
  Object.assign(form, {
    ano: n?.ano ?? new Date().getFullYear(),
    numero: n?.numero ?? '',
    data: n?.data ?? null,
    mesReferencia: n?.mesReferencia ?? null,
    observacao: n?.observacao ?? null,
    atesteId: n?.atesteId ?? null,
  })
  valorTexto.value = textoValor(n?.valor)
  erros.value = {}
  erroGeral.value = null
  aberto.value = true
}

async function enviar() {
  const e: Record<string, string> = {}
  if (!empenhoId.value) e.empenho = 'Escolha o empenho'
  if (exigeAteste.value && !form.atesteId && !geral.value) e.fatura = 'Escolha a fatura atestada'
  if (!form.ano || form.ano < 2000) e.ano = 'Informe o ano'
  if (!form.numero.trim()) e.numero = 'Informe o número'
  if (!form.data) e.data = 'Informe a data'
  if (!form.mesReferencia) e.mesReferencia = 'Escolha o mês'
  const v = lerNumeroOuNulo(valorTexto.value)
  if (v == null || Number.isNaN(v) || v <= 0) e.valor = 'Informe o valor'
  else if (fatura.value && v > saldoFatura(fatura.value)) e.valor = `A fatura tem ${formatarMoeda(saldoFatura(fatura.value))} a liquidar`
  erros.value = e
  if (Object.keys(e).length) return
  try {
    await salvar.mutateAsync({ id: editando.value?.id ?? null, versao: editando.value?.versao ?? null, paiId: empenhoId.value, dados: { ...form, valor: v } })
    aberto.value = false
  } catch (err) {
    erroGeral.value = err instanceof ErroApi ? err.message : 'Não foi possível salvar. Tente novamente.'
  }
}

function confirmarExclusao(n: NotaLancamento) {
  $q.dialog({
    title: `Excluir a nota ${n.numeroFormatado}?`,
    message: geral.value ? 'Se houver documentos ligados a este, eles também serão excluídos, depois da sua justificativa.' : 'Só é possível excluir nota sem programação de desembolso.',
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(() => excluir.mutate(n.id, { onError: (err) => $q.notify({ type: 'negative', message: err.message }) }))
}

const colunas = colunasOrdenaveis([
  { name: 'numero', label: 'Nota de lançamento', field: 'numeroFormatado', align: 'left' as const },
  { name: 'empenho', label: 'Empenho', field: 'empenho', align: 'left' as const },
  { name: 'fatura', label: 'Fatura atestada', field: 'fatura', align: 'left' as const },
  { name: 'mes', label: 'Mês', field: 'mesReferencia', align: 'left' as const },
  { name: 'valor', label: 'Valor', field: 'valor', align: 'right' as const },
  { name: 'programado', label: 'Em desembolso', field: 'programado', align: 'right' as const },
  { name: 'alterado', label: 'Alterado por/data', field: 'alteradoEm', align: 'left' as const },
  { name: 'acoes', label: 'Ações', field: 'id', align: 'right' as const, headerClasses: 'sr-only' },
])
</script>

<template>
  <div class="q-gutter-y-md">
    <div class="row justify-end">
      <q-btn unelevated color="primary" icon="sym_r_add" label="Incluir nota de lançamento" :disable="execucao.empenhos.length === 0" @click="abrir(null)" />
    </div>
    <p v-if="exigeAteste && aguardando.length" class="aviso">
      <q-icon name="sym_r_info" />
      <span>
        {{ aguardando.length === 1 ? 'Uma fatura ainda aguarda' : `${aguardando.length} faturas ainda aguardam` }} ateste e não
        {{ aguardando.length === 1 ? 'pode ser liquidada' : 'podem ser liquidadas' }}: {{ aguardando.map(nomeFatura).join(', ') }}.
      </span>
    </p>
    <p v-if="execucao.notas.length === 0" class="texto-secundario">
      Nenhuma nota de lançamento.<template v-if="execucao.empenhos.length === 0"> Inclua um empenho antes.</template>
    </p>
    <q-table v-else class="tabela-grp" flat bordered dense :rows="execucao.notas" :columns="colunas" row-key="id" hide-bottom :pagination="{ rowsPerPage: 0 }">
      <template #body="{ row: n }: { row: NotaLancamento }">
        <q-tr>
          <q-td><span class="codigo text-weight-medium">{{ n.numeroFormatado }}</span><div class="texto-secundario">{{ formatarData(n.data) }}</div></q-td>
          <q-td class="codigo">{{ n.empenho }}</q-td>
          <q-td>{{ n.fatura ?? '—' }}<div v-if="n.semAteste" class="texto-secundario pequeno">Sem ateste ligado</div></q-td>
          <q-td>{{ MESES[n.mesReferencia - 1] }}</q-td>
          <q-td class="text-right">
            <span class="codigo">{{ formatarMoeda(n.valor) }}</span>
            <div v-if="n.movimentos.length" class="texto-secundario pequeno">original {{ formatarMoeda(valorOriginal(n.valor, n.movimentos)) }}</div>
          </q-td>
          <q-td class="text-right codigo">{{ formatarMoeda(n.programado) }}</q-td>
          <q-td class="texto-secundario">{{ n.alteradoPor }} · {{ formatarData(n.alteradoEm.slice(0, 10)) }}</q-td>
          <q-td class="text-right acoes">
            <MovimentosDocumento
              item="nota"
              :base="origem.base"
              :documento="{ id: n.id, nome: `nota de lançamento ${n.numeroFormatado}`, data: n.data, valor: n.valor }"
              :movimentos="n.movimentos"
              :saldo="n.valor - n.programado"
              aviso-saldo="Para devolver mais, cancele antes a programação de desembolso."
            />
            <q-btn v-if="geral || !n.movimentos.length" flat dense round color="primary" icon="sym_r_edit" :aria-label="`Alterar ${n.numeroFormatado}`" @click="abrir(n)"><q-tooltip>Alterar</q-tooltip></q-btn>
            <q-btn v-if="podeExcluir && (geral || !n.movimentos.length)" flat dense round color="primary" icon="sym_r_delete" :aria-label="`Excluir ${n.numeroFormatado}`" @click="confirmarExclusao(n)"><q-tooltip>Excluir</q-tooltip></q-btn>
          </q-td>
        </q-tr>
      </template>
    </q-table>

    <q-dialog v-model="aberto">
      <q-card class="dialogo" role="dialog" aria-labelledby="titulo-nota">
        <q-form novalidate @submit.prevent="enviar">
          <q-card-section>
            <h2 id="titulo-nota" class="titulo-dialogo">{{ editando ? 'Alterar' : 'Incluir' }} nota de lançamento</h2>
          </q-card-section>
          <q-card-section class="row q-col-gutter-md">
            <div class="col-12">
              <SelectPesquisavel v-if="!editando" v-model="empenhoId" :opcoes="opcoesEmpenho" rotulo="Empenho *" />
              <p v-else>Empenho <span class="codigo">{{ editando.empenho }}</span></p>
              <p v-if="erros.empenho" class="texto-alerta erro-campo">{{ erros.empenho }}</p>
            </div>
            <div class="col-12">
              <SelectPesquisavel :model-value="form.atesteId" :opcoes="opcoesFatura" :rotulo="exigeAteste ? 'Fatura atestada *' : 'Fatura atestada'" @update:model-value="(v) => escolherFatura(v as number | null)" />
              <p v-if="erros.fatura" class="texto-alerta erro-campo">{{ erros.fatura }}</p>
              <p v-if="fatura" class="texto-secundario q-mt-xs q-mb-none">
                <template v-if="fatura.dataAteste">Atestada em {{ formatarData(fatura.dataAteste) }}. </template>Valor atestado: {{ formatarMoeda(fatura.valorAtestado) }}.
              </p>
              <p v-else-if="exigeAteste && geral" class="texto-secundario q-mt-xs q-mb-none">Sem fatura atestada, será pedida a sua justificativa.</p>
              <p v-else-if="exigeAteste && opcoesFatura.length === 0" class="aviso q-mt-sm q-mb-none">
                <q-icon name="sym_r_info" /><span>Nenhuma fatura atestada a liquidar. Conclua o ateste antes de registrar a liquidação.</span>
              </p>
            </div>
            <q-input v-model.number="form.ano" class="col-4" type="number" label="Ano *" outlined dense :error="!!erros.ano" :error-message="erros.ano" />
            <q-input v-model="form.numero" class="col-8" label="Número *" prefix="NL" outlined dense maxlength="20" :error="!!erros.numero" :error-message="erros.numero" />
            <q-input v-model="form.data" class="col-6" type="date" stack-label label="Data *" outlined dense :error="!!erros.data" :error-message="erros.data" />
            <q-select
              v-model="form.mesReferencia"
              class="col-6"
              :options="opcoesMes"
              label="Mês de referência *"
              emit-value
              map-options
              outlined
              dense
              :error="!!erros.mesReferencia"
              :error-message="erros.mesReferencia"
            />
            <q-input v-model="valorTexto" class="col-6" label="Valor (R$) *" inputmode="decimal" outlined dense :error="!!erros.valor" :error-message="erros.valor" />
            <q-input v-model="form.observacao" class="col-12" type="textarea" autogrow label="Observação" outlined dense maxlength="2000" />
            <p v-if="erroGeral" role="alert" class="col-12 aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erroGeral }}</p>
          </q-card-section>
          <q-card-actions align="right" class="q-pa-md">
            <q-btn v-close-popup outline color="primary" label="Cancelar" />
            <q-btn type="submit" unelevated color="primary" label="Salvar" :loading="salvar.isPending.value" />
          </q-card-actions>
        </q-form>
      </q-card>
    </q-dialog>
  </div>
</template>

<style scoped>
.dialogo { width: 100%; max-width: 560px; }
.erro-campo { margin: 0.2rem 0 0; font-size: 0.8rem; }
.acoes { white-space: nowrap; }
.pequeno { font-size: 0.75rem; }
</style>
