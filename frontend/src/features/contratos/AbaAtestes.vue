<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { useAcesso } from '../inicio/usuario'
import { formatarData, formatarMoeda, hojeIso, lerValor } from '../receita/formato'
import { useResponsaveis } from './contratos'
import { TIPOS_DOCUMENTO_PAGAMENTO, type TipoDocumentoPagamento } from './execucao'
import {
  type Ateste,
  formatarCompetencia,
  formatarPercentual,
  glosaDaFaixa,
  lerNumero,
  useAcaoAteste,
  useAtestes,
  useExcluirAteste,
  useImr,
  useSalvarAteste,
} from './fiscalizacao'

const props = defineProps<{ contratoId: number }>()
const $q = useQuasar()
const { editar: podeEditar, completo: podeCompleto } = useAcesso('contratos')

const lista = useAtestes(() => props.contratoId)
const imr = useImr(() => props.contratoId)
const responsaveis = useResponsaveis(() => props.contratoId)
const salvar = useSalvarAteste(() => props.contratoId)
const acao = useAcaoAteste(() => props.contratoId)
const excluir = useExcluirAteste(() => props.contratoId)

const indicadoresAtivos = computed(() => (imr.data.value?.indicadores ?? []).filter((i) => i.ativo))

// ---- Formulário ----
const aberto = ref(false)
const editandoId = ref<number | null>(null)
const form = reactive({
  competencia: '' as string,
  tipoDocumento: 'NOTA_FISCAL' as TipoDocumentoPagamento,
  numeroDocumento: '',
  dataEmissao: null as string | null,
  valorTexto: '',
  glosaAdicionalTexto: '',
  motivoGlosaAdicional: null as string | null,
  responsavelId: null as number | null,
  dataAteste: null as string | null,
  observacao: null as string | null,
})
const resultados = ref<{ indicadorId: number; texto: string; justificativa: string | null }[]>([])
const erros = ref<Record<string, string>>({})
const erroGeral = ref<string | null>(null)

function mesAnterior(): string {
  const d = new Date()
  d.setDate(1)
  d.setMonth(d.getMonth() - 1)
  return `${String(d.getMonth() + 1).padStart(2, '0')}/${d.getFullYear()}`
}

/** "11/2026" → "2026-11-01"; null se inválido. */
function competenciaIso(texto: string): string | null {
  const m = /^(\d{2})\/(\d{4})$/.exec(texto)
  return m && Number(m[1]) >= 1 && Number(m[1]) <= 12 ? `${m[2]}-${m[1]}-01` : null
}

function abrir(a: Ateste | null) {
  editandoId.value = a?.id ?? null
  Object.assign(form, {
    competencia: a ? `${a.competencia.slice(5, 7)}/${a.competencia.slice(0, 4)}` : mesAnterior(),
    tipoDocumento: a?.tipoDocumento ?? 'NOTA_FISCAL',
    numeroDocumento: a?.numeroDocumento ?? '',
    dataEmissao: a?.dataEmissao ?? null,
    valorTexto: a ? String(a.valorDocumento.toFixed(2)).replace('.', ',') : '',
    glosaAdicionalTexto: a && a.glosaAdicional ? String(a.glosaAdicional.toFixed(2)).replace('.', ',') : '',
    motivoGlosaAdicional: a?.motivoGlosaAdicional ?? null,
    responsavelId: a?.responsavel?.id ?? null,
    dataAteste: a?.dataAteste ?? hojeIso(),
    observacao: a?.observacao ?? null,
  })
  const ids = new Set([...indicadoresAtivos.value.map((i) => i.id), ...(a?.resultados ?? []).map((r) => r.indicadorId)])
  resultados.value = [...ids].map((id) => {
    const r = a?.resultados.find((x) => x.indicadorId === id)
    return { indicadorId: id, texto: r ? String(r.resultado).replace('.', ',') : '', justificativa: r?.justificativa ?? null }
  })
  erros.value = {}
  erroGeral.value = null
  aberto.value = true
}

