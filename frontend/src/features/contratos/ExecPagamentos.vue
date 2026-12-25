<script setup lang="ts">
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { moduloDaBase, useAcesso, useAdministradorGeral } from '../inicio/usuario'
import { formatarData, formatarMoeda } from '../receita/formato'
import { formatarCompetencia } from './fiscalizacao'
import MovimentosDocumento from './MovimentosDocumento.vue'
import {
  type DadosPagamento,
  type Execucao,
  type FaturaParaPagar,
  type OrigemExecucao,
  lerNumeroOuNulo,
  type Pagamento,
  textoValor,
  TIPOS_DOCUMENTO_PAGAMENTO,
  useExcluirExecucao,
  useSalvarExecucao,
  valorOriginal,
} from './execucao'

/**
 * Pagamentos: documento (nota fiscal, fatura) pago por uma programação de desembolso.
 * Só entra fatura atestada: tipo, número e emissão vêm do ateste. O Administrador Geral pode pagar sem ateste.
 */
const props = defineProps<{ origem: OrigemExecucao; execucao: Execucao }>()
const $q = useQuasar()
const podeExcluir = useAcesso(() => moduloDaBase(props.origem.base)).completo
const geral = useAdministradorGeral()
const salvar = useSalvarExecucao<DadosPagamento>('pagamento')
const excluir = useExcluirExecucao('pagamento')

const aberto = ref(false)
const editando = ref<Pagamento | null>(null)
const pdId = ref<number | null>(null)
const form = reactive<DadosPagamento>(vazio())
const valorTexto = ref('')
const descontoTexto = ref('')
/** Pagamento sem fatura atestada: o documento é digitado (só o Administrador Geral). */
const pagarSemAteste = ref(false)
const erros = ref<Record<string, string>>({})
const erroGeral = ref<string | null>(null)

function vazio(): DadosPagamento {
  return {
    atesteId: null, tipoDocumento: 'NOTA_FISCAL', numeroDocumento: '', dataEmissao: null, dataVencimento: null, dataPagamento: null,
    parcela: null, totalParcelas: null, valorDocumento: null, desconto: null, recolhePrevidencia: false,
    ordemBancaria: null, observacao: null,
  }
}

const opcoesPd = computed(() =>
  props.execucao.programacoes.filter((p) => p.valor > p.pago).map((p) => ({ value: p.id, label: `${p.numeroFormatado} (${p.empenho}) · saldo ${formatarMoeda(p.valor - p.pago)}` })),
)

const opcoesTipo = Object.entries(TIPOS_DOCUMENTO_PAGAMENTO).map(([value, label]) => ({ value, label }))
const nomeFatura = (f: FaturaParaPagar) => `${TIPOS_DOCUMENTO_PAGAMENTO[f.tipoDocumento]} ${f.numeroDocumento}`
/** Saldo da fatura sem contar o pagamento que está sendo alterado. */
const saldoFatura = (f: FaturaParaPagar) =>
  Math.round((f.saldo + (editando.value?.atesteId === f.atesteId ? editando.value.valorPago : 0)) * 100) / 100
const opcoesFatura = computed(() =>
  props.execucao.faturas
    .filter((f) => f.atestada && saldoFatura(f) > 0)
    .map((f) => ({ value: f.atesteId, label: `${nomeFatura(f)} · ${formatarCompetencia(f.competencia)} · a pagar ${formatarMoeda(saldoFatura(f))}` })),
)
const semAteste = computed(() => props.execucao.faturas.filter((f) => !f.atestada))
const fatura = computed(() => props.execucao.faturas.find((f) => f.atesteId === form.atesteId) ?? null)

/** Traz o documento e o valor liberado; glosas e multas entram como desconto. */
function escolherFatura(id: number | null) {
  form.atesteId = id
  const f = fatura.value
  if (!f) return
  form.tipoDocumento = f.tipoDocumento
  form.numeroDocumento = f.numeroDocumento
  form.dataEmissao = f.dataEmissao ?? form.dataEmissao
  if (editando.value) return
  const parcial = f.pago > 0
  valorTexto.value = textoValor(parcial ? f.saldo : f.valorDocumento)
  descontoTexto.value = parcial ? '' : textoValor(Math.round((f.valorDocumento - f.valorAPagar) * 100) / 100)
}
function mudarSemAteste(sem: boolean) {
  pagarSemAteste.value = sem
  form.atesteId = null
}
const valorPago = computed(() => {
  const v = lerNumeroOuNulo(valorTexto.value)
  const d = lerNumeroOuNulo(descontoTexto.value) ?? 0
  return v == null || Number.isNaN(v) || Number.isNaN(d) ? null : Math.round((v - d) * 100) / 100
})

