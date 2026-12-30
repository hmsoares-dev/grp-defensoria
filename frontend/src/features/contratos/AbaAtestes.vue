<script setup lang="ts">
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { useAcesso, useAdministradorGeral } from '../inicio/usuario'
import { formatarData, formatarMoeda, hojeIso, lerValor } from '../receita/formato'
import LerXmlNota from '../nota/LerXmlNota.vue'
import { type NotaXml, valorDigitado } from '../nota/nota'
import { type FornecedorRef, useResponsaveis } from './contratos'
import { useTiposDocumento } from '../tabelas/listas'
import { type TipoDocumentoPagamento, useExecucao } from './execucao'
import {
  type Ateste,
  competenciaIso,
  descreverAutor,
  formatarCompetencia,
  formatarPercentual,
  glosaDaFaixa,
  lerNumero,
  mesAnterior,
  PELA_DIRECAO,
  useAcaoAteste,
  useAtestes,
  useExcluirAteste,
  useImr,
  useProcessos,
  useSalvarAteste,
} from './fiscalizacao'

const props = defineProps<{ contratoId: number; fornecedores?: FornecedorRef[] }>()
const $q = useQuasar()
const { editar: podeEditar, completo: podeCompleto } = useAcesso('contratos')
const geral = useAdministradorGeral()
/** Administrador e Direção do Departamento de Contratos atestam sem estar designados. */
const { editar: podeSemDesignacao } = useAcesso('contratos.direcao-fiscalizacao')

const lista = useAtestes(() => props.contratoId)
/** Quanto de cada fatura já foi pago (Execução financeira). */
const execucao = useExecucao(() => `/contratos/${props.contratoId}`)
const faturas = computed(() => new Map((execucao.data.value?.faturas ?? []).map((f) => [f.atesteId, f])))

const imr = useImr(() => props.contratoId)
const responsaveis = useResponsaveis(() => props.contratoId)
const salvar = useSalvarAteste(() => props.contratoId)
const acao = useAcaoAteste(() => props.contratoId)
const excluir = useExcluirAteste(() => props.contratoId)
const processos = useProcessos(() => props.contratoId)

const indicadoresAtivos = computed(() => (imr.data.value?.indicadores ?? []).filter((i) => i.ativo))

const tipos = useTiposDocumento()

// ---- Formulário ----
const aberto = ref(false)
const editandoId = ref<number | null>(null)
const editandoVersao = ref<string | null>(null)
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
/** Multas a lançar nesta fatura (contrato com previsão de desconto no faturamento). */
const descontos = ref<{ processoId: number; texto: string }[]>([])
const editando = ref<Ateste | null>(null)
const erros = ref<Record<string, string>>({})
const erroGeral = ref<string | null>(null)

/** Multas cobradas por desconto que ainda têm saldo (ou já lançadas neste ateste). */
const multasDoAteste = computed(() =>
  (processos.data.value ?? []).filter(
    (p) =>
      p.formaCobrancaMulta === 'DESCONTO_PAGAMENTO' &&
      (p.saldoMulta > 0 || editando.value?.descontosMulta.some((d) => d.processoId === p.id)),
  ),
)
const processo = (id: number) => processos.data.value?.find((p) => p.id === id)

function abrir(a: Ateste | null) {
  editando.value = a
  editandoId.value = a?.id ?? null
  editandoVersao.value = a?.versao ?? null
  Object.assign(form, {
    competencia: a ? `${a.competencia.slice(5, 7)}/${a.competencia.slice(0, 4)}` : mesAnterior(),
    tipoDocumento: a?.tipoDocumento ?? 'NOTA_FISCAL',
    numeroDocumento: a?.numeroDocumento ?? '',
    dataEmissao: a?.dataEmissao ?? null,
    valorTexto: a ? String(a.valorDocumento.toFixed(2)).replace('.', ',') : '',
    glosaAdicionalTexto: a && a.glosaAdicional ? String(a.glosaAdicional.toFixed(2)).replace('.', ',') : '',
    motivoGlosaAdicional: a?.motivoGlosaAdicional ?? null,
    responsavelId: a?.responsavel?.id ?? (a?.atestadoPorDirecao ? PELA_DIRECAO : null),
    dataAteste: a?.dataAteste ?? hojeIso(),
    observacao: a?.observacao ?? null,
  })
  const ids = new Set([...indicadoresAtivos.value.map((i) => i.id), ...(a?.resultados ?? []).map((r) => r.indicadorId)])
  resultados.value = [...ids].map((id) => {
    const r = a?.resultados.find((x) => x.indicadorId === id)
    return { indicadorId: id, texto: r ? String(r.resultado).replace('.', ',') : '', justificativa: r?.justificativa ?? null }
  })
  descontos.value = multasDoAteste.value.map((p) => {
    const d = a?.descontosMulta.find((x) => x.processoId === p.id)
    return { processoId: p.id, texto: d ? d.valor.toFixed(2).replace('.', ',') : '' }
  })
  erros.value = {}
  erroGeral.value = null
  aberto.value = true
}

