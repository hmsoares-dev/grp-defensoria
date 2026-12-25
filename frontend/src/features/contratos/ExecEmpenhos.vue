<script setup lang="ts">
import { colunasOrdenaveis, compararNumeroAno } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { moduloDaBase, useAcesso, useAdministradorGeral } from '../inicio/usuario'
import { opcoes, useUnidadesGestoras } from '../receita/arrecadacao'
import { formatarData, formatarMoeda, MESES } from '../receita/formato'
import MovimentosDocumento from './MovimentosDocumento.vue'
import {
  type DadosEmpenho,
  type Empenho,
  type Execucao,
  type OrigemExecucao,
  lerNumeroOuNulo,
  textoValor,
  totalMeses,
  useDotacoesEmpenho,
  useExcluirExecucao,
  useSalvarExecucao,
  valorOriginal,
} from './execucao'

const props = defineProps<{ origem: OrigemExecucao; execucao: Execucao }>()
const $q = useQuasar()
const podeExcluir = useAcesso(() => moduloDaBase(props.origem.base)).completo
const geral = useAdministradorGeral()
const vigente = computed(() => props.origem.aberto)
const unidades = useUnidadesGestoras('contratos')
const salvar = useSalvarExecucao<DadosEmpenho>('empenho')
const excluir = useExcluirExecucao('empenho')

const aberto = ref(false)
const editando = ref<Empenho | null>(null)
const form = reactive<DadosEmpenho>(vazio())
const mesesTexto = ref<string[]>(Array(12).fill(''))
const erros = ref<Record<string, string>>({})
const erroGeral = ref<string | null>(null)

function vazio(): DadosEmpenho {
  return {
    unidadeGestoraId: null,
    ano: new Date().getFullYear(),
    numero: '',
    dataEmissao: null,
    dotacaoId: null,
    fornecedorId: null,
    processo: null,
    notaReserva: null,
    meses: {},
    observacao: null,
  }
}

const dotacoes = useDotacoesEmpenho(() => props.origem.base, () => form.ano, () => form.unidadeGestoraId)

const opcoesUg = computed(() => {
  const lista = [...(unidades.data.value ?? [])]
  const atual = editando.value?.unidadeGestora
  if (atual && !lista.some((u) => u.id === atual.id)) lista.push(atual)
  return opcoes(lista, (u) => u.nome)
})
const opcoesFornecedor = computed(() => props.origem.fornecedores.map((f) => ({ value: f.id, label: f.nome })))
const opcoesDotacao = computed(() =>
  (dotacoes.data.value ?? []).map((d) => ({
    value: d.id,
    label: `${d.programaTrabalho} · ${d.natureza} · fonte ${d.fonte} · saldo ${formatarMoeda(d.saldo)}`,
  })),
)
const dotacaoEscolhida = computed(() => (dotacoes.data.value ?? []).find((d) => d.id === form.dotacaoId) ?? null)

const valoresMeses = computed(() => mesesTexto.value.map((t) => lerNumeroOuNulo(t)))
const total = computed(() => totalMeses(Object.fromEntries(valoresMeses.value.map((v, i) => [i + 1, Number.isNaN(v) ? 0 : v]))))
/** Saldo da dotação sem contar o próprio empenho (quando alterando). */
const saldoDotacao = computed(() => {
  const d = dotacaoEscolhida.value
  if (!d) return null
  const proprio = editando.value?.dotacao?.id === d.id ? editando.value.valor : 0
  return d.saldo + proprio
})
/** Saldo a empenhar do contrato (sem contar o próprio empenho); null na despesa sem contrato. */
const saldoContrato = computed(() =>
  props.execucao.resumo.saldoAEmpenhar == null ? null : props.execucao.resumo.saldoAEmpenhar + (editando.value?.valor ?? 0),
)

/** Quanto de cada mês ainda não foi liquidado: é o que dá para anular. */
function saldoSemLiquidar(e: Empenho): Record<string, number> {
  return Object.fromEntries(
    Object.entries(e.meses).map(([mes, v]) => [mes, Math.round((v - (e.liquidadoPorMes[mes] ?? 0)) * 100) / 100]),
  )
}

