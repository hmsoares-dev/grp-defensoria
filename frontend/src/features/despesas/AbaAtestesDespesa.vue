<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { useTiposDocumento } from '../tabelas/listas'
import { type TipoDocumentoPagamento, useExecucao } from '../contratos/execucao'
import {
  type Ateste,
  competenciaIso,
  formatarCompetencia,
  mesAnterior,
  useAcaoAtesteDespesa,
  useAtestesDespesa,
  useSalvarAtesteDespesa,
} from '../contratos/fiscalizacao'
import type { FornecedorRef } from '../contratos/contratos'
import LerXmlNota from '../nota/LerXmlNota.vue'
import { type NotaXml, valorDigitado } from '../nota/nota'
import { useAcesso, useAdministradorGeral } from '../inicio/usuario'
import { formatarData, formatarMoeda, hojeIso, lerValor } from '../receita/formato'

/** Ateste das faturas da despesa sem contrato: quem atesta é informado por nome e cargo, sem fiscal designado. */
const props = defineProps<{ base: string; fornecedores?: FornecedorRef[] }>()
const $q = useQuasar()
const { editar: podeEditar, completo: podeCompleto } = useAcesso('despesas')
const geral = useAdministradorGeral()

const lista = useAtestesDespesa(() => props.base)
const execucao = useExecucao(() => props.base)
const pagoPorAteste = computed(() => new Map((execucao.data.value?.faturas ?? []).map((f) => [f.atesteId, f])))
const salvar = useSalvarAtesteDespesa(() => props.base)
const acao = useAcaoAtesteDespesa(() => props.base)

const tipos = useTiposDocumento()
const aberto = ref(false)
const editandoId = ref<number | null>(null)
const editandoVersao = ref<string | null>(null)
const form = reactive({
  competencia: '',
  tipoDocumento: 'NOTA_FISCAL' as TipoDocumentoPagamento,
  numeroDocumento: '',
  dataEmissao: null as string | null,
  valorTexto: '',
  glosaTexto: '',
  motivoGlosa: null as string | null,
  atestante: null as string | null,
  dataAteste: null as string | null,
  observacao: null as string | null,
})
const erros = ref<Record<string, string>>({})
const erroGeral = ref<string | null>(null)
const texto = (v: number) => v.toFixed(2).replace('.', ',')

function abrir(a: Ateste | null) {
  editandoId.value = a?.id ?? null
  editandoVersao.value = a?.versao ?? null
  Object.assign(form, {
    competencia: a ? `${a.competencia.slice(5, 7)}/${a.competencia.slice(0, 4)}` : mesAnterior(),
    tipoDocumento: a?.tipoDocumento ?? 'NOTA_FISCAL',
    numeroDocumento: a?.numeroDocumento ?? '',
    dataEmissao: a?.dataEmissao ?? null,
    valorTexto: a ? texto(a.valorDocumento) : '',
    glosaTexto: a?.glosaAdicional ? texto(a.glosaAdicional) : '',
    motivoGlosa: a?.motivoGlosaAdicional ?? null,
    atestante: a?.atestante ?? null,
    dataAteste: a?.dataAteste ?? hojeIso(),
    observacao: a?.observacao ?? null,
  })
  erros.value = {}
  erroGeral.value = null
  aberto.value = true
}

