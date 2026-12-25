<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { useAcesso, useAdministradorGeral } from '../inicio/usuario'
import { formatarData, formatarMoeda, hojeIso, lerValor } from '../receita/formato'
import { useNumeroRegra } from '../tabelas/regras'
import { type Contrato, MASCARA_PROCESSO, PADRAO_PROCESSO } from './contratos'
import {
  type DadosProcesso,
  FASES,
  FORMAS_COBRANCA,
  INFRACOES,
  type Processo,
  RESULTADOS_RECURSO,
  SANCOES,
  type Sancao,
  SITUACOES_MULTA,
  useExcluirProcesso,
  useImr,
  useOcorrencias,
  useProcessos,
  useSalvarDescontoMulta,
  useSalvarProcesso,
} from './fiscalizacao'

const props = defineProps<{ contrato: Contrato }>()
const $q = useQuasar()
const { editar: podeEditar, completo: podeExcluir } = useAcesso('contratos')
const geral = useAdministradorGeral()

const lista = useProcessos(() => props.contrato.id)
const ocorrencias = useOcorrencias(() => props.contrato.id)
const salvar = useSalvarProcesso(() => props.contrato.id)
const excluir = useExcluirProcesso(() => props.contrato.id)
const imr = useImr(() => props.contrato.id)
const salvarDesconto = useSalvarDescontoMulta(() => props.contrato.id)

/** Previsão contratual de desconto da multa no faturamento (cláusula do contrato). */
const descontoPrevisto = computed(() => imr.data.value?.descontoMultaFaturamento ?? false)
function alterarPrevisao(previsto: boolean) {
  if (!imr.data.value) return
  salvarDesconto.mutate({ previsto, versao: imr.data.value.versao }, {
    onError: (err) => $q.notify({ type: 'negative', message: err instanceof ErroApi ? err.message : 'Não foi possível salvar.' }),
  })
}
const formasCobranca = computed(() =>
  opcoes(FORMAS_COBRANCA).filter((o) => o.value !== 'DESCONTO_PAGAMENTO' || descontoPrevisto.value
    || form.formaCobrancaMulta === 'DESCONTO_PAGAMENTO'),
)

const opcoes = <T extends string>(r: Record<T, string>) => (Object.keys(r) as T[]).map((value) => ({ value, label: r[value] }))
const opcoesInfracao = (Object.keys(INFRACOES) as (keyof typeof INFRACOES)[]).map((k) => ({
  value: k,
  label: `Inciso ${k}: ${INFRACOES[k]}`,
}))

// ---- Formulário ----
const aberto = ref(false)
const editando = ref<Processo | null>(null)
const form = reactive<DadosProcesso>(vazio())
/** Limites e prazos em vigor na data de cada ato (Tabelas, Regras do sistema). */
const regra = (codigo: string, data: () => string | null = () => form.dataDecisao) => useNumeroRegra(codigo, () => data() || hojeIso())
const pctMinimo = regra('SANCAO_MULTA_MINIMA')
const pctMaximo = regra('SANCAO_MULTA_MAXIMA')
const prazoDefesa = regra('SANCAO_PRAZO_DEFESA', () => form.dataNotificacao)
const prazoRecurso = regra('SANCAO_PRAZO_RECURSO', () => form.dataIntimacaoDecisao)
const impedimentoMaximo = regra('SANCAO_IMPEDIMENTO_MAXIMO')
const inidoneidadeMinima = regra('SANCAO_INIDONEIDADE_MINIMA')
const inidoneidadeMaxima = regra('SANCAO_INIDONEIDADE_MAXIMA')
const doContrato = (pct: number) => formatarMoeda(Math.round(props.contrato.valorOriginal * pct) / 100)
const dicaMulta = computed(() =>
  pctMinimo.value == null || pctMaximo.value == null
    ? 'Vale o contrato e a decisão'
    : `Pela lei, de ${doContrato(pctMinimo.value)} a ${doContrato(pctMaximo.value)} (${pctMinimo.value.toLocaleString('pt-BR')}% a ${pctMaximo.value.toLocaleString('pt-BR')}%); vale o contrato e a decisão`,
)
const multaTexto = ref('')
const erros = ref<Record<string, string>>({})
const erroGeral = ref<string | null>(null)

