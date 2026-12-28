<script setup lang="ts">
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { computed, reactive, ref, watch } from 'vue'
import { ErroApi } from '../../api/cliente'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { useAcesso, useAdministradorGeral } from '../inicio/usuario'
import { formatarData, formatarMoeda, lerValor } from '../receita/formato'
import {
  type Aditivo,
  type Contrato,
  calcularDataFinal,
  type DadosAditivo,
  diaSeguinte,
  type EspecieAditivo,
  opcoesApoio,
  useAditivos,
  useExcluirAditivo,
  useItensApoio,
  useSalvarAditivo,
  valorReajuste,
} from './contratos'

/** Aba "Aditivos e reajustes": termos aditivos (valor e/ou prazo) e apostilamentos de reajuste. */
const props = defineProps<{ contrato: Contrato }>()
const $q = useQuasar()

const consulta = useAditivos(() => props.contrato.id)
const resumo = computed(() => consulta.data.value ?? null)
const tipos = useItensApoio('TIPO_ADITIVO')
const indices = useItensApoio('INDICE_REAJUSTE')
const garantias = useItensApoio('MODALIDADE_GARANTIA')
const salvar = useSalvarAditivo(() => props.contrato.id)
const excluir = useExcluirAditivo()
const podeExcluir = useAcesso('contratos').completo
const geral = useAdministradorGeral()
const vigente = computed(() => props.contrato.situacao === 'AGUARDANDO_ORDEM_SERVICO' || props.contrato.situacao === 'EM_EXECUCAO')

type Efeito = 'NENHUM' | 'ACRESCIMO' | 'SUPRESSAO'

const aberto = ref(false)
const editando = ref<Aditivo | null>(null)
const form = reactive<DadosAditivo>(vazio('ADITIVO'))
const efeito = ref<Efeito>('NENHUM')
const prorroga = ref(false)
const valorTexto = ref('')
const percentualTexto = ref('')
const garantiaPercentualTexto = ref('')
const garantiaValorTexto = ref('')
const erros = ref<Record<string, string>>({})
const erroGeral = ref<string | null>(null)

function vazio(especie: EspecieAditivo): DadosAditivo {
  return {
    especie,
    nome: '',
    tipoAditivoId: null,
    indiceReajusteId: null,
    percentualIndice: null,
    valor: 0,
    dataAssinatura: null,
    dataPublicacao: null,
    dataInicioVigencia: null,
    prazoVigencia: null,
    unidadePrazo: 'MESES',
    comGarantia: false,
    garantiaPercentual: null,
    garantiaValor: null,
    garantiaModalidadeId: null,
    garantiaDataRecebimento: null,
    garantiaDataValidade: null,
    garantiaComDevolucao: false,
    garantiaDataDevolucao: null,
    observacao: null,
  }
}

const decimal = (n: number | null, casas = 2) =>
  n == null ? '' : n.toLocaleString('pt-BR', { minimumFractionDigits: casas, maximumFractionDigits: 4 })

/** Número com vírgula e até 4 casas (percentual do índice pode ser 4,5678). */
function lerDecimal(texto: string): number {
  const limpo = texto.trim().replace(/\s|%/g, '')
  if (!limpo) return NaN
  const n = limpo.includes(',') ? limpo.replace(/\./g, '').replace(',', '.') : limpo
  return /^-?\d+(\.\d{1,4})?$/.test(n) ? Number(n) : NaN
}

function sugerirNome(especie: EspecieAditivo): string {
  const itens = resumo.value?.itens ?? []
  const n = itens.filter((a) => a.especie === especie).length + 1
  return especie === 'ADITIVO' ? `${n}º Termo Aditivo` : `${n}º Reajuste`
}