function abrir(g: Pagamento | null) {
  editando.value = g
  pagarSemAteste.value = geral.value && !!g && !g.atesteId
  valorTexto.value = textoValor(g?.valorDocumento)
  descontoTexto.value = textoValor(g?.desconto)
  pdId.value = g?.programacaoDesembolsoId ?? null
  Object.assign(form, vazio(), g ? {
    atesteId: g.atesteId,
    tipoDocumento: g.tipoDocumento, numeroDocumento: g.numeroDocumento, dataEmissao: g.dataEmissao,
    dataVencimento: g.dataVencimento, dataPagamento: g.dataPagamento, parcela: g.parcela, totalParcelas: g.totalParcelas,
    recolhePrevidencia: g.recolhePrevidencia, ordemBancaria: g.ordemBancaria, observacao: g.observacao,
  } : {})
  erros.value = {}
  erroGeral.value = null
  aberto.value = true
}

async function enviar() {
  const e: Record<string, string> = {}
  if (!pdId.value) e.pd = 'Escolha a programação de desembolso'
  if (pagarSemAteste.value) {
    if (!form.numeroDocumento.trim()) e.numeroDocumento = 'Informe o número'
  } else if (!form.atesteId) e.fatura = 'Escolha a fatura atestada'
  if (!form.dataPagamento) e.dataPagamento = 'Informe a data do pagamento'
  else if (!geral.value && fatura.value?.dataAteste && form.dataPagamento < fatura.value.dataAteste)
    e.dataPagamento = `Ateste em ${formatarData(fatura.value.dataAteste)}`
  const v = lerNumeroOuNulo(valorTexto.value)
  if (v == null || Number.isNaN(v) || v <= 0) e.valorDocumento = 'Informe o valor'
  const d = lerNumeroOuNulo(descontoTexto.value)
  if (d != null && Number.isNaN(d)) e.desconto = 'Valor inválido'
  else if (d != null && v && d >= v) e.desconto = 'Precisa ser menor que o valor'
  if (!e.valorDocumento && !e.desconto && fatura.value && valorPago.value != null && valorPago.value > saldoFatura(fatura.value))
    e.valorDocumento = `O ateste libera ${formatarMoeda(saldoFatura(fatura.value))}`
  if ((form.parcela == null) !== (form.totalParcelas == null)) e.parcela = 'Informe parcela e total'
  else if (form.parcela && form.totalParcelas && form.parcela > form.totalParcelas) e.parcela = 'Maior que o total'
  erros.value = e
  if (Object.keys(e).length) return
  try {
    await salvar.mutateAsync({
      id: editando.value?.id ?? null,
      versao: editando.value?.versao ?? null,
      paiId: pdId.value,
      dados: { ...form, valorDocumento: v, desconto: d ?? 0 },
    })
    aberto.value = false
  } catch (err) {
    erroGeral.value = err instanceof ErroApi ? err.message : 'Não foi possível salvar. Tente novamente.'
  }
}

