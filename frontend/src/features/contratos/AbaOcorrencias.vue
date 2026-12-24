<script setup lang="ts">
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { useAcesso } from '../inicio/usuario'
import { formatarData, hojeIso } from '../receita/formato'
import { useResponsaveis } from './contratos'
import {
  type DadosOcorrencia,
  descreverAutor,
  GRAVIDADES,
  PELA_DIRECAO,
  type Ocorrencia,
  SITUACOES_OCORRENCIA,
  type SituacaoOcorrencia,
  TIPOS_OCORRENCIA,
  useExcluirOcorrencia,
  useOcorrencias,
  useSalvarOcorrencia,
} from './fiscalizacao'

const props = defineProps<{ contratoId: number }>()
const $q = useQuasar()
const { editar: podeEditar, completo: podeExcluir } = useAcesso('contratos')
/** Administrador e Direção do Departamento de Contratos registram sem estar designados. */
const { editar: podeSemDesignacao } = useAcesso('contratos.direcao-fiscalizacao')

const lista = useOcorrencias(() => props.contratoId)
const responsaveis = useResponsaveis(() => props.contratoId)
const salvar = useSalvarOcorrencia(() => props.contratoId)
const excluir = useExcluirOcorrencia(() => props.contratoId)

const filtro = ref<'abertas' | 'todas'>('abertas')
const linhas = computed(() =>
  (lista.data.value ?? []).filter((o) => filtro.value === 'todas' || o.situacao === 'ABERTA'),
)

const aberto = ref(false)
const editando = ref<Ocorrencia | null>(null)
const form = reactive<DadosOcorrencia>(vazio())
const erros = ref<Record<string, string>>({})
const erroGeral = ref<string | null>(null)

function vazio(): DadosOcorrencia {
  return {
    tipo: 'OCORRENCIA', gravidade: 'LEVE', dataOcorrencia: hojeIso(), assunto: '', descricao: '', responsavelId: null,
    pelaDirecao: false, prazoRegularizacao: null, dataCiencia: null, resposta: null, dataResposta: null, situacao: 'ABERTA',
    dataEncerramento: null,
  }
}

/** Só quem estava designado na data pode registrar. */
const designadosNaData = computed(() =>
  (responsaveis.data.value ?? []).filter(
    (r) =>
      !form.dataOcorrencia ||
      ((!r.dataInicio || r.dataInicio <= form.dataOcorrencia) && (!r.dataFim || r.dataFim >= form.dataOcorrencia)),
  ),
)

/** Designados na data e, para quem pode, a opção de registrar sem designação. */
const opcoesQuem = computed(() => {
  const opcoes: { value: number; label: string }[] = designadosNaData.value.map((r) => ({
    value: r.id,
    label: `${r.nome} (${r.descricaoPapel.toLowerCase()})`,
  }))
  const anterior = editando.value?.registradoPorDirecao
  if (anterior) opcoes.push({ value: PELA_DIRECAO, label: `${anterior} (direção, sem designação)` })
  else if (podeSemDesignacao.value) opcoes.push({ value: PELA_DIRECAO, label: 'Eu, pela Direção/Administração (sem designação)' })
  return opcoes
})

function abrir(o: Ocorrencia | null) {
  editando.value = o
  Object.assign(form, o ? { ...o, responsavelId: o.responsavel?.id ?? PELA_DIRECAO, pelaDirecao: !o.responsavel } : vazio())
  if (!o && designadosNaData.value.length === 1) form.responsavelId = designadosNaData.value[0]!.id
  erros.value = {}
  erroGeral.value = null
  aberto.value = true
}

async function enviar() {
  const e: Record<string, string> = {}
  if (!form.dataOcorrencia) e.dataOcorrencia = 'Informe a data'
  else if (form.dataOcorrencia > hojeIso()) e.dataOcorrencia = 'Não pode ser futura'
  if (!form.assunto.trim()) e.assunto = 'Informe o assunto'
  if (!form.descricao.trim()) e.descricao = 'Descreva o que aconteceu'
  if (!form.responsavelId) e.responsavelId = 'Escolha quem registra'
  if ((form.situacao === 'REGULARIZADA' || form.situacao === 'ARQUIVADA') && !form.dataEncerramento)
    e.dataEncerramento = 'Informe a data'
  erros.value = e
  if (Object.keys(e).length) return
  try {
    const pelaDirecao = form.responsavelId === PELA_DIRECAO
    await salvar.mutateAsync({
      id: editando.value?.id ?? null,
      versao: editando.value?.versao ?? null,
      dados: { ...form, pelaDirecao, responsavelId: pelaDirecao ? null : form.responsavelId },
    })
    aberto.value = false
  } catch (err) {
    erroGeral.value = err instanceof ErroApi ? err.message : 'Não foi possível salvar. Tente novamente.'
  }
}