function abrir(a: Aditivo | null, especie: EspecieAditivo = 'ADITIVO') {
  editando.value = a
  const e = a?.especie ?? especie
  Object.assign(form, vazio(e), a ? {
    nome: a.nome,
    tipoAditivoId: a.tipoAditivo?.id ?? null,
    indiceReajusteId: a.indiceReajuste?.id ?? null,
    percentualIndice: a.percentualIndice,
    valor: a.valor,
    dataAssinatura: a.dataAssinatura,
    dataPublicacao: a.dataPublicacao,
    dataInicioVigencia: a.dataInicioVigencia,
    prazoVigencia: a.prazoVigencia,
    unidadePrazo: a.unidadePrazo ?? 'MESES',
    comGarantia: a.comGarantia,
    garantiaPercentual: a.garantiaPercentual,
    garantiaValor: a.garantiaValor,
    garantiaModalidadeId: a.garantiaModalidade?.id ?? null,
    garantiaDataRecebimento: a.garantiaDataRecebimento,
    garantiaDataValidade: a.garantiaDataValidade,
    garantiaComDevolucao: a.garantiaComDevolucao,
    garantiaDataDevolucao: a.garantiaDataDevolucao,
    observacao: a.observacao,
  } : {
    nome: sugerirNome(e),
    indiceReajusteId: e === 'REAJUSTE' ? (props.contrato.indiceReajuste?.id ?? null) : null,
  })
  efeito.value = !a || a.valor === 0 ? 'NENHUM' : a.valor > 0 ? 'ACRESCIMO' : 'SUPRESSAO'
  prorroga.value = !!a?.prazoVigencia
  valorTexto.value = a && a.valor !== 0 ? decimal(Math.abs(a.valor)) : ''
  percentualTexto.value = decimal(a?.percentualIndice ?? null, 0)
  garantiaPercentualTexto.value = decimal(a?.garantiaPercentual ?? null, 0)
  garantiaValorTexto.value = decimal(a?.garantiaValor ?? null)
  erros.value = {}
  erroGeral.value = null
  aberto.value = true
}

watch(prorroga, (sim) => {
  if (sim && !form.dataInicioVigencia) form.dataInicioVigencia = diaSeguinte(props.contrato.dataFinalAtual)
})

const dataFinalProrrogacao = computed(() =>
  prorroga.value ? calcularDataFinal(form.dataInicioVigencia, form.prazoVigencia, form.unidadePrazo ?? 'MESES') : null,
)

/** Base do reajuste: valor atual do contrato sem o próprio reajuste (quando alterando). */
const baseReajuste = computed(() => props.contrato.valorAtual - (editando.value?.especie === 'REAJUSTE' ? editando.value.valor : 0))
const valorSugerido = computed(() => {
  const p = lerDecimal(percentualTexto.value)
  return Number.isNaN(p) ? null : valorReajuste(baseReajuste.value, p)
})

function usarSugerido() {
  if (valorSugerido.value != null) valorTexto.value = decimal(Math.abs(valorSugerido.value))
}

/** Percentual que o novo valor representa sobre o valor original (para conferir na hora). */
const percentualDoValor = computed(() => {
  const v = lerValor(valorTexto.value)
  if (Number.isNaN(v) || !props.contrato.valorOriginal) return null
  return (v * 100) / props.contrato.valorOriginal
})

