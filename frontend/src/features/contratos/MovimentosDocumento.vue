<script setup lang="ts">
import { computed, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { moduloDaBase, useAcesso } from '../inicio/usuario'
import { formatarData, formatarMoeda, MESES } from '../receita/formato'
import {
  type ItemExecucao,
  lerNumeroOuNulo,
  type MovimentoExecucao,
  textoValor,
  type TipoMovimento,
  totalMeses,
  useMovimentarExecucao,
} from './execucao'

/**
 * Botões de reforço, anulação, estorno e cancelamento de um documento da execução, com o histórico.
 * O documento original não é apagado: só o valor vigente muda.
 */
const props = defineProps<{
  item: ItemExecucao
  base: string
  documento: { id: number; nome: string; data: string; valor: number }
  movimentos: MovimentoExecucao[]
  /** Quanto dá para estornar ou cancelar (nota, programação e pagamento). */
  saldo?: number
  /** O que fazer quando o saldo é menor que o valor do documento. */
  avisoSaldo?: string
  /** Quanto dá para anular em cada mês (só no empenho). */
  saldoMeses?: Record<string, number>
  /** Quanto ainda cabe de reforço (só no empenho). */
  limiteReforco?: number
  podeReforcar?: boolean
}>()

const TEXTOS: Record<TipoMovimento, { acao: string; nome: string; icone: string }> = {
  REFORCO: { acao: 'Reforçar', nome: 'Reforço', icone: 'sym_r_add_circle' },
  ANULACAO: { acao: 'Anular', nome: 'Anulação', icone: 'sym_r_do_not_disturb_on' },
  ESTORNO: { acao: 'Estornar', nome: 'Estorno', icone: 'sym_r_undo' },
  CANCELAMENTO: { acao: 'Cancelar', nome: 'Cancelamento', icone: 'sym_r_undo' },
}
const EFEITO: Record<ItemExecucao, string> = {
  empenho: 'O valor anulado volta ao saldo da dotação.',
  nota: 'O valor volta ao saldo do empenho no mês da nota.',
  programacao: 'O valor volta ao saldo da nota de lançamento.',
  pagamento: 'O valor volta ao saldo da programação de desembolso e da fatura atestada.',
}

const podeEditar = useAcesso(() => moduloDaBase(props.base)).editar
const movimentar = useMovimentarExecucao(props.item)

const acoes = computed<TipoMovimento[]>(() => {
  if (!podeEditar.value) return []
  if (props.item === 'empenho') {
    return [...(props.podeReforcar ? ['REFORCO' as const] : []), ...(props.documento.valor > 0 ? ['ANULACAO' as const] : [])]
  }
  if (props.documento.valor <= 0) return []
  return [props.item === 'programacao' ? 'CANCELAMENTO' : 'ESTORNO']
})

const tipo = ref<TipoMovimento>('ESTORNO')
const aberto = ref(false)
const historico = ref(false)
const numero = ref('')
const data = ref<string | null>(null)
const valorTexto = ref('')
const mesesTexto = ref<string[]>([])
const motivo = ref('')
const erros = ref<Record<string, string>>({})
const erroGeral = ref<string | null>(null)

const doEmpenho = computed(() => props.item === 'empenho')
const saldoDoMes = (i: number) => props.saldoMeses?.[String(i + 1)] ?? 0
const saldoTotal = computed(() =>
  doEmpenho.value ? totalMeses(props.saldoMeses ?? {}) : Math.round((props.saldo ?? 0) * 100) / 100,
)
const semSaldo = computed(() => tipo.value !== 'REFORCO' && saldoTotal.value <= 0)
const valoresMeses = computed(() => mesesTexto.value.map(lerNumeroOuNulo))
const total = computed(() => totalMeses(Object.fromEntries(valoresMeses.value.map((v, i) => [i + 1, Number.isNaN(v) ? 0 : v]))))

function abrir(t: TipoMovimento) {
  tipo.value = t
  numero.value = ''
  data.value = null
  valorTexto.value = doEmpenho.value ? '' : textoValor(saldoTotal.value)
  mesesTexto.value = Array(12).fill('')
  motivo.value = ''
  erros.value = {}
  erroGeral.value = null
  aberto.value = true
}

function anularTudo() {
  mesesTexto.value = MESES.map((_, i) => textoValor(saldoDoMes(i)))
}

async function enviar() {
  const e: Record<string, string> = {}
  if (!data.value) e.data = 'Informe a data'
  else if (data.value < props.documento.data) e.data = `Documento de ${formatarData(props.documento.data)}`
  if (!motivo.value.trim()) e.motivo = 'Informe o motivo'
  const meses: Record<string, number> = {}
  const valor = lerNumeroOuNulo(valorTexto.value)
  if (doEmpenho.value) {
    valoresMeses.value.forEach((v, i) => {
      if (Number.isNaN(v)) e[`mes${i + 1}`] = 'Valor inválido'
      else if (v && tipo.value === 'ANULACAO' && v > saldoDoMes(i)) e[`mes${i + 1}`] = `Até ${formatarMoeda(saldoDoMes(i))}`
      else if (v) meses[String(i + 1)] = v
    })
    if (!total.value && !Object.keys(e).some((k) => k.startsWith('mes'))) e.meses = 'Informe o valor de ao menos um mês'
  } else if (valor == null || Number.isNaN(valor) || valor <= 0) e.valor = 'Informe o valor'
  else if (valor > saldoTotal.value) e.valor = `Até ${formatarMoeda(saldoTotal.value)}`
  erros.value = e
  if (Object.keys(e).length) return
  erroGeral.value = null
  try {
    await movimentar.mutateAsync({
      id: props.documento.id,
      tipo: tipo.value,
      dados: {
        numero: numero.value.trim() || null,
        data: data.value,
        motivo: motivo.value.trim(),
        ...(doEmpenho.value ? { meses } : { valor }),
      },
    })
    aberto.value = false
  } catch (err) {
    erroGeral.value = err instanceof ErroApi ? err.message : 'Não foi possível salvar. Tente novamente.'
  }
}

const mesesDo = (m: MovimentoExecucao) =>
  Object.entries(m.meses).map(([mes, v]) => `${MESES[Number(mes) - 1]} ${formatarMoeda(v)}`).join(', ')
const titulo = computed(() => `${TEXTOS[tipo.value].acao} ${props.documento.nome}`)
</script>

<template>
  <q-btn
    v-if="movimentos.length"
    flat
    dense
    round
    color="primary"
    icon="sym_r_history"
    :aria-label="`Histórico: ${documento.nome}`"
    @click="historico = true"
  >
    <q-tooltip>Histórico</q-tooltip>
  </q-btn>
  <q-btn
    v-for="t in acoes"
    :key="t"
    flat
    dense
    round
    color="primary"
    :icon="TEXTOS[t].icone"
    :aria-label="`${TEXTOS[t].acao} ${documento.nome}`"
    @click="abrir(t)"
  >
    <q-tooltip>{{ TEXTOS[t].acao }}</q-tooltip>
  </q-btn>

  <q-dialog v-model="aberto">
    <q-card class="dialogo" role="dialog" :aria-label="titulo">
      <q-form novalidate @submit.prevent="enviar">
        <q-card-section>
          <h2 class="titulo-dialogo">{{ titulo }}</h2>
          <p class="texto-secundario q-mb-none">
            <template v-if="tipo === 'REFORCO'">O valor é somado ao empenho.</template>
            <template v-else>{{ EFEITO[item] }}</template>
            O documento original continua no histórico, e este lançamento não pode ser alterado depois.
          </p>
        </q-card-section>
        <q-card-section class="row q-col-gutter-md">
          <p v-if="semSaldo" class="col-12 aviso aviso--alerta q-mb-none">
            <q-icon name="sym_r_warning" />
            <span>Não há saldo. {{ doEmpenho ? 'Todo o empenho já foi liquidado: estorne a nota de lançamento antes.' : avisoSaldo }}</span>
          </p>
          <template v-else>
            <p v-if="!doEmpenho && saldoTotal < documento.valor" class="col-12 aviso q-mb-none">
              <q-icon name="sym_r_info" /><span>Dá para devolver até {{ formatarMoeda(saldoTotal) }}. {{ avisoSaldo }}</span>
            </p>
            <q-input v-model="data" class="col-6 col-sm-4" type="date" stack-label label="Data *" outlined dense :error="!!erros.data" :error-message="erros.data" />
            <q-input v-model="numero" class="col-6 col-sm-4" label="Número do documento" outlined dense maxlength="30" />
            <q-input v-if="!doEmpenho" v-model="valorTexto" class="col-12 col-sm-4" label="Valor (R$) *" inputmode="decimal" outlined dense :error="!!erros.valor" :error-message="erros.valor" />
            <div v-else class="col-12">
              <fieldset class="bloco">
                <legend>{{ tipo === 'REFORCO' ? 'Reforço por mês (R$)' : 'Anulação por mês (R$)' }}</legend>
                <div class="row q-col-gutter-sm">
                  <template v-for="(nome, i) in MESES" :key="nome">
                    <q-input
                      v-if="tipo === 'REFORCO' || saldoDoMes(i) > 0"
                      v-model="mesesTexto[i]"
                      class="col-6 col-sm-4"
                      :label="nome"
                      inputmode="decimal"
                      outlined
                      dense
                      :hint="tipo === 'ANULACAO' ? `até ${formatarMoeda(saldoDoMes(i))}` : undefined"
                      :error="!!erros[`mes${i + 1}`]"
                      :error-message="erros[`mes${i + 1}`]"
                    />
                  </template>
                </div>
                <div class="row items-center justify-between q-mt-sm">
                  <q-btn v-if="tipo === 'ANULACAO'" flat dense no-caps color="primary" icon="sym_r_done_all" label="Anular todo o saldo" @click="anularTudo" />
                  <span v-else />
                  <span>Total <strong>{{ formatarMoeda(total) }}</strong></span>
                </div>
                <p v-if="erros.meses" class="texto-alerta erro-campo">{{ erros.meses }}</p>
                <p v-if="tipo === 'REFORCO' && limiteReforco != null && total > limiteReforco" class="aviso aviso--alerta q-mt-sm q-mb-none">
                  <q-icon name="sym_r_warning" />Passa do saldo disponível para reforço ({{ formatarMoeda(limiteReforco) }}).
                </p>
              </fieldset>
            </div>
            <q-input v-model="motivo" class="col-12" type="textarea" autogrow label="Motivo *" outlined dense maxlength="1000" :error="!!erros.motivo" :error-message="erros.motivo" />
          </template>
          <p v-if="erroGeral" role="alert" class="col-12 aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erroGeral }}</p>
        </q-card-section>
        <q-card-actions align="right" class="q-pa-md">
          <q-btn v-close-popup outline color="primary" label="Voltar" />
          <q-btn v-if="!semSaldo" type="submit" unelevated color="primary" :label="`Registrar ${TEXTOS[tipo].nome.toLowerCase()}`" :loading="movimentar.isPending.value" />
        </q-card-actions>
      </q-form>
    </q-card>
  </q-dialog>

  <q-dialog v-model="historico">
    <q-card class="dialogo" role="dialog" :aria-label="`Histórico: ${documento.nome}`">
      <q-card-section>
        <h2 class="titulo-dialogo">Histórico: {{ documento.nome }}</h2>
      </q-card-section>
      <q-card-section class="q-pt-none">
        <ul class="historico">
          <li v-for="m in movimentos" :key="m.id">
            <div class="row justify-between">
              <strong>{{ TEXTOS[m.tipo].nome }} em {{ formatarData(m.data) }}</strong>
              <span class="codigo">{{ m.tipo === 'REFORCO' ? '+' : '−' }} {{ formatarMoeda(m.valor) }}</span>
            </div>
            <div class="motivo">{{ m.motivo }}</div>
            <div class="texto-secundario pequeno">
              <template v-if="mesesDo(m)">{{ mesesDo(m) }} · </template>
              <template v-if="m.numero">nº {{ m.numero }} · </template>
              registrado por {{ m.registradoPor }} em {{ formatarData(m.registradoEm.slice(0, 10)) }}
            </div>
          </li>
        </ul>
        <p class="row justify-between q-mb-none"><span>Valor vigente</span><strong>{{ formatarMoeda(documento.valor) }}</strong></p>
      </q-card-section>
      <q-card-actions align="right" class="q-pa-md">
        <q-btn v-close-popup outline color="primary" label="Fechar" />
      </q-card-actions>
    </q-card>
  </q-dialog>
</template>

<style scoped>
.dialogo { width: 100%; max-width: 620px; }
.bloco { border: 1px solid var(--grp-interface); border-radius: 8px; padding: 0.5rem 1rem 0.75rem; margin: 0; }
.bloco legend { color: var(--grp-primario); font-weight: 700; padding: 0 0.4rem; }
.erro-campo { margin: 0.2rem 0 0; font-size: 0.8rem; }
.historico { list-style: none; margin: 0; padding: 0; }
.historico li { border-bottom: 1px solid var(--grp-borda); padding: 0 0 0.6rem; margin-bottom: 0.6rem; }
.motivo { white-space: pre-line; overflow-wrap: anywhere; }
.pequeno { font-size: 0.8rem; }
</style>