/** O reforço cabe no menor saldo: o do contrato (se houver) ou o da dotação. */
function limiteReforco(e: Empenho): number {
  return Math.min(props.execucao.resumo.saldoAEmpenhar ?? Infinity, e.dotacao?.saldo ?? Infinity)
}

function abrir(e: Empenho | null) {
  editando.value = e
  Object.assign(form, vazio(), e ? {
    unidadeGestoraId: e.unidadeGestora.id,
    ano: e.ano,
    numero: e.numero,
    dataEmissao: e.dataEmissao,
    dotacaoId: e.dotacao?.id ?? null,
    fornecedorId: e.fornecedorId,
    processo: e.processo,
    notaReserva: e.notaReserva,
    observacao: e.observacao,
  } : {
    unidadeGestoraId: props.origem.unidadeGestora.id,
    fornecedorId: props.origem.fornecedores.length === 1 ? props.origem.fornecedores[0]!.id : null,
    processo: props.origem.processoAdministrativo,
  })
  mesesTexto.value = Array.from({ length: 12 }, (_, i) => textoValor(e?.meses[String(i + 1)]))
  erros.value = {}
  erroGeral.value = null
  aberto.value = true
}

/** Copia o valor do primeiro mês preenchido para os meses seguintes que estão vazios. */
function repetirValor() {
  const i = mesesTexto.value.findIndex((t) => t.trim())
  if (i < 0) return
  mesesTexto.value = mesesTexto.value.map((t, j) => (j > i && !t.trim() ? mesesTexto.value[i]! : t))
}

async function enviar() {
  const e: Record<string, string> = {}
  if (!form.unidadeGestoraId) e.unidadeGestoraId = 'Informe a Unidade Gestora'
  if (!form.ano || form.ano < 2000) e.ano = 'Informe o ano'
  if (!form.numero.trim()) e.numero = 'Informe o número'
  if (!form.dataEmissao) e.dataEmissao = 'Informe a data'
  else if (form.ano && Number(form.dataEmissao.slice(0, 4)) !== form.ano) e.dataEmissao = 'Precisa ser do ano do empenho'
  if (!form.dotacaoId) e.dotacaoId = 'Escolha a dotação'
  if (!form.fornecedorId) e.fornecedorId = 'Escolha o fornecedor'
  const meses: Record<string, number> = {}
  valoresMeses.value.forEach((v, i) => {
    if (Number.isNaN(v)) e[`mes${i + 1}`] = 'Valor inválido'
    else if (v) meses[String(i + 1)] = v
  })
  if (!Object.keys(meses).length && !Object.keys(e).some((k) => k.startsWith('mes'))) e.meses = 'Informe o valor de ao menos um mês'
  erros.value = e
  if (Object.keys(e).length) return
  try {
    await salvar.mutateAsync({ id: editando.value?.id ?? null, versao: editando.value?.versao ?? null, paiId: props.origem.base, dados: { ...form, meses } })
    aberto.value = false
  } catch (err) {
    erroGeral.value = err instanceof ErroApi ? err.message : 'Não foi possível salvar. Tente novamente.'
  }
}