async function enviar() {
  const e: Record<string, string> = {}
  if (!form.nome.trim()) e.nome = 'Informe o nome'
  let valor = 0
  if (form.especie === 'REAJUSTE') {
    const p = lerDecimal(percentualTexto.value)
    if (!form.indiceReajusteId) e.indiceReajusteId = 'Informe o índice'
    if (Number.isNaN(p)) e.percentualIndice = 'Informe o percentual (até 4 casas)'
    else form.percentualIndice = p
    const v = valorTexto.value.trim() ? lerValor(valorTexto.value.replace(/^-/, '')) : NaN
    if (Number.isNaN(v)) e.valor = 'Informe o valor do reajuste'
    else valor = p < 0 ? -v : v
  } else {
    if (!form.tipoAditivoId) e.tipoAditivoId = 'Informe o tipo do aditivo'
    if (efeito.value !== 'NENHUM') {
      const v = lerValor(valorTexto.value)
      if (Number.isNaN(v) || v === 0) e.valor = 'Informe o valor'
      else valor = efeito.value === 'SUPRESSAO' ? -v : v
    }
    if (prorroga.value) {
      if (!form.dataInicioVigencia) e.dataInicioVigencia = 'Informe o início'
      if (!form.prazoVigencia || form.prazoVigencia < 1) e.prazoVigencia = 'Informe o prazo'
    }
  }
  if (form.dataAssinatura && form.dataPublicacao && form.dataPublicacao < form.dataAssinatura) {
    e.dataPublicacao = 'Não pode ser anterior à assinatura'
  }
  if (form.comGarantia) {
    const gp = garantiaPercentualTexto.value.trim() ? lerValor(garantiaPercentualTexto.value) : null
    const gv = garantiaValorTexto.value.trim() ? lerValor(garantiaValorTexto.value) : null
    if (gp != null && Number.isNaN(gp)) e.garantiaPercentual = 'Percentual inválido'
    if (gv != null && Number.isNaN(gv)) e.garantiaValor = 'Valor inválido'
    if (gp == null && gv == null) e.garantiaPercentual = 'Informe o percentual ou o valor'
    if (!form.garantiaModalidadeId) e.garantiaModalidadeId = 'Informe a modalidade'
    if (form.garantiaDataRecebimento && form.garantiaDataValidade && form.garantiaDataValidade < form.garantiaDataRecebimento)
      e.garantiaDataValidade = 'Não pode ser anterior ao recebimento'
    form.garantiaPercentual = gp
    form.garantiaValor = gv
  }
  erros.value = e
  if (Object.keys(e).length) return

  const comPrazo = form.especie === 'ADITIVO' && prorroga.value
  const dados: DadosAditivo = {
    ...form,
    nome: form.nome.trim(),
    valor,
    tipoAditivoId: form.especie === 'ADITIVO' ? form.tipoAditivoId : null,
    indiceReajusteId: form.especie === 'REAJUSTE' ? form.indiceReajusteId : null,
    percentualIndice: form.especie === 'REAJUSTE' ? form.percentualIndice : null,
    dataInicioVigencia: form.especie === 'REAJUSTE' || comPrazo ? form.dataInicioVigencia : null,
    prazoVigencia: comPrazo ? form.prazoVigencia : null,
    unidadePrazo: comPrazo ? form.unidadePrazo : null,
    garantiaPercentual: form.comGarantia ? form.garantiaPercentual : null,
    garantiaValor: form.comGarantia ? form.garantiaValor : null,
    garantiaModalidadeId: form.comGarantia ? form.garantiaModalidadeId : null,
    garantiaDataDevolucao: form.garantiaComDevolucao ? form.garantiaDataDevolucao : null,
  }
  try {
    await salvar.mutateAsync({ id: editando.value?.id ?? null, versao: editando.value?.versao ?? null, dados })
    aberto.value = false
  } catch (err) {
    erroGeral.value = err instanceof ErroApi ? err.message : 'Não foi possível salvar. Tente novamente.'
  }
}