/** Designados na data e, para quem pode, a opção de atestar sem designação. */
const opcoesQuem = computed(() => {
  const opcoes: { value: number; label: string }[] = designadosNaData.value.map((r) => ({
    value: r.id,
    label: `${r.nome} (${r.descricaoPapel.toLowerCase()})`,
  }))
  const anterior = editando.value?.atestadoPorDirecao
  if (anterior) opcoes.push({ value: PELA_DIRECAO, label: `${anterior} (direção, sem designação)` })
  else if (podeSemDesignacao.value) opcoes.push({ value: PELA_DIRECAO, label: 'Eu, pela Direção/Administração (sem designação)' })
  return opcoes
})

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
  const multas = descontos.value.reduce((t, d) => {
    const v = d.texto.trim() ? lerValor(d.texto) : 0
    return t + (Number.isNaN(v) ? 0 : v)
  }, 0)
  const atestado = Number.isNaN(valor) ? null : valor - glosaImr - (Number.isNaN(adicional) ? 0 : adicional)
  return {
    porIndicador, soma, pct, limitado: maxima !== null && soma > maxima, glosaImr,
    adicional: Number.isNaN(adicional) ? 0 : adicional,
    atestado,
    multas,
    aPagar: atestado === null ? null : Math.round((atestado - multas) * 100) / 100,
  }
})

/** Número, emissão e valor do XML da nota; o mês do serviço continua com quem atesta. */
function preencherPelaNota(n: NotaXml) {
  if (n.numero) form.numeroDocumento = n.numero.slice(0, 30)
  if (n.emissao) form.dataEmissao = n.emissao
  if (n.valor !== null) form.valorTexto = valorDigitado(n.valor)
}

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
  descontos.value.forEach((d) => {
    const v = d.texto.trim() ? lerValor(d.texto) : 0
    const saldo = (processo(d.processoId)?.saldoMulta ?? 0) +
      (editando.value?.descontosMulta.find((x) => x.processoId === d.processoId)?.valor ?? 0)
    if (Number.isNaN(v) || v < 0) e[`m${d.processoId}`] = 'Valor inválido'
    else if (v > saldo + 0.001) e[`m${d.processoId}`] = `Saldo da multa: ${formatarMoeda(saldo)}`
  })
  if (previa.value.aPagar !== null && previa.value.aPagar < 0) e.multas = 'As multas passam do valor atestado'
  if (atestarDepois) {
    if (!form.responsavelId) e.responsavelId = 'Escolha quem atesta'
    if (!form.dataAteste) e.dataAteste = 'Informe a data'
  }
  erros.value = e
  if (Object.keys(e).length) return
  try {
    const salvo = await salvar.mutateAsync({
      id: editandoId.value,
      versao: editandoVersao.value,
      dados: {
        competencia: competenciaIso(form.competencia),
        tipoDocumento: form.tipoDocumento,
        numeroDocumento: form.numeroDocumento.trim(),
        dataEmissao: form.dataEmissao || null,
        valorDocumento: valor,
        glosaAdicional: adicional,
        motivoGlosaAdicional: form.motivoGlosaAdicional,
        responsavelId: form.responsavelId === PELA_DIRECAO ? null : form.responsavelId,
        pelaDirecao: form.responsavelId === PELA_DIRECAO,
        dataAteste: form.dataAteste || null,
        observacao: form.observacao,
        resultados: resultados.value.map((r) => ({
          indicadorId: r.indicadorId,
          resultado: r.texto.trim() ? lerNumero(r.texto) : null,
          justificativa: r.justificativa,
        })),
        descontosMulta: descontos.value
          .filter((d) => d.texto.trim())
          .map((d) => ({ processoId: d.processoId, valor: lerValor(d.texto) })),
      },
    })
    editandoId.value = salvo.id
    editandoVersao.value = salvo.versao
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
    title: a.situacao === 'ATESTADO' ? 'Excluir ateste?' : 'Excluir rascunho?',
    message: `O ateste de ${a.numeroDocumento} (${formatarCompetencia(a.competencia)}) será excluído.`,
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(() =>
    excluir.mutate(a.id, {
      onError: (err) => $q.notify({ type: 'negative', message: err instanceof ErroApi ? err.message : 'Não foi possível excluir.' }),
    }),
  )
}