function confirmarExclusao(g: Pagamento) {
  $q.dialog({
    title: `Excluir o pagamento de ${TIPOS_DOCUMENTO_PAGAMENTO[g.tipoDocumento].toLowerCase()} ${g.numeroDocumento}?`,
    message: 'O valor volta ao saldo da programação de desembolso.',
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(() => excluir.mutate(g.id, { onError: (err) => $q.notify({ type: 'negative', message: err.message }) }))
}

const colunas = colunasOrdenaveis([
  { name: 'documento', label: 'Documento', field: 'numeroDocumento', align: 'left' as const },
  { name: 'pd', label: 'Programação / empenho', field: 'programacaoDesembolso', align: 'left' as const },
  { name: 'data', label: 'Pagamento', field: 'dataPagamento', align: 'left' as const },
  { name: 'valor', label: 'Valor pago', field: 'valorPago', align: 'right' as const },
  { name: 'ob', label: 'Ordem bancária', field: 'ordemBancaria', align: 'left' as const },
  { name: 'acoes', label: 'Ações', field: 'id', align: 'right' as const, headerClasses: 'sr-only' },
])
</script>

<template>
  <div class="q-gutter-y-md">
    <div class="row justify-end">
      <q-btn unelevated color="primary" icon="sym_r_add" label="Incluir pagamento" :disable="execucao.programacoes.length === 0" @click="abrir(null)" />
    </div>
    <p v-if="semAteste.length" class="aviso">
      <q-icon name="sym_r_info" />
      <span>
        {{ semAteste.length === 1 ? 'Uma fatura ainda aguarda' : `${semAteste.length} faturas ainda aguardam` }} ateste e não
        {{ semAteste.length === 1 ? 'pode ser paga' : 'podem ser pagas' }}: {{ semAteste.map(nomeFatura).join(', ') }}. Conclua na aba Ateste de faturas.
      </span>
    </p>
    <p v-if="execucao.pagamentos.length === 0" class="texto-secundario">
      Nenhum pagamento.<template v-if="execucao.programacoes.length === 0"> Inclua uma programação de desembolso antes.</template>
    </p>
    <q-table v-else class="tabela-grp" flat bordered dense :rows="execucao.pagamentos" :columns="colunas" row-key="id" hide-bottom :pagination="{ rowsPerPage: 0 }">
      <template #body="{ row: g }: { row: Pagamento }">
        <q-tr>
          <q-td>
            {{ TIPOS_DOCUMENTO_PAGAMENTO[g.tipoDocumento] }} <span class="codigo">{{ g.numeroDocumento }}</span>
            <div class="texto-secundario">
              <template v-if="g.parcela">Parcela {{ g.parcela }}/{{ g.totalParcelas }}</template>
              <template v-if="g.recolhePrevidencia"> · recolhe INSS</template>
              <div v-if="!g.atesteId">Sem ateste ligado</div>
            </div>
          </q-td>
          <q-td><span class="codigo">{{ g.programacaoDesembolso }}</span><div class="texto-secundario codigo">{{ g.empenho }}</div></q-td>
          <q-td>{{ formatarData(g.dataPagamento) }}</q-td>
          <q-td class="text-right">
            <span class="codigo">{{ formatarMoeda(g.valorPago) }}</span>
            <div v-if="g.desconto" class="texto-secundario pequeno">documento {{ formatarMoeda(g.valorDocumento) }} − desconto {{ formatarMoeda(g.desconto) }}</div>
            <div v-if="g.movimentos.length" class="texto-secundario pequeno">estornado {{ formatarMoeda(valorOriginal(g.valorPago, g.movimentos) - g.valorPago) }}</div>
          </q-td>
          <q-td class="codigo">{{ g.ordemBancaria ?? '—' }}</q-td>
          <q-td class="text-right acoes">
            <MovimentosDocumento
              item="pagamento"
              :base="origem.base"
              :documento="{ id: g.id, nome: `pagamento ${g.numeroDocumento}`, data: g.dataPagamento, valor: g.valorPago }"
              :movimentos="g.movimentos"
              :saldo="g.valorPago"
            />
            <q-btn v-if="geral || !g.movimentos.length" flat dense round color="primary" icon="sym_r_edit" :aria-label="`Alterar pagamento ${g.numeroDocumento}`" @click="abrir(g)"><q-tooltip>Alterar</q-tooltip></q-btn>
            <q-btn v-if="podeExcluir && (geral || !g.movimentos.length)" flat dense round color="primary" icon="sym_r_delete" :aria-label="`Excluir pagamento ${g.numeroDocumento}`" @click="confirmarExclusao(g)"><q-tooltip>Excluir</q-tooltip></q-btn>
          </q-td>
        </q-tr>
      </template>
    </q-table>

    <q-dialog v-model="aberto">
      <q-card class="dialogo" role="dialog" aria-labelledby="titulo-pagamento">
        <q-form novalidate @submit.prevent="enviar">
          <q-card-section>
            <h2 id="titulo-pagamento" class="titulo-dialogo">{{ editando ? 'Alterar' : 'Incluir' }} pagamento</h2>
          </q-card-section>
          <q-card-section class="row q-col-gutter-md">
            <div class="col-12">
              <SelectPesquisavel v-if="!editando" v-model="pdId" :opcoes="opcoesPd" rotulo="Programação de desembolso *" />
              <p v-else>Programação de desembolso <span class="codigo">{{ editando.programacaoDesembolso }}</span></p>
              <p v-if="erros.pd" class="texto-alerta erro-campo">{{ erros.pd }}</p>
            </div>
            <div class="col-12">
              <q-checkbox
                v-if="geral"
                :model-value="pagarSemAteste"
                class="q-mb-sm"
                label="Pagar sem ateste (será pedida a sua justificativa)"
                @update:model-value="mudarSemAteste"
              />
              <div v-if="pagarSemAteste" class="row q-col-gutter-md">
                <q-select v-model="form.tipoDocumento" class="col-6" label="Documento *" outlined dense emit-value map-options :options="opcoesTipo" />
                <q-input v-model="form.numeroDocumento" class="col-6" label="Número *" outlined dense maxlength="30" :error="!!erros.numeroDocumento" :error-message="erros.numeroDocumento" />
              </div>
              <SelectPesquisavel v-else :model-value="form.atesteId" :opcoes="opcoesFatura" rotulo="Fatura atestada *" @update:model-value="(v) => escolherFatura(v as number | null)" />
              <p v-if="erros.fatura" class="texto-alerta erro-campo">{{ erros.fatura }}</p>
              <p v-if="fatura" class="texto-secundario q-mt-xs q-mb-none">
                Atestada em {{ formatarData(fatura.dataAteste!) }}. Valor liberado: {{ formatarMoeda(fatura.valorAPagar) }}<template v-if="fatura.pago">, já pago {{ formatarMoeda(fatura.pago) }}</template>.
              </p>
              <p v-else-if="!pagarSemAteste && opcoesFatura.length === 0" class="aviso q-mt-sm q-mb-none">
                <q-icon name="sym_r_info" /><span>Nenhuma fatura atestada com valor a pagar. Conclua o ateste na aba Ateste de faturas antes de registrar o pagamento.</span>
              </p>
            </div>
            <q-input v-model="form.ordemBancaria" class="col-12 col-sm-4" label="Ordem bancária" outlined dense maxlength="20" />
            <q-input v-if="!fatura?.dataEmissao" v-model="form.dataEmissao" class="col-6 col-sm-4" type="date" stack-label label="Emissão" outlined dense />
            <q-input v-model="form.dataVencimento" class="col-6 col-sm-4" type="date" stack-label label="Vencimento" outlined dense />
            <q-input v-model="form.dataPagamento" class="col-6 col-sm-4" type="date" stack-label label="Pagamento *" outlined dense :error="!!erros.dataPagamento" :error-message="erros.dataPagamento" />
            <q-input v-model="valorTexto" class="col-6 col-sm-4" label="Valor do documento (R$) *" inputmode="decimal" outlined dense :error="!!erros.valorDocumento" :error-message="erros.valorDocumento" />
            <q-input v-model="descontoTexto" class="col-6 col-sm-4" label="Desconto (R$)" inputmode="decimal" outlined dense :error="!!erros.desconto" :error-message="erros.desconto" />
            <div class="col-6 col-sm-4 valor-pago" aria-live="polite">
              Valor pago <strong>{{ valorPago != null ? formatarMoeda(valorPago) : '—' }}</strong>
            </div>
            <q-input v-model.number="form.parcela" class="col-3 col-sm-2" type="number" label="Parcela" outlined dense :error="!!erros.parcela" :error-message="erros.parcela" />
            <q-input v-model.number="form.totalParcelas" class="col-3 col-sm-2" type="number" label="de" outlined dense />
            <q-checkbox v-model="form.recolhePrevidencia" class="col-12 col-sm-8" label="Recolhimento de encargos previdenciários" />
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
.dialogo { width: 100%; max-width: 720px; }
.erro-campo { margin: 0.2rem 0 0; font-size: 0.8rem; }
.acoes { white-space: nowrap; }
.pequeno { font-size: 0.75rem; }
.valor-pago { display: flex; align-items: center; gap: 0.4rem; }
</style>