const glosa = computed(() => (form.glosaTexto.trim() ? lerValor(form.glosaTexto) : 0))
const aPagar = computed(() => {
  const v = lerValor(form.valorTexto)
  return Number.isNaN(v) || Number.isNaN(glosa.value) ? null : Math.round((v - glosa.value) * 100) / 100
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
  if (Number.isNaN(glosa.value) || glosa.value < 0) e.glosa = 'Valor inválido'
  else if (aPagar.value !== null && aPagar.value < 0) e.glosa = 'Passa do valor do documento'
  if (glosa.value > 0 && !form.motivoGlosa?.trim()) e.motivo = 'Informe o motivo'
  if (atestarDepois && !form.atestante?.trim()) e.atestante = 'Informe quem atesta'
  if (atestarDepois && !form.dataAteste) e.dataAteste = 'Informe a data'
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
        glosaAdicional: glosa.value,
        motivoGlosaAdicional: form.motivoGlosa,
        atestante: form.atestante,
        dataAteste: form.dataAteste || null,
        observacao: form.observacao,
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

function executar(a: Ateste, qual: 'atestado' | 'reabertura' | 'exclusao') {
  acao.mutate(
    { id: a.id, acao: qual },
    { onError: (err) => $q.notify({ type: 'negative', message: err instanceof ErroApi ? err.message : 'Não foi possível concluir.' }) },
  )
}

function confirmar(a: Ateste, qual: 'reabertura' | 'exclusao') {
  const reabrir = qual === 'reabertura'
  $q.dialog({
    title: reabrir ? 'Reabrir ateste?' : a.situacao === 'ATESTADO' ? 'Excluir ateste?' : 'Excluir rascunho?',
    message: reabrir
      ? `O ateste de ${a.numeroDocumento} volta a rascunho e pode ser alterado. Use só para corrigir erro.`
      : `O ateste de ${a.numeroDocumento} (${formatarCompetencia(a.competencia)}) será excluído.`,
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: reabrir ? 'Reabrir' : 'Excluir', unelevated: true, color: reabrir ? 'primary' : 'negative' },
  }).onOk(() => executar(a, qual))
}

const colunas = colunasOrdenaveis([
  { name: 'competencia', label: 'Mês', field: 'competencia', align: 'left' as const },
  { name: 'documento', label: 'Documento', field: 'numeroDocumento', align: 'left' as const },
  { name: 'valor', label: 'Valor', field: 'valorDocumento', align: 'right' as const },
  { name: 'glosa', label: 'Glosa', field: 'glosaAdicional', align: 'right' as const },
  { name: 'pagar', label: 'Valor a pagar', field: 'valorAPagar', align: 'right' as const },
  { name: 'quem', label: 'Atestado por', field: 'atestante', align: 'left' as const },
  { name: 'situacao', label: 'Situação', field: 'situacao', align: 'left' as const },
  { name: 'acoes', label: 'Ações', field: 'id', align: 'right' as const, headerClasses: 'sr-only' },
])
</script>

<template>
  <div class="q-gutter-y-md">
    <div class="row justify-between items-center q-col-gutter-sm">
      <p class="texto-secundario q-mb-none col">
        Confirmação de que o material foi entregue ou o serviço foi prestado. Só fatura atestada pode ser paga.
      </p>
      <div class="col-auto">
        <q-btn v-if="podeEditar" unelevated color="primary" icon="sym_r_add" label="Atestar fatura" @click="abrir(null)" />
      </div>
    </div>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="lista.error.value" class="texto-alerta">Não foi possível carregar: {{ lista.error.value.message }}</p>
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
          <q-td class="text-right codigo">{{ a.glosaAdicional ? formatarMoeda(a.glosaAdicional) : '—' }}</q-td>
          <q-td class="text-right codigo">
            <strong>{{ formatarMoeda(a.valorAPagar) }}</strong>
            <div v-if="pagoPorAteste.get(a.id)?.pago" class="texto-secundario">
              {{ pagoPorAteste.get(a.id)!.saldo ? `pago ${formatarMoeda(pagoPorAteste.get(a.id)!.pago)}` : 'pago' }}
            </div>
          </q-td>
          <q-td class="quem">
            {{ a.atestante ?? '—' }}
            <div v-if="a.atestante && a.dataAteste" class="texto-secundario">{{ formatarData(a.dataAteste) }}</div>
          </q-td>
          <q-td>
            <span class="situacao" :class="{ 'situacao--efetivada': a.situacao === 'ATESTADO' }">
              {{ a.situacao === 'ATESTADO' ? 'Atestado' : 'Rascunho' }}
            </span>
          </q-td>
          <q-td class="text-right acoes">
            <template v-if="a.situacao === 'RASCUNHO'">
              <q-btn v-if="podeEditar" flat dense round color="primary" icon="sym_r_edit" :aria-label="`Alterar ateste ${a.numeroDocumento}`" @click="abrir(a)"><q-tooltip>Alterar</q-tooltip></q-btn>
              <q-btn v-if="podeEditar" flat dense no-caps color="primary" icon="sym_r_task_alt" label="Atestar" @click="executar(a, 'atestado')" />
            </template>
            <q-btn
              v-else-if="podeCompleto && (geral || !pagoPorAteste.get(a.id)?.pago)"
              flat
              dense
              no-caps
              color="primary"
              icon="sym_r_lock_open"
              label="Reabrir"
              @click="confirmar(a, 'reabertura')"
            />
            <q-btn v-if="geral || (podeCompleto && a.situacao === 'RASCUNHO')" flat dense round color="primary" icon="sym_r_delete" :aria-label="`Excluir ateste ${a.numeroDocumento}`" @click="confirmar(a, 'exclusao')"><q-tooltip>Excluir</q-tooltip></q-btn>
          </q-td>
        </q-tr>
      </template>
    </q-table>

    <q-dialog v-model="aberto">
      <q-card class="dialogo" role="dialog" aria-labelledby="titulo-ateste-despesa">
        <q-form novalidate @submit.prevent="enviar(false)">
          <q-card-section>
            <h2 id="titulo-ateste-despesa" class="titulo-dialogo">{{ editandoId ? 'Alterar ateste' : 'Atestar fatura' }}</h2>
          </q-card-section>
          <q-card-section class="row q-col-gutter-md">
            <LerXmlNota :fornecedores="fornecedores" @lida="preencherPelaNota" />
            <q-input v-model="form.competencia" class="col-6 col-sm-3" mask="##/####" placeholder="MM/AAAA" stack-label label="Mês *" outlined dense :error="!!erros.competencia" :error-message="erros.competencia" />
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
            <q-input v-model="form.numeroDocumento" class="col-6 col-sm-3" label="Número *" outlined dense maxlength="30" :error="!!erros.numeroDocumento" :error-message="erros.numeroDocumento" />
            <q-input v-model="form.dataEmissao" class="col-6 col-sm-3" type="date" stack-label label="Emissão" outlined dense />
            <q-input v-model="form.valorTexto" class="col-6 col-sm-4" label="Valor do documento (R$) *" outlined dense inputmode="decimal" :error="!!erros.valor" :error-message="erros.valor" />
            <q-input v-model="form.glosaTexto" class="col-6 col-sm-4" label="Glosa (R$)" outlined dense inputmode="decimal" :error="!!erros.glosa" :error-message="erros.glosa" />
            <div class="col-12 col-sm-4 a-pagar" aria-live="polite">
              Valor a pagar <strong>{{ aPagar !== null && aPagar >= 0 ? formatarMoeda(aPagar) : '—' }}</strong>
            </div>
            <q-input v-if="form.glosaTexto.trim()" v-model="form.motivoGlosa" class="col-12" label="Motivo da glosa *" outlined dense maxlength="1000" :error="!!erros.motivo" :error-message="erros.motivo" />
            <q-input v-model="form.atestante" class="col-12 col-sm-8" label="Atestado por (nome e cargo)" outlined dense maxlength="200" :error="!!erros.atestante" :error-message="erros.atestante" />
            <q-input v-model="form.dataAteste" class="col-12 col-sm-4" type="date" stack-label label="Data do ateste" outlined dense :error="!!erros.dataAteste" :error-message="erros.dataAteste" />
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
.quem { white-space: normal; }
.a-pagar { display: flex; align-items: center; gap: 0.4rem; }
</style>