function confirmarExclusao(a: Aditivo) {
  $q.dialog({
    title: `Excluir ${a.nome}?`,
    message: 'A vigência e o valor atualizados do contrato serão recalculados sem ele.',
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(() => excluir.mutate(a.id))
}

const sinal = (v: number) => (v > 0 ? '+ ' : v < 0 ? '− ' : '')
const pct = (v: number | null) => (v == null ? '' : `${v.toLocaleString('pt-BR', { maximumFractionDigits: 2 })}%`)

const colunas = colunasOrdenaveis([
  { name: 'nome', label: 'Aditivo / reajuste', field: 'nome', align: 'left' as const },
  { name: 'valor', label: 'Valor', field: 'valor', align: 'right' as const },
  { name: 'vigencia', label: 'Vigência', field: 'dataFinal', align: 'left' as const },
  { name: 'garantia', label: 'Garantia', field: 'comGarantia', align: 'left' as const },
  { name: 'alterado', label: 'Alterado por/data', field: 'alteradoEm', align: 'left' as const },
  { name: 'acoes', label: 'Ações', field: 'id', align: 'right' as const, headerClasses: 'sr-only' },
])
</script>

<template>
  <div class="q-gutter-y-md">
    <div class="row justify-between items-center q-gutter-sm">
      <p class="texto-secundario q-mb-none">
        Termos aditivos (acréscimo, supressão, prorrogação) e reajustes do contrato.
      </p>
      <div v-if="vigente || geral" class="row q-gutter-sm">
        <q-btn outline color="primary" icon="sym_r_trending_up" label="Incluir reajuste" @click="abrir(null, 'REAJUSTE')" />
        <q-btn unelevated color="primary" icon="sym_r_add" label="Incluir aditivo" @click="abrir(null, 'ADITIVO')" />
      </div>
    </div>
    <p v-if="!vigente && !geral" class="aviso">
      <q-icon name="sym_r_info" />Contrato encerrado ou rescindido: não recebe novos aditivos nem reajustes.
    </p>

    <p v-if="consulta.isPending.value" class="texto-secundario">Carregando…</p>
    <template v-else-if="resumo">
      <dl class="resumo" aria-label="Resumo dos aditivos">
        <div><dt>Valor original</dt><dd>{{ formatarMoeda(resumo.valorOriginal) }}</dd></div>
        <div>
          <dt>Acréscimos</dt>
          <dd>{{ formatarMoeda(resumo.acrescimos) }} <span class="texto-secundario">{{ pct(resumo.percentualAcrescimos) }}</span></dd>
        </div>
        <div>
          <dt>Supressões</dt>
          <dd>{{ formatarMoeda(resumo.supressoes) }} <span class="texto-secundario">{{ pct(resumo.percentualSupressoes) }}</span></dd>
        </div>
        <div><dt>Reajustes</dt><dd>{{ formatarMoeda(resumo.reajustes) }}</dd></div>
        <div class="destaque"><dt>Valor atualizado</dt><dd>{{ formatarMoeda(resumo.valorAtual) }}</dd></div>
        <div class="destaque">
          <dt>Vigência atual</dt>
          <dd>
            até {{ formatarData(resumo.dataFinalAtual) }}
            <span v-if="resumo.dataFinalAtual !== resumo.dataFinal" class="texto-secundario">
              (original {{ formatarData(resumo.dataFinal) }})
            </span>
          </dd>
        </div>
      </dl>
      <p v-if="resumo.acimaDoLimite" role="status" class="aviso aviso--alerta">
        <q-icon name="sym_r_warning" />
        Os acréscimos somam {{ pct(resumo.percentualAcrescimos) }} do valor original, acima do limite de
        {{ pct(resumo.limiteAcrescimo) }} da Lei 14.133/2021 (art. 125). Confira a justificativa no processo.
      </p>

      <p v-if="resumo.itens.length === 0" class="texto-secundario">Nenhum aditivo ou reajuste incluído.</p>
      <q-table
        v-else
        class="tabela-grp"
        flat
        bordered
        dense
        :rows="resumo.itens"
        :columns="colunas"
        row-key="id"
        hide-bottom
        :pagination="{ rowsPerPage: 0 }"
      >
        <template #body="{ row: a }: { row: Aditivo }">
          <q-tr>
            <q-td class="quebra">
              <div class="text-weight-medium">{{ a.nome }}</div>
              <div class="texto-secundario">
                <template v-if="a.especie === 'REAJUSTE'">
                  Reajuste · {{ a.indiceReajuste?.descricao }} {{ pct(a.percentualIndice) }}
                </template>
                <template v-else>{{ a.tipoAditivo?.descricao }}</template>
                <template v-if="a.dataAssinatura"> · assinado em {{ formatarData(a.dataAssinatura) }}</template>
              </div>
            </q-td>
            <q-td class="text-right">
              <template v-if="a.valor !== 0">
                <span class="codigo">{{ sinal(a.valor) }}{{ formatarMoeda(Math.abs(a.valor)) }}</span>
                <div class="texto-secundario pequeno">{{ pct(a.percentualSobreOriginal) }} do original</div>
              </template>
              <span v-else class="texto-secundario">sem alteração</span>
            </q-td>
            <q-td class="quebra">
              <template v-if="a.dataFinal">
                {{ formatarData(a.dataInicioVigencia!) }} a {{ formatarData(a.dataFinal) }}
              </template>
              <template v-else-if="a.especie === 'REAJUSTE' && a.dataInicioVigencia">
                efeitos a partir de {{ formatarData(a.dataInicioVigencia) }}
              </template>
              <span v-else class="texto-secundario">—</span>
            </q-td>
            <q-td>
              <template v-if="a.comGarantia">
                {{ a.garantiaModalidade?.descricao }}
                <div class="texto-secundario">
                  {{ a.garantiaPercentual != null ? pct(a.garantiaPercentual) : '' }}
                  {{ a.garantiaValor != null ? formatarMoeda(a.garantiaValor) : '' }}
                </div>
                <div v-if="a.garantiaDataValidade" class="texto-secundario">válida até {{ formatarData(a.garantiaDataValidade) }}</div>
              </template>
              <span v-else class="texto-secundario">—</span>
            </q-td>
            <q-td class="texto-secundario">{{ a.alteradoPor }} · {{ formatarData(a.alteradoEm.slice(0, 10)) }}</q-td>
            <q-td class="text-right acoes">
              <q-btn flat dense round color="primary" icon="sym_r_edit" :aria-label="`Alterar ${a.nome}`" @click="abrir(a)">
                <q-tooltip>Alterar</q-tooltip>
              </q-btn>
              <q-btn
                v-if="podeExcluir"
                flat
                dense
                round
                color="primary"
                icon="sym_r_delete"
                :aria-label="`Excluir ${a.nome}`"
                @click="confirmarExclusao(a)"
              >
                <q-tooltip>Excluir</q-tooltip>
              </q-btn>
            </q-td>
          </q-tr>
          <q-tr v-if="a.observacao">
            <q-td colspan="6" class="texto-secundario observacao">{{ a.observacao }}</q-td>
          </q-tr>
        </template>
      </q-table>
    </template>

    <q-dialog v-model="aberto">
      <q-card class="dialogo" role="dialog" aria-labelledby="titulo-aditivo">
        <q-form novalidate @submit.prevent="enviar">
          <q-card-section>
            <h2 id="titulo-aditivo" class="titulo-dialogo">
              {{ editando ? 'Alterar' : 'Incluir' }} {{ form.especie === 'REAJUSTE' ? 'reajuste' : 'termo aditivo' }}
            </h2>
          </q-card-section>
          <q-card-section class="row q-col-gutter-md">
            <q-input
              v-model="form.nome"
              class="col-12 col-sm-5"
              label="Nome *"
              outlined
              dense
              maxlength="100"
              :error="!!erros.nome"
              :error-message="erros.nome"
            />
            <div class="col-12 col-sm-7">
              <SelectPesquisavel
                v-if="form.especie === 'ADITIVO'"
                v-model="form.tipoAditivoId"
                :opcoes="opcoesApoio(tipos.data.value, [form.tipoAditivoId])"
                rotulo="Tipo do aditivo *"
              />
              <SelectPesquisavel
                v-else
                v-model="form.indiceReajusteId"
                :opcoes="opcoesApoio(indices.data.value, [form.indiceReajusteId])"
                rotulo="Índice *"
              />
              <p v-if="erros.tipoAditivoId || erros.indiceReajusteId" class="texto-alerta erro-campo">
                {{ erros.tipoAditivoId ?? erros.indiceReajusteId }}
              </p>
            </div>
            <q-input v-model="form.dataAssinatura" class="col-6" type="date" stack-label label="Assinatura" outlined dense />
            <q-input
              v-model="form.dataPublicacao"
              class="col-6"
              type="date"
              stack-label
              label="Publicação no DOE/PNCP"
              outlined
              dense
              :error="!!erros.dataPublicacao"
              :error-message="erros.dataPublicacao"
            />

            <div class="col-12"><fieldset class="bloco">
              <legend>Valor</legend>
              <div v-if="form.especie === 'REAJUSTE'" class="row q-col-gutter-md">
                <q-input
                  v-model="percentualTexto"
                  class="col-6 col-sm-3"
                  label="Percentual (%) *"
                  inputmode="decimal"
                  outlined
                  dense
                  :error="!!erros.percentualIndice"
                  :error-message="erros.percentualIndice"
                />
                <q-input
                  v-model="valorTexto"
                  class="col-6 col-sm-4"
                  label="Valor do reajuste (R$) *"
                  inputmode="decimal"
                  outlined
                  dense
                  :error="!!erros.valor"
                  :error-message="erros.valor"
                />
                <q-input
                  v-model="form.dataInicioVigencia"
                  class="col-12 col-sm-5"
                  type="date"
                  stack-label
                  label="Efeitos a partir de"
                  outlined
                  dense
                />
                <p v-if="valorSugerido != null" class="col-12 texto-secundario q-mb-none sugestao">
                  {{ pct(lerDecimal(percentualTexto)) }} sobre o valor atual de {{ formatarMoeda(baseReajuste) }} =
                  <strong>{{ formatarMoeda(valorSugerido) }}</strong>
                  <q-btn flat dense no-caps color="primary" label="Usar este valor" @click="usarSugerido" />
                </p>
              </div>
              <div v-else class="row q-col-gutter-md items-start">
                <q-option-group
                  v-model="efeito"
                  class="col-12"
                  :options="[
                    { value: 'NENHUM', label: 'Não altera o valor' },
                    { value: 'ACRESCIMO', label: 'Acréscimo' },
                    { value: 'SUPRESSAO', label: 'Supressão' },
                  ]"
                  type="radio"
                  inline
                  aria-label="Efeito no valor"
                />
                <template v-if="efeito !== 'NENHUM'">
                  <q-input
                    v-model="valorTexto"
                    class="col-6 col-sm-4"
                    :label="efeito === 'ACRESCIMO' ? 'Valor acrescido (R$) *' : 'Valor suprimido (R$) *'"
                    inputmode="decimal"
                    outlined
                    dense
                    :error="!!erros.valor"
                    :error-message="erros.valor"
                  />
                  <p v-if="percentualDoValor != null" class="col-6 col-sm-8 texto-secundario q-mb-none sugestao">
                    {{ pct(percentualDoValor) }} do valor original ({{ formatarMoeda(contrato.valorOriginal) }})
                  </p>
                </template>
              </div>
            </fieldset></div>

            <div v-if="form.especie === 'ADITIVO'" class="col-12"><fieldset class="bloco">
              <legend>Vigência</legend>
              <div class="row q-col-gutter-md items-start">
                <q-checkbox
                  v-model="prorroga"
                  class="col-12"
                  :label="`Prorroga a vigência (hoje até ${formatarData(contrato.dataFinalAtual)})`"
                />
                <template v-if="prorroga">
                  <q-input
                    v-model="form.dataInicioVigencia"
                    class="col-6 col-sm-4"
                    type="date"
                    stack-label
                    label="Início *"
                    outlined
                    dense
                    :error="!!erros.dataInicioVigencia"
                    :error-message="erros.dataInicioVigencia"
                  />
                  <q-input
                    v-model.number="form.prazoVigencia"
                    class="col-6 col-sm-3"
                    type="number"
                    label="Prazo *"
                    outlined
                    dense
                    :error="!!erros.prazoVigencia"
                    :error-message="erros.prazoVigencia"
                  />
                  <q-option-group
                    v-model="form.unidadePrazo"
                    class="col-12 col-sm-5"
                    :options="[
                      { value: 'MESES', label: 'meses' },
                      { value: 'DIAS', label: 'dias' },
                    ]"
                    type="radio"
                    inline
                    aria-label="Prazo em"
                  />
                  <div class="col-12 data-final" aria-live="polite">
                    <q-icon name="sym_r_event_available" class="icone-interface" size="20px" />
                    <span v-if="dataFinalProrrogacao">Nova vigência até <strong>{{ formatarData(dataFinalProrrogacao) }}</strong></span>
                    <span v-else class="texto-secundario">Informe início e prazo para ver a nova data final</span>
                  </div>
                </template>
              </div>
            </fieldset></div>

            <div class="col-12"><fieldset class="bloco">
              <legend>Garantia</legend>
              <div class="row q-col-gutter-md">
                <q-checkbox v-model="form.comGarantia" class="col-12" label="Aditivo com garantia (complemento ou renovação)" />
                <template v-if="form.comGarantia">
                  <div class="col-12 col-sm-6">
                    <SelectPesquisavel
                      v-model="form.garantiaModalidadeId"
                      :opcoes="opcoesApoio(garantias.data.value, [form.garantiaModalidadeId])"
                      rotulo="Modalidade *"
                    />
                    <p v-if="erros.garantiaModalidadeId" class="texto-alerta erro-campo">{{ erros.garantiaModalidadeId }}</p>
                  </div>
                  <q-input
                    v-model="garantiaPercentualTexto"
                    class="col-6 col-sm-2"
                    label="%"
                    inputmode="decimal"
                    outlined
                    dense
                    :error="!!erros.garantiaPercentual"
                    :error-message="erros.garantiaPercentual"
                  />
                  <q-input
                    v-model="garantiaValorTexto"
                    class="col-6 col-sm-4"
                    label="Valor (R$)"
                    inputmode="decimal"
                    outlined
                    dense
                    :error="!!erros.garantiaValor"
                    :error-message="erros.garantiaValor"
                  />
                  <q-input v-model="form.garantiaDataRecebimento" class="col-6 col-sm-4" type="date" stack-label label="Recebimento" outlined dense />
                  <q-input
                    v-model="form.garantiaDataValidade"
                    class="col-6 col-sm-4"
                    type="date"
                    stack-label
                    label="Validade"
                    outlined
                    dense
                    :error="!!erros.garantiaDataValidade"
                    :error-message="erros.garantiaDataValidade"
                  />
                  <div class="col-sm-4 gt-xs" />
                  <q-checkbox v-model="form.garantiaComDevolucao" class="col-12 col-sm-4" label="Garantia com devolução" />
                  <q-input
                    v-model="form.garantiaDataDevolucao"
                    :disable="!form.garantiaComDevolucao"
                    class="col-12 col-sm-4"
                    type="date"
                    stack-label
                    label="Data da devolução"
                    outlined
                    dense
                  />
                  <p class="col-12 texto-secundario q-mb-none">
                    O aviso usa a validade mais distante entre as garantias não devolvidas do contrato e dos aditivos. Se esta
                    substitui a anterior, informe a devolução da antiga.
                  </p>
                </template>
              </div>
            </fieldset></div>

            <q-input
              v-model="form.observacao"
              class="col-12"
              type="textarea"
              autogrow
              label="Observação"
              outlined
              dense
              maxlength="2000"
            />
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
.resumo {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem 2rem;
  margin: 0;
  padding: 0.75rem 1rem;
  border: 1px solid var(--grp-interface);
  border-radius: 8px;
}
.resumo dt { font-size: 0.8rem; color: var(--grp-texto-secundario); }
.resumo dd { margin: 0; font-weight: 600; }
.resumo .destaque dd { color: var(--grp-primario); }
.bloco {
  border: 1px solid var(--grp-interface);
  border-radius: 8px;
  padding: 0.5rem 1rem 0.75rem;
  margin: 0;
}
.bloco legend { color: var(--grp-primario); font-weight: 700; padding: 0 0.4rem; }
.erro-campo { margin: 0.2rem 0 0; font-size: 0.8rem; }
.data-final, .sugestao { display: flex; align-items: center; gap: 0.4rem; flex-wrap: wrap; }
.acoes { white-space: nowrap; }
.quebra { white-space: normal; min-width: 12rem; }
.pequeno { font-size: 0.8rem; }
.observacao { white-space: pre-line; border-top: none; }
</style>