function vazio(): DadosProcesso {
  return {
    fornecedorId: null, processoAdministrativo: null, dataAbertura: hojeIso(), infracao: null, sancaoProposta: 'ADVERTENCIA',
    descricaoFatos: '', dataNotificacao: null, dataDefesa: null, decisao: null, dataDecisao: null, fundamentoDecisao: null,
    sancaoAplicada: null, valorMulta: null, prazoMeses: null, dataInicioEfeitos: null, dataPublicacao: null,
    dataIntimacaoDecisao: null, dataRecurso: null, resultadoRecurso: null, dataJulgamentoRecurso: null,
    formaCobrancaMulta: null, situacaoMulta: null, dataRegistroCadastro: null, observacao: null, ocorrenciaIds: [],
  }
}

function abrir(p: Processo | null) {
  editando.value = p
  if (p) {
    const { fornecedor, ocorrencias: ocs, ...resto } = p
    Object.assign(form, vazio(), resto, { fornecedorId: fornecedor.id, ocorrenciaIds: ocs.map((o) => o.id) })
  } else {
    Object.assign(form, vazio(), {
      fornecedorId: props.contrato.fornecedores.length === 1 ? props.contrato.fornecedores[0]!.id : null,
    })
  }
  multaTexto.value = form.valorMulta ? String(form.valorMulta.toFixed(2)).replace('.', ',') : ''
  erros.value = {}
  erroGeral.value = null
  aberto.value = true
}

/** Ocorrências que podem entrar: as livres e as já deste processo. */
const ocorrenciasDisponiveis = computed(() =>
  (ocorrencias.data.value ?? [])
    .filter((o) => !o.processoSancionatorioId || o.processoSancionatorioId === editando.value?.id)
    .map((o) => ({ value: o.id, label: `${o.numeroFormatado} · ${formatarData(o.dataOcorrencia)} · ${o.assunto}` })),
)

const comPrazo = computed(() => form.sancaoAplicada === 'IMPEDIMENTO' || form.sancaoAplicada === 'INIDONEIDADE')
const comMulta = computed(() => form.decisao === 'APLICADA' && (form.sancaoAplicada === 'MULTA' || !!multaTexto.value.trim()))

function propor(s: Sancao) {
  if (!form.sancaoAplicada) form.sancaoAplicada = s
}

async function enviar() {
  const e: Record<string, string> = {}
  if (!form.fornecedorId) e.fornecedorId = 'Escolha o fornecedor'
  if (form.processoAdministrativo && !PADRAO_PROCESSO.test(form.processoAdministrativo))
    e.processoAdministrativo = 'Use o formato AAAA/NNNNNNN'
  if (!form.dataAbertura) e.dataAbertura = 'Informe a data'
  if (!form.infracao) e.infracao = 'Escolha a infração'
  if (!form.descricaoFatos.trim()) e.descricaoFatos = 'Descreva os fatos'
  const multa = multaTexto.value.trim() ? lerValor(multaTexto.value) : null
  if (form.decisao === 'APLICADA') {
    if (!form.dataNotificacao) e.dataNotificacao = 'Notifique a contratada antes de aplicar a sanção'
    if (!form.dataDecisao) e.dataDecisao = 'Informe a data'
    if (!form.sancaoAplicada) e.sancaoAplicada = 'Escolha a sanção'
    if (multa !== null && Number.isNaN(multa)) e.valorMulta = 'Valor inválido'
    else if (form.sancaoAplicada === 'MULTA' && multa === null) e.valorMulta = 'Informe o valor'
    if (multa !== null && !form.formaCobrancaMulta) e.formaCobrancaMulta = 'Informe como será cobrada'
    if (comPrazo.value && !form.prazoMeses) e.prazoMeses = 'Informe o prazo'
  } else if (form.decisao === 'ARQUIVADA' && !form.dataDecisao) e.dataDecisao = 'Informe a data'
  erros.value = e
  if (Object.keys(e).length) return
  try {
    await salvar.mutateAsync({
      id: editando.value?.id ?? null,
      versao: editando.value?.versao ?? null,
      dados: { ...form, processoAdministrativo: form.processoAdministrativo || null, valorMulta: multa },
    })
    aberto.value = false
  } catch (err) {
    erroGeral.value = err instanceof ErroApi ? err.message : 'Não foi possível salvar. Tente novamente.'
  }
}