const indicador = (id: number) => imr.data.value?.indicadores.find((i) => i.id === id)

/** Designados na data do ateste (quem pode atestar). */
const designadosNaData = computed(() =>
  (responsaveis.data.value ?? []).filter(
    (r) => !form.dataAteste || ((!r.dataInicio || r.dataInicio <= form.dataAteste) && (!r.dataFim || r.dataFim >= form.dataAteste)),
  ),
)

/** Prévia do cálculo, com a mesma regra do servidor. */
const previa = computed(() => {
  const valor = lerValor(form.valorTexto)
  let soma = 0
  const porIndicador: Record<number, number | null> = {}
  for (const r of resultados.value) {
    const n = lerNumero(r.texto)
    const ind = indicador(r.indicadorId)
    const g = Number.isNaN(n) || !ind ? null : glosaDaFaixa(ind.faixas, n)
    porIndicador[r.indicadorId] = g
    soma += g ?? 0
  }
  const maxima = imr.data.value?.glosaMaximaPercentual ?? null
  const pct = maxima !== null && soma > maxima ? maxima : soma
  const glosaImr = Number.isNaN(valor) ? 0 : Math.round(valor * pct) / 100
  const adicional = form.glosaAdicionalTexto.trim() ? lerValor(form.glosaAdicionalTexto) : 0
  return {
    porIndicador, soma, pct, limitado: maxima !== null && soma > maxima, glosaImr,
    adicional: Number.isNaN(adicional) ? 0 : adicional,
    atestado: Number.isNaN(valor) ? null : valor - glosaImr - (Number.isNaN(adicional) ? 0 : adicional),
  }
})

async function enviar(atestarDepois: boolean) {
  const e: Record<string, string> = {}
  if (!competenciaIso(form.competencia)) e.competencia = 'Informe o mês (MM/AAAA)'
  if (!form.numeroDocumento.trim()) e.numeroDocumento = 'Informe o número'
  const valor = lerValor(form.valorTexto)
  if (Number.isNaN(valor) || valor <= 0) e.valor = 'Valor inválido'
  const adicional = form.glosaAdicionalTexto.trim() ? lerValor(form.glosaAdicionalTexto) : 0
  if (Number.isNaN(adicional)) e.glosaAdicional = 'Valor inválido'
  if (adicional > 0 && !form.motivoGlosaAdicional?.trim()) e.motivo = 'Informe o motivo'
  resultados.value.forEach((r) => {
    if (r.texto.trim() && Number.isNaN(lerNumero(r.texto))) e[`r${r.indicadorId}`] = 'Número inválido'
    else if (r.texto.trim() && previa.value.porIndicador[r.indicadorId] === null) e[`r${r.indicadorId}`] = 'Fora das faixas'
  })
  if (atestarDepois) {
    if (!form.responsavelId) e.responsavelId = 'Escolha quem atesta'
    if (!form.dataAteste) e.dataAteste = 'Informe a data'
  }
  erros.value = e
  if (Object.keys(e).length) return
  try {
    const salvo = await salvar.mutateAsync({
      id: editandoId.value,
      dados: {
        competencia: competenciaIso(form.competencia),
        tipoDocumento: form.tipoDocumento,
        numeroDocumento: form.numeroDocumento.trim(),
        dataEmissao: form.dataEmissao || null,
        valorDocumento: valor,
        glosaAdicional: adicional,
        motivoGlosaAdicional: form.motivoGlosaAdicional,
        responsavelId: form.responsavelId,
        dataAteste: form.dataAteste || null,
        observacao: form.observacao,
        resultados: resultados.value.map((r) => ({
          indicadorId: r.indicadorId,
          resultado: r.texto.trim() ? lerNumero(r.texto) : null,
          justificativa: r.justificativa,
        })),
      },
    })
    editandoId.value = salvo.id
    if (atestarDepois) await acao.mutateAsync({ id: salvo.id, acao: 'atestado' })
    aberto.value = false
  } catch (err) {
    erroGeral.value = err instanceof ErroApi ? err.message : 'Não foi possível salvar. Tente novamente.'
  }
}