function confirmarExclusao(o: Ocorrencia) {
  $q.dialog({
    title: `Excluir a ocorrência ${o.numeroFormatado}?`,
    message: 'O registro sai do contrato (fica na trilha de auditoria). Prefira arquivar quando ela não procede.',
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(() =>
    excluir.mutate(o.id, {
      onError: (err) => $q.notify({ type: 'negative', message: err instanceof ErroApi ? err.message : 'Não foi possível excluir.' }),
    }),
  )
}

const situacoesEscolhiveis = computed(() =>
  (Object.keys(SITUACOES_OCORRENCIA) as SituacaoOcorrencia[])
    .filter((s) => s !== 'ENCAMINHADA_SANCAO' || form.situacao === 'ENCAMINHADA_SANCAO')
    .map((s) => ({ value: s, label: SITUACOES_OCORRENCIA[s] })),
)

const colunas = colunasOrdenaveis([
  { name: 'numero', label: 'Nº', field: 'numero', align: 'left' as const },
  { name: 'data', label: 'Data', field: 'dataOcorrencia', align: 'left' as const },
  { name: 'tipo', label: 'Tipo', field: (o: Ocorrencia) => TIPOS_OCORRENCIA[o.tipo], align: 'left' as const },
  { name: 'assunto', label: 'Assunto', field: 'assunto', align: 'left' as const },
  { name: 'gravidade', label: 'Gravidade', field: 'gravidade', align: 'left' as const },
  { name: 'responsavel', label: 'Registrada por', field: (o: Ocorrencia) => descreverAutor(o.responsavel, o.registradoPorDirecao), align: 'left' as const },
  { name: 'prazo', label: 'Prazo para regularizar', field: 'prazoRegularizacao', align: 'left' as const },
  { name: 'situacao', label: 'Situação', field: (o: Ocorrencia) => SITUACOES_OCORRENCIA[o.situacao], align: 'left' as const },
  { name: 'acoes', label: 'Ações', field: 'id', align: 'right' as const, headerClasses: 'sr-only' },
])
</script>

<template>
  <div class="q-gutter-y-md">
    <div class="row justify-between items-center q-col-gutter-sm">
      <p class="texto-secundario q-mb-none col">
        Registro próprio do gestor e dos fiscais (Lei 14.133/2021, art. 117, §1º): falhas na execução, notificações à
        contratada, prazos para regularizar e a resposta dela. Ocorrências graves podem virar processo sancionatório.
      </p>
      <q-btn v-if="podeEditar" unelevated color="primary" icon="sym_r_add" label="Registrar ocorrência" @click="abrir(null)" />
    </div>

    <q-btn-toggle
      v-model="filtro"
      no-caps
      unelevated
      toggle-color="primary"
      color="white"
      text-color="primary"
      class="borda-interface"
      :options="[
        { value: 'abertas', label: 'Abertas' },
        { value: 'todas', label: 'Todas' },
      ]"
    />

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="linhas.length === 0" class="texto-secundario">
      {{ filtro === 'abertas' ? 'Nenhuma ocorrência aberta.' : 'Nenhuma ocorrência registrada.' }}
    </p>
    <q-table
      v-else
      class="tabela-grp"
      flat
      bordered
      dense
      :rows="linhas"
      :columns="colunas"
      row-key="id"
      hide-bottom
      :pagination="{ rowsPerPage: 0 }"
    >
      <template #body="{ row: o }: { row: Ocorrencia }">
        <q-tr>
          <q-td class="codigo">{{ o.numeroFormatado }}</q-td>
          <q-td>{{ formatarData(o.dataOcorrencia) }}</q-td>
          <q-td>{{ TIPOS_OCORRENCIA[o.tipo] }}</q-td>
          <q-td class="assunto">
            {{ o.assunto }}
            <div class="texto-secundario descricao">{{ o.descricao }}</div>
          </q-td>
          <q-td>
            <span class="situacao" :class="{ 'situacao--grave': o.gravidade === 'GRAVE' }">{{ GRAVIDADES[o.gravidade] }}</span>
          </q-td>
          <q-td>{{ descreverAutor(o.responsavel, o.registradoPorDirecao) }}</q-td>
          <q-td>
            <template v-if="o.prazoRegularizacao">
              {{ formatarData(o.prazoRegularizacao) }}
              <span v-if="o.prazoVencido" class="texto-alerta"><q-icon name="sym_r_schedule" /> vencido</span>
            </template>
            <template v-else>—</template>
          </q-td>
          <q-td>
            {{ SITUACOES_OCORRENCIA[o.situacao] }}
            <div v-if="o.dataEncerramento" class="texto-secundario">em {{ formatarData(o.dataEncerramento) }}</div>
          </q-td>
          <q-td class="text-right">
            <q-btn v-if="podeEditar" flat dense no-caps color="primary" icon="sym_r_edit" label="Alterar" @click="abrir(o)" />
            <q-btn
              v-if="podeExcluir && !o.processoSancionatorioId"
              flat
              dense
              no-caps
              color="primary"
              icon="sym_r_delete"
              label="Excluir"
              @click="confirmarExclusao(o)"
            />
          </q-td>
        </q-tr>
      </template>
    </q-table>

    <q-dialog v-model="aberto">
      <q-card class="dialogo" role="dialog" aria-labelledby="titulo-ocorrencia">
        <q-form novalidate @submit.prevent="enviar">
          <q-card-section>
            <h2 id="titulo-ocorrencia" class="titulo-dialogo">
              {{ editando ? `Ocorrência ${editando.numeroFormatado}` : 'Registrar ocorrência' }}
            </h2>
          </q-card-section>
          <q-card-section class="row q-col-gutter-md">
            <q-option-group
              v-model="form.tipo"
              class="col-12"
              type="radio"
              inline
              aria-label="Tipo"
              :options="[
                { value: 'OCORRENCIA', label: 'Ocorrência' },
                { value: 'NOTIFICACAO', label: 'Notificação à contratada' },
              ]"
            />
            <q-input
              v-model="form.dataOcorrencia"
              class="col-6 col-sm-4"
              type="date"
              stack-label
              label="Data *"
              outlined
              dense
              :error="!!erros.dataOcorrencia"
              :error-message="erros.dataOcorrencia"
            />
            <q-select
              v-model="form.gravidade"
              class="col-6 col-sm-3"
              label="Gravidade *"
              outlined
              dense
              emit-value
              map-options
              :options="Object.entries(GRAVIDADES).map(([value, label]) => ({ value, label }))"
            />
            <q-select
              v-model="form.responsavelId"
              class="col-12 col-sm-5"
              label="Registrada por *"
              outlined
              dense
              emit-value
              map-options
              :options="opcoesQuem"
              :hint="designadosNaData.length ? undefined : 'Ninguém designado nesta data (aba Gestores e fiscais)'"
              :error="!!erros.responsavelId"
              :error-message="erros.responsavelId"
            />
            <q-input
              v-model="form.assunto"
              class="col-12"
              label="Assunto *"
              outlined
              dense
              maxlength="200"
              :error="!!erros.assunto"
              :error-message="erros.assunto"
            />
            <q-input
              v-model="form.descricao"
              class="col-12"
              type="textarea"
              autogrow
              label="O que aconteceu *"
              outlined
              dense
              maxlength="4000"
              :error="!!erros.descricao"
              :error-message="erros.descricao"
            />
            <q-input
              v-model="form.prazoRegularizacao"
              class="col-6"
              type="date"
              stack-label
              label="Prazo para regularizar"
              outlined
              dense
            />
            <q-input v-model="form.dataCiencia" class="col-6" type="date" stack-label label="Ciência da contratada" outlined dense />
            <q-input
              v-model="form.resposta"
              class="col-12 col-sm-8"
              type="textarea"
              autogrow
              label="Resposta da contratada"
              outlined
              dense
              maxlength="4000"
            />
            <q-input v-model="form.dataResposta" class="col-12 col-sm-4" type="date" stack-label label="Data da resposta" outlined dense />
            <q-select
              v-model="form.situacao"
              class="col-6"
              label="Situação"
              outlined
              dense
              emit-value
              map-options
              :disable="form.situacao === 'ENCAMINHADA_SANCAO'"
              :options="situacoesEscolhiveis"
              :hint="form.situacao === 'ENCAMINHADA_SANCAO' ? 'Vinculada a um processo sancionatório' : undefined"
            />
            <q-input
              v-if="form.situacao === 'REGULARIZADA' || form.situacao === 'ARQUIVADA'"
              v-model="form.dataEncerramento"
              class="col-6"
              type="date"
              stack-label
              :label="form.situacao === 'REGULARIZADA' ? 'Regularizada em *' : 'Arquivada em *'"
              outlined
              dense
              :error="!!erros.dataEncerramento"
              :error-message="erros.dataEncerramento"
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
.assunto { white-space: normal; min-width: 14rem; }
.descricao { font-size: 0.8rem; max-width: 28rem; overflow: hidden; text-overflow: ellipsis; display: -webkit-box; -webkit-line-clamp: 2; line-clamp: 2; -webkit-box-orient: vertical; }
.situacao--grave { border: 1px solid var(--grp-alerta); color: var(--grp-alerta); }
</style>