function confirmarExclusao(p: Processo) {
  $q.dialog({
    title: 'Excluir processo sancionatório?',
    message: 'As ocorrências vinculadas voltam a ficar abertas.',
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(() =>
    excluir.mutate(p.id, {
      onError: (err) => $q.notify({ type: 'negative', message: err instanceof ErroApi ? err.message : 'Não foi possível excluir.' }),
    }),
  )
}

/** Etapas do processo para a linha do tempo. */
function etapas(p: Processo) {
  return [
    { rotulo: 'Abertura', data: p.dataAbertura, feito: true },
    { rotulo: 'Notificação', data: p.dataNotificacao, feito: !!p.dataNotificacao },
    {
      rotulo: 'Defesa',
      data: p.dataDefesa,
      feito: !!p.dataDefesa,
      extra: p.prazoDefesa && !p.dataDefesa ? `prazo ${formatarData(p.prazoDefesa)}` : null,
    },
    { rotulo: p.decisao === 'ARQUIVADA' ? 'Arquivamento' : 'Decisão', data: p.dataDecisao, feito: !!p.decisao },
    {
      rotulo: 'Recurso',
      data: p.dataRecurso,
      feito: !!p.dataRecurso,
      extra: p.prazoRecurso && !p.dataRecurso ? `prazo ${formatarData(p.prazoRecurso)}` : null,
    },
  ]
}
</script>

<template>
  <div class="q-gutter-y-md">
    <div class="row justify-between items-center q-col-gutter-sm">
      <p class="texto-secundario q-mb-none col">
        Processos de responsabilização da contratada (Lei 14.133/2021, arts. 155 a 163): advertência, multa (valor
        conforme o contrato e a decisão), impedimento e inidoneidade, com defesa e recurso nos prazos de Tabelas, Regras do sistema.
      </p>
      <q-btn v-if="podeEditar" unelevated color="primary" icon="sym_r_gavel" label="Abrir processo" @click="abrir(null)" />
    </div>

    <q-checkbox
      :model-value="descontoPrevisto"
      :disable="!podeEditar || imr.isPending.value || salvarDesconto.isPending.value"
      label="O contrato prevê desconto da multa no faturamento"
      @update:model-value="alterarPrevisao"
    />
    <p class="texto-secundario q-mt-none">
      Com a previsão marcada, a multa pode ser cobrada por desconto e é lançada no ateste das faturas (aba Atestes).
    </p>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="lista.data.value?.length === 0" class="texto-secundario">Nenhum processo sancionatório.</p>
    <q-card v-for="p in lista.data.value ?? []" :key="p.id" flat bordered class="cartao">
      <q-card-section>
        <div class="row items-start justify-between q-col-gutter-sm">
          <div class="col">
            <h3 class="titulo-processo">
              {{ p.processoAdministrativo ? `Processo ${p.processoAdministrativo}` : 'Processo sancionatório' }}
              <span class="situacao q-ml-sm" :class="{ 'situacao--efetivada': p.fase === 'CONCLUIDO' }">{{ FASES[p.fase] }}</span>
            </h3>
            <p class="q-mb-xs">{{ p.fornecedor.nome }} · Inciso {{ p.infracao }} do art. 155: {{ p.descricaoInfracao }}</p>
            <p class="q-mb-xs">
              <span class="texto-secundario">Proposta:</span> {{ SANCOES[p.sancaoProposta] }}
              <template v-if="p.decisao === 'APLICADA' && p.sancaoAplicada">
                · <span class="texto-secundario">Aplicada:</span> <strong>{{ SANCOES[p.sancaoAplicada] }}</strong>
                <template v-if="p.prazoMeses"> por {{ p.prazoMeses }} meses</template>
                <template v-if="p.dataInicioEfeitos && p.dataFimEfeitos">
                  ({{ formatarData(p.dataInicioEfeitos) }} a {{ formatarData(p.dataFimEfeitos) }})
                </template>
              </template>
              <template v-if="p.valorMulta">
                · <span class="texto-secundario">Multa:</span> {{ formatarMoeda(p.valorMulta) }} ({{ p.percentualMulta?.toLocaleString('pt-BR') }}%)
                · {{ p.situacaoMulta ? SITUACOES_MULTA[p.situacaoMulta] : '' }}
                <template v-if="p.valorDescontado !== null">
                  · <span class="texto-secundario">Descontado:</span> {{ formatarMoeda(p.valorDescontado) }}
                  <template v-if="p.saldoMulta"> (falta {{ formatarMoeda(p.saldoMulta) }})</template>
                </template>
              </template>
            </p>
          </div>
          <div class="col-auto acoes">
            <q-btn v-if="podeEditar" flat dense no-caps color="primary" icon="sym_r_edit" label="Atualizar" @click="abrir(p)" />
            <q-btn
              v-if="podeExcluir && (geral || !p.decisao)"
              flat
              dense
              no-caps
              color="primary"
              icon="sym_r_delete"
              label="Excluir"
              @click="confirmarExclusao(p)"
            />
          </div>
        </div>
        <ol class="linha-tempo" aria-label="Andamento do processo">
          <li v-for="e in etapas(p)" :key="e.rotulo" :class="{ feito: e.feito }">
            <q-icon :name="e.feito ? 'sym_r_check_circle' : 'sym_r_radio_button_unchecked'" class="icone-interface" />
            <span>{{ e.rotulo }}</span>
            <span class="texto-secundario">{{ e.data ? formatarData(e.data) : (e.extra ?? '—') }}</span>
          </li>
        </ol>
        <ul v-if="p.pendencias.length" class="pendencias">
          <li v-for="(t, k) in p.pendencias" :key="k"><q-icon name="sym_r_pending_actions" /> {{ t }}</li>
        </ul>
        <p v-if="p.ocorrencias.length" class="q-mb-none texto-secundario">
          Ocorrências: {{ p.ocorrencias.map((o) => `${o.numeroFormatado} (${o.assunto})`).join(', ') }}
        </p>
      </q-card-section>
    </q-card>

    <q-dialog v-model="aberto">
      <q-card class="dialogo" role="dialog" aria-labelledby="titulo-processo">
        <q-form novalidate @submit.prevent="enviar">
          <q-card-section>
            <h2 id="titulo-processo" class="titulo-dialogo">{{ editando ? 'Atualizar processo sancionatório' : 'Abrir processo sancionatório' }}</h2>
          </q-card-section>
          <q-card-section class="row q-col-gutter-md">
            <h3 class="col-12 secao">1. Abertura</h3>
            <q-select
              v-model="form.fornecedorId"
              class="col-12 col-sm-8"
              label="Contratada *"
              outlined
              dense
              emit-value
              map-options
              :options="contrato.fornecedores.map((f) => ({ value: f.id, label: f.nome }))"
              :error="!!erros.fornecedorId"
              :error-message="erros.fornecedorId"
            />
            <q-input
              v-model="form.processoAdministrativo"
              class="col-12 col-sm-4"
              label="Processo administrativo"
              :mask="MASCARA_PROCESSO"
              outlined
              dense
              :error="!!erros.processoAdministrativo"
              :error-message="erros.processoAdministrativo"
            />
            <q-input
              v-model="form.dataAbertura"
              class="col-12 col-sm-4"
              type="date"
              stack-label
              label="Abertura *"
              outlined
              dense
              :error="!!erros.dataAbertura"
              :error-message="erros.dataAbertura"
            />
            <q-select
              v-model="form.sancaoProposta"
              class="col-12 col-sm-8"
              label="Sanção proposta *"
              outlined
              dense
              emit-value
              map-options
              :options="opcoes(SANCOES)"
            />
            <q-select
              v-model="form.infracao"
              class="col-12"
              label="Infração (art. 155) *"
              outlined
              dense
              emit-value
              map-options
              :options="opcoesInfracao"
              :error="!!erros.infracao"
              :error-message="erros.infracao"
            />
            <q-input
              v-model="form.descricaoFatos"
              class="col-12"
              type="textarea"
              autogrow
              label="Fatos *"
              outlined
              dense
              maxlength="4000"
              :error="!!erros.descricaoFatos"
              :error-message="erros.descricaoFatos"
            />
            <q-select
              v-model="form.ocorrenciaIds"
              class="col-12"
              label="Ocorrências que fundamentam"
              outlined
              dense
              multiple
              use-chips
              emit-value
              map-options
              :options="ocorrenciasDisponiveis"
            />

            <h3 class="col-12 secao">2. Defesa prévia<template v-if="prazoDefesa"> ({{ prazoDefesa }} dias úteis)</template></h3>
            <q-input
              v-model="form.dataNotificacao"
              class="col-6"
              type="date"
              stack-label
              label="Notificação da contratada"
              outlined
              dense
              :error="!!erros.dataNotificacao"
              :error-message="erros.dataNotificacao"
            />
            <q-input v-model="form.dataDefesa" class="col-6" type="date" stack-label label="Defesa apresentada em" outlined dense />

            <h3 class="col-12 secao">3. Decisão</h3>
            <q-option-group
              v-model="form.decisao"
              class="col-12"
              type="radio"
              inline
              aria-label="Decisão"
              :options="[
                { value: null, label: 'Ainda não decidido' },
                { value: 'APLICADA', label: 'Sanção aplicada' },
                { value: 'ARQUIVADA', label: 'Arquivado' },
              ]"
              @update:model-value="(v: string | null) => v === 'APLICADA' && propor(form.sancaoProposta)"
            />
            <template v-if="form.decisao">
              <q-input
                v-model="form.dataDecisao"
                class="col-6 col-sm-4"
                type="date"
                stack-label
                label="Data da decisão *"
                outlined
                dense
                :error="!!erros.dataDecisao"
                :error-message="erros.dataDecisao"
              />
              <q-select
                v-if="form.decisao === 'APLICADA'"
                v-model="form.sancaoAplicada"
                class="col-6 col-sm-8"
                label="Sanção aplicada *"
                outlined
                dense
                emit-value
                map-options
                :options="opcoes(SANCOES)"
                :error="!!erros.sancaoAplicada"
                :error-message="erros.sancaoAplicada"
              />
              <q-input
                v-model="form.fundamentoDecisao"
                class="col-12"
                type="textarea"
                autogrow
                label="Fundamentação da decisão"
                outlined
                dense
                maxlength="4000"
              />
              <template v-if="form.decisao === 'APLICADA'">
                <template v-if="comPrazo">
                  <q-input
                    v-model.number="form.prazoMeses"
                    class="col-6 col-sm-4"
                    type="number"
                    :label="form.sancaoAplicada === 'IMPEDIMENTO' ? `Prazo (meses, até ${impedimentoMaximo ?? '…'}) *` : `Prazo (${inidoneidadeMinima ?? '…'} a ${inidoneidadeMaxima ?? '…'} meses) *`"
                    outlined
                    dense
                    :error="!!erros.prazoMeses"
                    :error-message="erros.prazoMeses"
                  />
                  <q-input
                    v-model="form.dataInicioEfeitos"
                    class="col-6 col-sm-4"
                    type="date"
                    stack-label
                    label="Início dos efeitos"
                    outlined
                    dense
                  />
                </template>
                <q-input
                  v-model="multaTexto"
                  class="col-12 col-sm-4"
                  :label="form.sancaoAplicada === 'MULTA' ? 'Valor da multa (R$) *' : 'Multa junto (R$, opcional)'"
                  :hint="dicaMulta"
                  outlined
                  dense
                  inputmode="decimal"
                  :error="!!erros.valorMulta"
                  :error-message="erros.valorMulta"
                />
                <template v-if="comMulta">
                  <q-select
                    v-model="form.formaCobrancaMulta"
                    class="col-6"
                    label="Cobrança da multa *"
                    outlined
                    dense
                    emit-value
                    map-options
                    :options="formasCobranca"
                    :hint="descontoPrevisto ? undefined : 'Desconto nos pagamentos só com previsão no contrato'"
                    :error="!!erros.formaCobrancaMulta"
                    :error-message="erros.formaCobrancaMulta"
                  />
                  <q-select
                    v-model="form.situacaoMulta"
                    class="col-6"
                    label="Situação da multa"
                    outlined
                    dense
                    emit-value
                    map-options
                    :options="opcoes(SITUACOES_MULTA)"
                  />
                </template>
                <q-input v-model="form.dataPublicacao" class="col-6 col-sm-4" type="date" stack-label label="Publicação no DOE" outlined dense />
                <q-input
                  v-model="form.dataRegistroCadastro"
                  class="col-6 col-sm-4"
                  type="date"
                  stack-label
                  label="Registro no CEIS/CNEP"
                  outlined
                  dense
                />
              </template>

              <h3 class="col-12 secao">4. Recurso<template v-if="prazoRecurso"> ({{ prazoRecurso }} dias úteis da intimação)</template></h3>
              <q-input
                v-model="form.dataIntimacaoDecisao"
                class="col-6 col-sm-4"
                type="date"
                stack-label
                label="Intimação da decisão"
                outlined
                dense
              />
              <q-input v-model="form.dataRecurso" class="col-6 col-sm-4" type="date" stack-label label="Recurso apresentado em" outlined dense />
              <template v-if="form.dataRecurso">
                <q-select
                  v-model="form.resultadoRecurso"
                  class="col-6 col-sm-4"
                  label="Resultado do recurso"
                  outlined
                  dense
                  clearable
                  emit-value
                  map-options
                  :options="opcoes(RESULTADOS_RECURSO)"
                />
                <q-input
                  v-if="form.resultadoRecurso"
                  v-model="form.dataJulgamentoRecurso"
                  class="col-6 col-sm-4"
                  type="date"
                  stack-label
                  label="Julgamento do recurso *"
                  outlined
                  dense
                />
              </template>
            </template>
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
.cartao { border-color: var(--grp-interface); }
.titulo-processo { font-size: 1.05rem; margin: 0 0 0.25rem; color: var(--grp-primario); }
.acoes { white-space: nowrap; }
.secao { font-size: 0.95rem; margin: 0.5rem 0 0; color: var(--grp-primario); border-bottom: 1px solid var(--grp-interface); padding-bottom: 0.2rem; }
.linha-tempo { display: flex; flex-wrap: wrap; gap: 0.5rem 1.5rem; list-style: none; padding: 0; margin: 0.75rem 0 0.5rem; }
.linha-tempo li { display: flex; gap: 0.35rem; align-items: center; font-size: 0.9rem; }
.linha-tempo li:not(.feito) { color: var(--grp-texto-secundario); }
.pendencias { list-style: none; padding: 0.5rem 0.75rem; margin: 0 0 0.5rem; background: var(--grp-fundo-creme); border-left: 4px solid var(--grp-alerta); border-radius: 6px; font-size: 0.9rem; }
.pendencias li { color: var(--grp-texto); }
</style>