const colunas = colunasOrdenaveis([
  { name: 'competencia', label: 'Mês', field: 'competencia', align: 'left' as const },
  { name: 'documento', label: 'Documento', field: 'numeroDocumento', align: 'left' as const },
  { name: 'valor', label: 'Valor', field: 'valorDocumento', align: 'right' as const },
  { name: 'glosa', label: 'Glosas', field: 'glosaTotal', align: 'right' as const },
  { name: 'atestado', label: 'Valor atestado', field: 'valorAtestado', align: 'right' as const },
  { name: 'pagar', label: 'Valor a pagar', field: 'valorAPagar', align: 'right' as const },
  { name: 'quem', label: 'Atestado por', field: (a: Ateste) => a.dataAteste, align: 'left' as const },
  { name: 'situacao', label: 'Situação', field: 'situacao', align: 'left' as const },
  { name: 'acoes', label: 'Ações', field: 'id', align: 'right' as const, headerClasses: 'sr-only' },
])
</script>

<template>
  <div class="q-gutter-y-md">
    <div class="row justify-between items-center q-col-gutter-sm">
      <p class="texto-secundario q-mb-none col">
        Ateste das faturas e notas fiscais pelo gestor ou fiscal designado: resultado dos indicadores do IMR no mês,
        glosas e valor liberado para pagamento. Só fatura atestada pode ser paga. Cada ateste tem o histórico do mês para anexar ao processo de pagamento.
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
          <q-td>{{ tipos.nome(a.tipoDocumento, a.dataEmissao) }} <span class="codigo">{{ a.numeroDocumento }}</span></q-td>
          <q-td class="text-right codigo">{{ formatarMoeda(a.valorDocumento) }}</q-td>
          <q-td class="text-right codigo">
            {{ a.glosaTotal ? formatarMoeda(a.glosaTotal) : '—' }}
            <div v-if="a.percentualGlosaImr" class="texto-secundario">IMR {{ formatarPercentual(a.percentualGlosaImr) }}</div>
          </q-td>
          <q-td class="text-right codigo">{{ formatarMoeda(a.valorAtestado) }}</q-td>
          <q-td class="text-right codigo">
            <strong>{{ formatarMoeda(a.valorAPagar) }}</strong>
            <div v-if="a.valorMultasDescontadas" class="texto-secundario">multa {{ formatarMoeda(a.valorMultasDescontadas) }}</div>
            <div v-if="faturas.get(a.id)?.pago" class="texto-secundario">
              {{ faturas.get(a.id)!.saldo ? `pago ${formatarMoeda(faturas.get(a.id)!.pago)}` : 'pago' }}
            </div>
          </q-td>
          <q-td>
            <template v-if="a.responsavel || a.atestadoPorDirecao">
              {{ descreverAutor(a.responsavel, a.atestadoPorDirecao) }}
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
              v-if="(a.situacao === 'RASCUNHO' && podeCompleto) || geral"
              flat
              dense
              no-caps
              color="primary"
              icon="sym_r_delete"
              label="Excluir"
              @click="confirmarExclusao(a)"
            />
            <q-btn
              v-if="a.situacao === 'ATESTADO' && podeCompleto && (geral || !faturas.get(a.id)?.pago)"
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
            <LerXmlNota :fornecedores="fornecedores" @lida="preencherPelaNota" />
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
              :options="tipos.opcoes(form.tipoDocumento, form.dataEmissao)"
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
              <template v-if="descontos.length">
                <div>Multas descontadas nesta fatura: {{ formatarMoeda(previa.multas) }}</div>
                <div>Valor a pagar: <strong>{{ previa.aPagar === null ? '—' : formatarMoeda(previa.aPagar) }}</strong></div>
              </template>
            </div>

            <div v-if="descontos.length" class="col-12">
              <p class="q-mb-xs"><strong>Desconto de multa nesta fatura</strong></p>
              <p class="texto-secundario q-mb-sm">
                O contrato prevê desconto da multa no faturamento. Lance aqui quanto da multa sai deste pagamento.
              </p>
              <div v-for="d in descontos" :key="d.processoId" class="row q-col-gutter-sm items-start q-mb-xs">
                <div class="col-12 col-sm-7">
                  Processo {{ processo(d.processoId)?.processoAdministrativo ?? 'sem número' }}
                  <div class="texto-secundario meta">
                    Multa de {{ formatarMoeda(processo(d.processoId)?.valorMulta ?? 0) }}, falta lançar
                    {{ formatarMoeda(processo(d.processoId)?.saldoMulta ?? 0) }}
                  </div>
                </div>
                <q-input
                  v-model="d.texto"
                  class="col-12 col-sm-5"
                  label="Descontar (R$)"
                  outlined
                  dense
                  inputmode="decimal"
                  :error="!!erros[`m${d.processoId}`]"
                  :error-message="erros[`m${d.processoId}`]"
                />
              </div>
              <p v-if="erros.multas" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erros.multas }}</p>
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
              :options="opcoesQuem"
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