function confirmarExclusao(e: Empenho) {
  $q.dialog({
    title: `Excluir o empenho ${e.numeroFormatado}?`,
    message: geral.value ? 'Se houver documentos ligados a este, eles também serão excluídos, depois da sua justificativa.' : 'Só é possível excluir empenho sem nota de lançamento.',
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(() => excluir.mutate(e.id, { onError: (err) => $q.notify({ type: 'negative', message: err.message }) }))
}

const colunas = colunasOrdenaveis([
  { name: 'numero', label: 'Empenho', field: 'numeroFormatado', align: 'left' as const, sort: compararNumeroAno },
  { name: 'dotacao', label: 'Dotação', field: (e: Empenho) => e.dotacao?.programaTrabalho, align: 'left' as const },
  { name: 'valor', label: 'Empenhado', field: 'valor', align: 'right' as const },
  { name: 'liquidado', label: 'Liquidado', field: 'liquidado', align: 'right' as const },
  { name: 'pago', label: 'Pago', field: 'pago', align: 'right' as const },
  { name: 'acoes', label: 'Ações', field: 'id', align: 'right' as const, headerClasses: 'sr-only' },
])
</script>

<template>
  <div class="q-gutter-y-md">
    <div class="row justify-end">
      <q-btn v-if="vigente || geral" unelevated color="primary" icon="sym_r_add" label="Incluir empenho" @click="abrir(null)" />
    </div>
    <p v-if="execucao.empenhos.length === 0" class="texto-secundario">Nenhum empenho incluído.</p>
    <q-table
      v-else
      class="tabela-grp"
      flat
      bordered
      dense
      :rows="execucao.empenhos"
      :columns="colunas"
      row-key="id"
      hide-bottom
      :pagination="{ rowsPerPage: 0 }"
    >
      <template #body="{ row: e }: { row: Empenho }">
        <q-tr>
          <q-td>
            <div class="codigo text-weight-medium">{{ e.numeroFormatado }}</div>
            <div class="texto-secundario">UG {{ e.unidadeGestora.codigo }} · {{ formatarData(e.dataEmissao) }}</div>
          </q-td>
          <q-td class="quebra">
            <template v-if="e.dotacao">
              <span class="codigo">{{ e.dotacao.programaTrabalho }}</span> · {{ e.dotacao.natureza }} · fonte {{ e.dotacao.fonte }}
              <div class="texto-secundario">{{ e.dotacao.acao }}</div>
              <div v-if="e.dotacaoExcedida" class="texto-alerta">
                <q-icon name="sym_r_warning" /> Empenhado na dotação passa da dotação atualizada
              </div>
            </template>
          </q-td>
          <q-td class="text-right">
            <span class="codigo">{{ formatarMoeda(e.valor) }}</span>
            <div v-if="e.movimentos.length" class="texto-secundario pequeno">original {{ formatarMoeda(valorOriginal(e.valor, e.movimentos)) }}</div>
          </q-td>
          <q-td class="text-right codigo">{{ formatarMoeda(e.liquidado) }}</q-td>
          <q-td class="text-right codigo">{{ formatarMoeda(e.pago) }}</q-td>
          <q-td class="text-right acoes">
            <MovimentosDocumento
              item="empenho"
              :base="origem.base"
              :documento="{ id: e.id, nome: `empenho ${e.numeroFormatado}`, data: e.dataEmissao, valor: e.valor }"
              :movimentos="e.movimentos"
              :saldo-meses="saldoSemLiquidar(e)"
              :limite-reforco="limiteReforco(e)"
              :pode-reforcar="vigente || geral"
            />
            <q-btn v-if="geral || !e.movimentos.length" flat dense round color="primary" icon="sym_r_edit" :aria-label="`Alterar ${e.numeroFormatado}`" @click="abrir(e)">
              <q-tooltip>Alterar</q-tooltip>
            </q-btn>
            <q-btn v-if="podeExcluir && (geral || !e.movimentos.length)" flat dense round color="primary" icon="sym_r_delete" :aria-label="`Excluir ${e.numeroFormatado}`" @click="confirmarExclusao(e)">
              <q-tooltip>Excluir</q-tooltip>
            </q-btn>
          </q-td>
        </q-tr>
      </template>
    </q-table>

    <q-dialog v-model="aberto">
      <q-card class="dialogo" role="dialog" aria-labelledby="titulo-empenho">
        <q-form novalidate @submit.prevent="enviar">
          <q-card-section>
            <h2 id="titulo-empenho" class="titulo-dialogo">{{ editando ? 'Alterar' : 'Incluir' }} empenho</h2>
          </q-card-section>
          <q-card-section class="row q-col-gutter-md">
            <div class="col-12 col-sm-6">
              <SelectPesquisavel v-model="form.unidadeGestoraId" :opcoes="opcoesUg" rotulo="Unidade Gestora *" />
              <p v-if="erros.unidadeGestoraId" class="texto-alerta erro-campo">{{ erros.unidadeGestoraId }}</p>
            </div>
            <q-input v-model.number="form.ano" class="col-4 col-sm-2" type="number" label="Ano *" outlined dense :error="!!erros.ano" :error-message="erros.ano" />
            <q-input v-model="form.numero" class="col-8 col-sm-4" label="Número do empenho *" prefix="NE" outlined dense maxlength="20" :error="!!erros.numero" :error-message="erros.numero" />
            <q-input v-model="form.dataEmissao" class="col-6 col-sm-4" type="date" stack-label label="Emissão *" outlined dense :error="!!erros.dataEmissao" :error-message="erros.dataEmissao" />
            <q-input v-model="form.processo" class="col-6 col-sm-4" label="Processo" outlined dense maxlength="30" />
            <q-input v-model="form.notaReserva" class="col-12 col-sm-4" label="Nota de reserva" outlined dense maxlength="30" />
            <div class="col-12">
              <SelectPesquisavel
                v-model="form.dotacaoId"
                :opcoes="opcoesDotacao"
                rotulo="Dotação da LOA (programa de trabalho · natureza · fonte) *"
                :vazio="form.ano && form.unidadeGestoraId ? `Nenhuma dotação na LOA de ${form.ano} para essa UG` : 'Escolha a UG e o ano'"
              />
              <p v-if="erros.dotacaoId" class="texto-alerta erro-campo">{{ erros.dotacaoId }}</p>
              <p v-if="dotacaoEscolhida" class="texto-secundario q-mb-none q-mt-xs">
                {{ dotacaoEscolhida.acao }} · {{ dotacaoEscolhida.naturezaDescricao }} · dotação atualizada {{ formatarMoeda(dotacaoEscolhida.valor) }}
              </p>
            </div>
            <div class="col-12">
              <SelectPesquisavel v-model="form.fornecedorId" :opcoes="opcoesFornecedor" rotulo="Fornecedor *" />
              <p v-if="erros.fornecedorId" class="texto-alerta erro-campo">{{ erros.fornecedorId }}</p>
            </div>

            <div class="col-12">
              <fieldset class="bloco">
                <legend>Programação mensal (R$)</legend>
                <div class="row q-col-gutter-sm">
                  <q-input
                    v-for="(nome, i) in MESES"
                    :key="nome"
                    v-model="mesesTexto[i]"
                    class="col-6 col-sm-3 col-md-2"
                    :label="nome"
                    inputmode="decimal"
                    outlined
                    dense
                    :error="!!erros[`mes${i + 1}`]"
                    :error-message="erros[`mes${i + 1}`]"
                  />
                </div>
                <div class="row items-center justify-between q-mt-sm">
                  <q-btn flat dense no-caps color="primary" icon="sym_r_content_copy" label="Repetir o 1º valor nos meses seguintes" @click="repetirValor" />
                  <span>Total <strong>{{ formatarMoeda(total) }}</strong></span>
                </div>
                <p v-if="erros.meses" class="texto-alerta erro-campo">{{ erros.meses }}</p>
                <p v-if="saldoContrato != null && total > saldoContrato" class="aviso aviso--alerta q-mt-sm q-mb-none">
                  <q-icon name="sym_r_warning" />Passa do saldo a empenhar do contrato ({{ formatarMoeda(saldoContrato) }}).
                </p>
                <p v-if="saldoDotacao != null && total > saldoDotacao" class="aviso aviso--alerta q-mt-sm q-mb-none">
                  <q-icon name="sym_r_warning" />Passa do saldo da dotação na LOA ({{ formatarMoeda(saldoDotacao) }}). {{ geral ? 'Para gravar assim, será pedida a sua justificativa.' : 'Reforce a dotação no Orçamento antes de empenhar.' }}
                </p>
              </fieldset>
            </div>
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
.dialogo { width: 100%; max-width: 820px; }
.bloco { border: 1px solid var(--grp-interface); border-radius: 8px; padding: 0.5rem 1rem 0.75rem; margin: 0; }
.bloco legend { color: var(--grp-primario); font-weight: 700; padding: 0 0.4rem; }
.erro-campo { margin: 0.2rem 0 0; font-size: 0.8rem; }
.acoes { white-space: nowrap; }
.pequeno { font-size: 0.75rem; }
.quebra { white-space: normal; min-width: 16rem; }
</style>