function executar(a: Ateste, qual: 'atestado' | 'reabertura') {
  acao.mutate(
    { id: a.id, acao: qual },
    { onError: (err) => $q.notify({ type: 'negative', message: err instanceof ErroApi ? err.message : 'Não foi possível concluir.' }) },
  )
}

function confirmarReabertura(a: Ateste) {
  $q.dialog({
    title: 'Reabrir ateste?',
    message: `O ateste de ${a.numeroDocumento} volta a rascunho e pode ser alterado. Use só para corrigir erro.`,
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Reabrir', unelevated: true, color: 'primary' },
  }).onOk(() => executar(a, 'reabertura'))
}

function confirmarExclusao(a: Ateste) {
  $q.dialog({
    title: 'Excluir rascunho?',
    message: `O ateste de ${a.numeroDocumento} (${formatarCompetencia(a.competencia)}) será excluído.`,
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(() => excluir.mutate(a.id))
}

const colunas = [
  { name: 'competencia', label: 'Mês', field: 'competencia', align: 'left' as const },
  { name: 'documento', label: 'Documento', field: 'numeroDocumento', align: 'left' as const },
  { name: 'valor', label: 'Valor', field: 'valorDocumento', align: 'right' as const },
  { name: 'glosa', label: 'Glosas', field: 'glosaTotal', align: 'right' as const },
  { name: 'atestado', label: 'Valor atestado', field: 'valorAtestado', align: 'right' as const },
  { name: 'quem', label: 'Atestado por', field: 'id', align: 'left' as const },
  { name: 'situacao', label: 'Situação', field: 'situacao', align: 'left' as const },
  { name: 'acoes', label: 'Ações', field: 'id', align: 'right' as const, headerClasses: 'sr-only' },
]
</script>

<template>
  <div class="q-gutter-y-md">
    <div class="row justify-between items-center q-col-gutter-sm">
      <p class="texto-secundario q-mb-none col">
        Ateste das faturas e notas fiscais pelo gestor ou fiscal designado: resultado dos indicadores do IMR no mês,
        glosas e valor liberado para pagamento. Cada ateste tem o histórico do mês para anexar ao processo de pagamento.
      </p>
      <q-btn v-if="podeEditar" unelevated color="primary" icon="sym_r_add" label="Atestar fatura" @click="abrir(null)" />
    </div>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="lista.data.value?.length === 0" class="texto-secundario">Nenhuma fatura atestada.</p>
    <q-table
      v-else-if="lista.data.value"
      class="tabela-grp"
      flat
      bordered
      dense
      :rows="lista.data.value"
      :columns="colunas"
      row-key="id"
      hide-bottom
      :pagination="{ rowsPerPage: 0 }"
    >
      <template #body="{ row: a }: { row: Ateste }">
        <q-tr>
          <q-td>{{ formatarCompetencia(a.competencia) }}</q-td>
          <q-td>{{ TIPOS_DOCUMENTO_PAGAMENTO[a.tipoDocumento] }} <span class="codigo">{{ a.numeroDocumento }}</span></q-td>
          <q-td class="text-right codigo">{{ formatarMoeda(a.valorDocumento) }}</q-td>
          <q-td class="text-right codigo">
            {{ a.glosaTotal ? formatarMoeda(a.glosaTotal) : '—' }}
            <div v-if="a.percentualGlosaImr" class="texto-secundario">IMR {{ formatarPercentual(a.percentualGlosaImr) }}</div>
          </q-td>
          <q-td class="text-right codigo"><strong>{{ formatarMoeda(a.valorAtestado) }}</strong></q-td>
          <q-td>
            <template v-if="a.responsavel">
              {{ a.responsavel.nome }}
              <div class="texto-secundario">{{ a.dataAteste ? formatarData(a.dataAteste) : '' }}</div>
            </template>
            <template v-else>—</template>
          </q-td>
          <q-td>
            <span class="situacao" :class="{ 'situacao--efetivada': a.situacao === 'ATESTADO' }">
              {{ a.situacao === 'ATESTADO' ? 'Atestado' : 'Rascunho' }}
            </span>
          </q-td>
          <q-td class="text-right acoes">
            <q-btn
              flat
              dense
              no-caps
              color="primary"
              icon="sym_r_history_edu"
              label="Histórico"
              :to="`/contratos/${contratoId}/atestes/${a.id}/historico`"
            />
            <template v-if="a.situacao === 'RASCUNHO' && podeEditar">
              <q-btn flat dense no-caps color="primary" icon="sym_r_edit" label="Alterar" @click="abrir(a)" />
              <q-btn flat dense no-caps color="primary" icon="sym_r_task_alt" label="Atestar" @click="executar(a, 'atestado')" />
            </template>
            <q-btn
              v-if="a.situacao === 'RASCUNHO' && podeCompleto"
              flat
              dense
              no-caps
              color="primary"
              icon="sym_r_delete"
              label="Excluir"
              @click="confirmarExclusao(a)"
            />
            <q-btn
              v-if="a.situacao === 'ATESTADO' && podeCompleto"
              flat
              dense
              no-caps
              color="primary"
              icon="sym_r_lock_open"
              label="Reabrir"
              @click="confirmarReabertura(a)"
            />
          </q-td>
        </q-tr>
      </template>
    </q-table>

    <q-dialog v-model="aberto">
      <q-card class="dialogo" role="dialog" aria-labelledby="titulo-ateste">
        <q-form novalidate @submit.prevent="enviar(false)">
          <q-card-section>
            <h2 id="titulo-ateste" class="titulo-dialogo">{{ editandoId ? 'Alterar ateste' : 'Atestar fatura' }}</h2>
          </q-card-section>
          <q-card-section class="row q-col-gutter-md">
            <q-input
              v-model="form.competencia"
              class="col-6 col-sm-3"
              mask="##/####"
              placeholder="MM/AAAA"
              stack-label
              label="Mês do serviço *"
              outlined
              dense
              :error="!!erros.competencia"
              :error-message="erros.competencia"
            />
            <q-select
              v-model="form.tipoDocumento"
              class="col-6 col-sm-3"
              label="Documento *"
              outlined
              dense
              emit-value
              map-options
              :options="Object.entries(TIPOS_DOCUMENTO_PAGAMENTO).map(([value, label]) => ({ value, label }))"
            />
            <q-input
              v-model="form.numeroDocumento"
              class="col-6 col-sm-3"
              label="Número *"
              outlined
              dense
              maxlength="30"
              :error="!!erros.numeroDocumento"
              :error-message="erros.numeroDocumento"
            />
            <q-input v-model="form.dataEmissao" class="col-6 col-sm-3" type="date" stack-label label="Emissão" outlined dense />
            <q-input
              v-model="form.valorTexto"
              class="col-12 col-sm-4"
              label="Valor do documento (R$) *"
              outlined
              dense
              inputmode="decimal"
              :error="!!erros.valor"
              :error-message="erros.valor"
            />

            <div v-if="resultados.length" class="col-12">
              <p class="q-mb-xs"><strong>Indicadores do IMR no mês</strong></p>
              <div v-for="r in resultados" :key="r.indicadorId" class="row q-col-gutter-sm items-start q-mb-xs">
                <div class="col-12 col-sm-5">
                  {{ indicador(r.indicadorId)?.nome }}
                  <div class="texto-secundario meta">Meta: {{ indicador(r.indicadorId)?.meta }}</div>
                </div>
                <q-input
                  v-model="r.texto"
                  class="col-5 col-sm-3"
                  :label="`Resultado${indicador(r.indicadorId)?.unidadeMedida ? ` (${indicador(r.indicadorId)?.unidadeMedida})` : ''}`"
                  outlined
                  dense
                  inputmode="decimal"
                  :error="!!erros[`r${r.indicadorId}`]"
                  :error-message="erros[`r${r.indicadorId}`]"
                />
                <div class="col-7 col-sm-4 glosa-indicador">
                  <template v-if="previa.porIndicador[r.indicadorId] !== null && previa.porIndicador[r.indicadorId] !== undefined">
                    Glosa {{ formatarPercentual(previa.porIndicador[r.indicadorId]) }}
                  </template>
                </div>
              </div>
            </div>

            <q-input
              v-model="form.glosaAdicionalTexto"
              class="col-12 col-sm-4"
              label="Glosa adicional (R$)"
              outlined
              dense
              inputmode="decimal"
              :error="!!erros.glosaAdicional"
              :error-message="erros.glosaAdicional"
            />
            <q-input
              v-model="form.motivoGlosaAdicional"
              class="col-12 col-sm-8"
              label="Motivo da glosa adicional"
              outlined
              dense
              maxlength="1000"
              :error="!!erros.motivo"
              :error-message="erros.motivo"
            />

            <div class="col-12 resumo bg-creme">
              <div>Glosa do IMR: <strong>{{ formatarPercentual(previa.pct) }}</strong> = {{ formatarMoeda(previa.glosaImr) }}
                <span v-if="previa.limitado" class="texto-secundario">(soma {{ formatarPercentual(previa.soma) }}, limitada à glosa máxima)</span>
              </div>
              <div>Glosa adicional: {{ formatarMoeda(previa.adicional) }}</div>
              <div>Valor a atestar: <strong>{{ previa.atestado === null ? '—' : formatarMoeda(previa.atestado) }}</strong></div>
            </div>

            <q-select
              v-model="form.responsavelId"
              class="col-12 col-sm-8"
              label="Atestado por"
              outlined
              dense
              clearable
              emit-value
              map-options
              :options="designadosNaData.map((r) => ({ value: r.id, label: `${r.nome} (${r.descricaoPapel.toLowerCase()})` }))"
              :error="!!erros.responsavelId"
              :error-message="erros.responsavelId"
            />
            <q-input
              v-model="form.dataAteste"
              class="col-12 col-sm-4"
              type="date"
              stack-label
              label="Data do ateste"
              outlined
              dense
              :error="!!erros.dataAteste"
              :error-message="erros.dataAteste"
            />
            <q-input v-model="form.observacao" class="col-12" type="textarea" autogrow label="Observação" outlined dense maxlength="2000" />
            <p v-if="erroGeral" role="alert" class="col-12 aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erroGeral }}</p>
          </q-card-section>
          <q-card-actions align="right" class="q-pa-md">
            <q-btn v-close-popup outline color="primary" label="Cancelar" />
            <q-btn type="submit" outline color="primary" label="Salvar rascunho" :loading="salvar.isPending.value" />
            <q-btn unelevated color="primary" label="Salvar e atestar" :loading="salvar.isPending.value || acao.isPending.value" @click="enviar(true)" />
          </q-card-actions>
        </q-form>
      </q-card>
    </q-dialog>
  </div>
</template>

<style scoped>
.dialogo { width: 100%; max-width: 760px; }
.acoes { white-space: nowrap; }
.meta { font-size: 0.8rem; }
.glosa-indicador { padding-top: 0.5rem; font-weight: 600; }
.resumo { padding: 0.6rem 1rem; border-radius: 6px; border-left: 4px solid var(--grp-interface); display: grid; gap: 0.2rem; }
</style>
