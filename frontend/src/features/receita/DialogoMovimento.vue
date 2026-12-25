<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ErroApi } from '../../api/cliente'
import {
  type Arrecadacao,
  nomeMovimento,
  textoNatureza,
  type TipoMovimento,
  useMovimentarArrecadacao,
  useMovimentosDe,
} from './arrecadacao'
import { opcaoDe, useRegrasSistema, vigenteEm } from '../tabelas/regras'
import { formatarData, formatarMoeda, hojeIso, lerValor, MESES } from './formato'

/** Estorno, restituição e dedução de um lançamento, com o histórico. O valor recebido não muda. */
const props = defineProps<{ receita: Arrecadacao | null; podeLancar: boolean }>()
const emit = defineEmits<{ fechar: []; registrado: [texto: string] }>()

const aberto = computed({
  get: () => props.receita !== null,
  set: (v) => {
    if (!v) emit('fechar')
  },
})
const movimentar = useMovimentarArrecadacao()
const historico = useMovimentosDe(() => (props.receita?.valorDevolvido ? props.receita.id : null))

const hoje = hojeIso()
const form = reactive({ tipo: 'ESTORNO' as TipoMovimento, data: hoje, competencia: 1, valor: '', numero: '', motivo: '' })
const erros = ref<Record<string, string>>({})
const erroGeral = ref<string | null>(null)

const transferencia = computed(() => props.receita?.tipo === 'TRANSFERENCIA_TESOURO')
const formulario = computed(() => props.podeLancar && (props.receita?.valorLiquido ?? 0) > 0)
const opcoesTipo = computed(() =>
  (transferencia.value ? (['ESTORNO', 'RESTITUICAO'] as const) : (['ESTORNO', 'RESTITUICAO', 'DEDUCAO'] as const)).map(
    (value) => ({ value, label: nomeMovimento(value, props.receita?.tipo ?? 'RECEITA') }),
  ),
)
const explicacao = computed(() => {
  if (form.tipo === 'ESTORNO') return 'Desfaz um lançamento feito errado, no todo ou em parte.'
  if (form.tipo === 'DEDUCAO') return 'Parte da receita que não fica com a Defensoria.'
  return transferencia.value ? 'Dinheiro devolvido ao Tesouro.' : 'Dinheiro devolvido a quem pagou.'
})
/** Em ano diferente do da receita, vale a regra do sistema em vigor na data (Tabelas, Regras do sistema). */
const REGRAS: Record<TipoMovimento, string> = {
  ESTORNO: 'RECEITA_ESTORNO_ANO_ANTERIOR',
  RESTITUICAO: 'RECEITA_RESTITUICAO_ANO_ANTERIOR',
  DEDUCAO: 'RECEITA_DEDUCAO_ANO_ANTERIOR',
}
const regras = useRegrasSistema()
const regraAnoAnterior = computed(() => {
  if (!props.receita || !form.data || Number(form.data.slice(0, 4)) <= props.receita.exercicio) return null
  const regra = regras.data.value?.regras?.find((r) => r.codigo === REGRAS[form.tipo])
  return regra ? opcaoDe(regra, vigenteEm(regra, form.data)?.valor) : null
})
const opcoesMes = MESES.map((label, i) => ({ value: i + 1, label }))

/** Mês da data, sem voltar para antes da competência da receita no mesmo ano. */
function mesSugerido(data: string) {
  const [ano, mes] = data.split('-').map(Number)
  const r = props.receita
  return r && ano === r.exercicio ? Math.max(mes, r.competencia) : mes || 1
}

watch(
  () => props.receita,
  (r) => {
    if (!r) return
    Object.assign(form, {
      tipo: 'ESTORNO',
      data: hoje,
      competencia: mesSugerido(hoje),
      valor: r.valorLiquido.toLocaleString('pt-BR', { minimumFractionDigits: 2 }),
      numero: '',
      motivo: '',
    })
    erros.value = {}
    erroGeral.value = null
  },
  { immediate: true },
)

function aoMudarData(v: string | number | null) {
  if (v) form.competencia = mesSugerido(String(v))
}

async function registrar() {
  const r = props.receita
  if (!r) return
  const e: Record<string, string> = {}
  const valor = lerValor(form.valor ?? '')
  if (!form.data) e.data = 'Informe a data'
  else if (form.data < r.dataCredito) e.data = `O crédito é de ${formatarData(r.dataCredito)}`
  else if (form.data > hoje) e.data = 'A data não pode ser futura'
  if (Number.isNaN(valor) || valor <= 0) e.valor = 'Informe o valor'
  else if (valor > r.valorLiquido) e.valor = `Até ${formatarMoeda(r.valorLiquido)}`
  if (!form.motivo.trim()) e.motivo = 'Informe o motivo'
  erros.value = e
  erroGeral.value = null
  if (Object.keys(e).length) return
  try {
    await movimentar.mutateAsync({
      id: r.id,
      dados: {
        tipo: form.tipo,
        data: form.data,
        competencia: form.competencia,
        valor,
        numeroDocumento: form.numero.trim() || null,
        motivo: form.motivo.trim(),
      },
    })
    emit('registrado', `${nomeMovimento(form.tipo, r.tipo)} de ${formatarMoeda(valor)}`)
    emit('fechar')
  } catch (err) {
    erroGeral.value = err instanceof ErroApi ? err.message : 'Não foi possível salvar. Tente de novo.'
  }
}
</script>

<template>
  <q-dialog v-model="aberto">
    <q-card v-if="receita" class="dialogo" role="dialog" aria-labelledby="titulo-movimento">
      <q-form novalidate @submit.prevent="registrar">
        <q-card-section>
          <h2 id="titulo-movimento" class="titulo-dialogo">
            {{ formulario ? (transferencia ? 'Estorno ou devolução' : 'Estorno, restituição ou dedução') : 'Histórico do lançamento' }}
          </h2>
          <p class="q-mb-none">
            {{ formatarMoeda(receita.valor) }} de {{ formatarData(receita.dataCredito) }} ({{ textoNatureza(receita) }}).
            <template v-if="receita.valorDevolvido > 0">Restam <strong>{{ formatarMoeda(receita.valorLiquido) }}</strong>.</template>
          </p>
        </q-card-section>

        <q-card-section v-if="receita.valorDevolvido > 0" class="q-pt-none">
          <p v-if="historico.isPending.value" class="texto-secundario">Carregando…</p>
          <p v-else-if="historico.error.value" class="texto-alerta">Não foi possível carregar o histórico.</p>
          <ul v-else class="historico">
            <li v-for="m in historico.data.value" :key="m.id">
              <div class="row justify-between">
                <strong>{{ nomeMovimento(m.tipo, receita.tipo) }} em {{ formatarData(m.data) }}</strong>
                <span class="codigo">− {{ formatarMoeda(m.valor) }}</span>
              </div>
              <div class="motivo">{{ m.motivo }}</div>
              <div class="texto-secundario pequeno">
                <template v-if="m.diminuiReceita">Competência {{ MESES[m.competencia - 1].toLowerCase() }} de {{ m.exercicio }} ·</template>
                <template v-else>Não entra nos totais ·</template>
                <template v-if="m.numeroDocumento">nº {{ m.numeroDocumento }} · </template>
                registrado por {{ m.registradoPor }} em {{ new Date(m.registradoEm).toLocaleDateString('pt-BR') }}
              </div>
            </li>
          </ul>
        </q-card-section>

        <q-card-section v-if="formulario" class="row q-col-gutter-md q-pt-none">
          <div class="col-12">
            <q-option-group v-model="form.tipo" :options="opcoesTipo" inline color="primary" aria-label="Tipo" />
            <p class="texto-secundario q-mb-none">
              {{ explicacao }} {{ regraAnoAnterior?.explicacao ?? 'O valor sai dos totais no mês de competência abaixo, sem mudar os meses anteriores.' }}
              Este lançamento não pode ser alterado depois.
            </p>
          </div>
          <q-input
            v-model="form.data"
            class="col-12 col-sm-6"
            type="date"
            label="Data *"
            stack-label
            outlined
            dense
            :max="hoje"
            :error="!!erros.data"
            :error-message="erros.data"
            @update:model-value="aoMudarData"
          />
          <q-select v-if="regraAnoAnterior?.valor !== 'ANO_DA_RECEITA'" v-model="form.competencia" class="col-12 col-sm-6" label="Mês de competência *" :options="opcoesMes" emit-value map-options outlined dense />
          <q-input v-model="form.valor" class="col-12 col-sm-6" label="Valor (R$) *" inputmode="decimal" input-class="text-right codigo" outlined dense :error="!!erros.valor" :error-message="erros.valor" />
          <q-input v-model="form.numero" class="col-12 col-sm-6" label="Número do documento" maxlength="60" outlined dense />
          <q-input v-model="form.motivo" class="col-12" type="textarea" rows="2" label="Motivo *" maxlength="500" outlined dense :error="!!erros.motivo" :error-message="erros.motivo" />
          <div v-if="erroGeral" class="col-12">
            <p role="alert" class="aviso aviso--alerta q-mb-none"><q-icon name="sym_r_error" />{{ erroGeral }}</p>
          </div>
        </q-card-section>
        <q-card-actions align="right" class="q-pa-md">
          <q-btn v-close-popup outline color="primary" :label="formulario ? 'Cancelar' : 'Fechar'" />
          <q-btn v-if="formulario" type="submit" unelevated color="primary" :label="`Registrar ${nomeMovimento(form.tipo, receita.tipo).toLowerCase().replace('tesouro', 'Tesouro')}`" :loading="movimentar.isPending.value" />
        </q-card-actions>
      </q-form>
    </q-card>
  </q-dialog>
</template>

<style scoped>
.dialogo { width: 100%; max-width: 620px; }
.historico { list-style: none; margin: 0; padding: 0; }
.historico li { border-bottom: 1px solid var(--grp-borda); padding: 0 0 0.6rem; margin-bottom: 0.6rem; }
.motivo { white-space: pre-line; overflow-wrap: anywhere; }
.pequeno { font-size: 0.8rem; }
</style>
