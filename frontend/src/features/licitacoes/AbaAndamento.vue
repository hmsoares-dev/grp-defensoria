<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { useRegistroAberto } from '../../api/registroAberto'
import { useAcesso, useAdministradorGeral } from '../inicio/usuario'
import { formatarData, hojeIso } from '../receita/formato'
import { encerrado, type Fase, PARECERES, type Processo, rotulos, SITUACOES_PROCESSO, type SituacaoProcesso, useAcaoProcesso } from './licitacoes'

/** Fase preparatória (parecer, orçamento, autorização), andamento das fases e encerramento. */
const props = defineProps<{ processo: Processo }>()
const emit = defineEmits<{ irPara: [aba: string] }>()
const $q = useQuasar()
const acao = useAcaoProcesso(() => props.processo.resumo.id)
const pode = useAcesso('licitacoes')
const geral = useAdministradorGeral()
const erro = ref<string | null>(null)
const aviso = ref<string | null>(null)

const p = computed(() => props.processo)
const emAndamento = computed(() => p.value.resumo.situacao === 'EM_ANDAMENTO')
const editavel = computed(() => pode.editar.value && emAndamento.value)
/** O Administrador Geral corrige a preparatória em qualquer fase; suspenso, só depois de retomar. */
const preparatoriaEditavel = computed(
  () => pode.editar.value && (geral.value ? p.value.resumo.situacao !== 'SUSPENSA' : emAndamento.value),
)
const bloqueios = computed(() => p.value.pendencias.filter((x) => x.bloqueia))

async function executar(caminho: string, corpo?: unknown, sucesso?: string) {
  return tentar(() => acao.mutateAsync({ metodo: 'POST', caminho, corpo }), sucesso)
}

async function tentar(fazer: () => Promise<unknown>, sucesso?: string) {
  erro.value = null
  aviso.value = null
  try {
    await fazer()
    aviso.value = sucesso ?? null
    return true
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível concluir.'
    return false
  }
}

// ---------- Preparatória ----------
const dadosPreparatoria = (x: Processo) => ({
  parecerJuridicoData: x.parecerJuridicoData,
  parecerJuridicoConclusao: x.parecerJuridicoConclusao,
  parecerJuridicoObservacao: x.parecerJuridicoObservacao,
  disponibilidadeOrcamentaria: x.disponibilidadeOrcamentaria,
  autorizacaoData: x.autorizacaoData,
  autorizacaoAutoridade: x.autorizacaoAutoridade,
})
const prep = reactive(dadosPreparatoria(p.value))
const aberto = useRegistroAberto({
  registro: () => props.processo,
  chave: (x) => x.resumo.id,
  versao: (x) => x.versao,
  dados: dadosPreparatoria,
  preencher: (x) => Object.assign(prep, dadosPreparatoria(x)),
  estado: () => prep,
})
const salvarPreparatoria = () =>
  tentar(async () => {
    const salvo = await acao.mutateAsync({ metodo: 'PUT', caminho: '/preparatoria', versao: aberto.versao.value!, corpo: prep })
    if (salvo) aberto.gravado(salvo)
  }, 'Dados da fase preparatória salvos.')

// ---------- Fases ----------
const proxima = reactive<{ fase: Fase | null; data: string; observacao: string }>({
  fase: p.value.proximasFases[0]?.fase ?? null,
  data: hojeIso(),
  observacao: '',
})
const pulando = computed(() => !!proxima.fase && proxima.fase !== p.value.proximasFases[0]?.fase)

async function avancar() {
  if (await executar('/fase', { ...proxima, observacao: proxima.observacao || null }, 'Fase registrada.')) {
    proxima.observacao = ''
  }
}

function voltar() {
  const seq = p.value.sequencia
  const atual = seq.findIndex((s) => s.fase === p.value.resumo.fase)
  const anterior = seq[atual - 1]
  if (!anterior) return
  $q.dialog({
    title: `Voltar para “${anterior.nome}”?`,
    message: 'Explique o motivo (ex.: recurso provido, erro no registro):',
    prompt: { model: '', type: 'textarea', outlined: true },
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Voltar', unelevated: true, color: 'primary' },
  }).onOk((observacao: string) => executar('/fase/volta', { fase: anterior.fase, observacao }, 'Fase desfeita.'))
}

/** Só o Administrador Geral: o processo encerrado volta a andar a partir da fase escolhida. */
const reabrindo = ref(false)
const reabertura = reactive<{ fase: Fase | null; observacao: string }>({ fase: null, observacao: '' })
function abrirReabertura() {
  const seq = p.value.sequencia.filter((s) => s.fase !== 'ENCERRADA')
  Object.assign(reabertura, { fase: seq[seq.length - 1]?.fase ?? null, observacao: '' })
  erro.value = null
  reabrindo.value = true
}
async function reabrir() {
  if (await executar('/fase/volta', reabertura, 'Processo reaberto.')) reabrindo.value = false
}

function suspender() {
  $q.dialog({
    title: 'Suspender o processo?',
    message: 'Motivo (ex.: impugnação, decisão do TCE):',
    prompt: { model: '', type: 'textarea', outlined: true },
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Suspender', unelevated: true, color: 'primary' },
  }).onOk((motivo: string) => executar('/suspensao', { motivo }, 'Processo suspenso.'))
}

// ---------- Encerramento ----------
const encerrando = ref(false)
const fim = reactive<{ situacao: SituacaoProcesso; motivo: string; data: string }>({ situacao: 'HOMOLOGADA', motivo: '', data: hojeIso() })
const opcoesFim = rotulos(SITUACOES_PROCESSO).filter((o) => !['EM_ANDAMENTO', 'SUSPENSA'].includes(o.value))

async function encerrar() {
  if (await executar('/encerramento', { ...fim, motivo: fim.motivo || null }, `Processo ${SITUACOES_PROCESSO[fim.situacao].toLowerCase()}.`)) {
    encerrando.value = false
  }
}
</script>

<template>
  <div class="q-gutter-y-lg">
    <p v-if="erro" role="alert" class="texto-alerta">{{ erro }}</p>
    <p v-if="aviso" role="status" class="aviso"><q-icon name="sym_r_check_circle" />{{ aviso }}</p>

    <!-- Linha do tempo -->
    <div class="linha-tempo">
      <div
        v-for="(s, i) in p.sequencia"
        :key="s.fase"
        class="etapa"
        :class="{
          feita: p.sequencia.findIndex((x) => x.fase === p.resumo.fase) > i,
          atual: s.fase === p.resumo.fase,
        }"
      >
        <span class="bolinha">{{ i + 1 }}</span>
        <span>{{ s.nome }}</span>
      </div>
    </div>
    <div v-if="p.resumo.situacao !== 'EM_ANDAMENTO'" class="situacao bg-creme">
      <strong>{{ SITUACOES_PROCESSO[p.resumo.situacao] }}</strong>
      <span v-if="p.motivoSituacao"> · {{ p.motivoSituacao }}</span>
      <q-btn
        v-if="p.resumo.situacao === 'SUSPENSA' && pode.editar.value"
        class="q-ml-md"
        outline
        dense
        color="primary"
        icon="sym_r_play_arrow"
        label="Retomar"
        @click="executar('/retomada', undefined, 'Processo retomado.')"
      />
      <q-btn
        v-if="geral && encerrado(p)"
        class="q-ml-md"
        outline
        dense
        color="primary"
        icon="sym_r_lock_open"
        label="Reabrir processo"
        @click="abrirReabertura"
      />
    </div>

    <!-- Pendências -->
    <div v-if="p.pendencias.length" class="pendencias">
      <h3 class="subtitulo">O que falta para avançar</h3>
      <div v-for="(x, i) in p.pendencias" :key="i" class="row items-center q-gutter-x-sm">
        <q-icon :name="x.bloqueia ? 'sym_r_block' : 'sym_r_info'" :color="x.bloqueia ? 'negative' : 'grey-7'" />
        <span>{{ x.mensagem }}</span>
        <q-btn v-if="x.aba" flat dense no-caps size="sm" color="primary" label="ir" @click="emit('irPara', x.aba)" />
      </div>
    </div>

    <!-- Preparatória -->
    <div v-if="p.resumo.fase === 'PREPARATORIA' || geral" class="bloco">
      <h3 class="subtitulo">Fase preparatória (Lei 14.133, arts. 18, 53 e 72)</h3>
      <fieldset :disabled="!preparatoriaEditavel" class="campos">
        <div class="row q-col-gutter-md">
          <q-input v-model="prep.parecerJuridicoData" class="col-6 col-md-3" type="date" stack-label label="Parecer jurídico em" outlined dense />
          <q-select
            v-model="prep.parecerJuridicoConclusao"
            class="col-6 col-md-3"
            :options="rotulos(PARECERES)"
            label="Conclusão do parecer"
            emit-value
            map-options
            clearable
            outlined
            dense
          />
          <q-input v-model="prep.parecerJuridicoObservacao" class="col-12 col-md-6" label="Observações do parecer" outlined dense />
          <q-input
            v-model="prep.disponibilidadeOrcamentaria"
            class="col-12"
            label="Previsão de recursos orçamentários (dotação, reserva)"
            outlined
            dense
          />
          <q-input v-model="prep.autorizacaoData" class="col-6 col-md-3" type="date" stack-label label="Autorizado em" outlined dense />
          <q-input v-model="prep.autorizacaoAutoridade" class="col-6 col-md-9" label="Autoridade que autorizou" outlined dense />
        </div>
      </fieldset>
      <div v-if="preparatoriaEditavel" class="row justify-end q-mt-sm">
        <q-btn outline color="primary" icon="sym_r_save" label="Salvar fase preparatória" @click="salvarPreparatoria" />
      </div>
    </div>

    <!-- Avançar -->
    <div v-if="editavel && p.proximasFases.length" class="bloco">
      <h3 class="subtitulo">Registrar a próxima fase</h3>
      <div class="row q-col-gutter-md">
        <q-select
          v-model="proxima.fase"
          class="col-12 col-md-4"
          :options="p.proximasFases.map((f) => ({ value: f.fase, label: f.nome }))"
          label="Fase"
          emit-value
          map-options
          outlined
          dense
        />
        <q-input v-model="proxima.data" class="col-6 col-md-3" type="date" stack-label label="Início em" outlined dense />
        <q-input
          v-model="proxima.observacao"
          class="col-12 col-md-5"
          :label="pulando ? 'Por que pular fases? *' : 'Observação'"
          outlined
          dense
        />
      </div>
      <div class="row justify-end q-gutter-sm q-mt-sm">
        <q-btn v-if="p.resumo.fase !== 'PREPARATORIA'" flat no-caps color="primary" icon="sym_r_undo" label="Desfazer última fase" @click="voltar" />
        <q-btn flat no-caps color="primary" icon="sym_r_pause" label="Suspender" @click="suspender" />
        <q-btn
          unelevated
          color="primary"
          icon="sym_r_arrow_forward"
          label="Avançar"
          :disable="p.resumo.fase === 'PREPARATORIA' && bloqueios.length > 0"
          @click="avancar"
        />
      </div>
    </div>

    <div v-if="editavel && p.resumo.fase !== 'PREPARATORIA'" class="row justify-end">
      <q-btn outline color="primary" icon="sym_r_flag" label="Encerrar o processo" @click="encerrando = true" />
    </div>

    <!-- Histórico -->
    <div>
      <h3 class="subtitulo">Histórico</h3>
      <q-timeline color="primary" layout="dense">
        <q-timeline-entry
          v-for="h in [...p.historico].reverse()"
          :key="h.id"
          :title="h.nome"
          :subtitle="`${formatarData(h.inicio)}${h.fim ? ' a ' + formatarData(h.fim) : ' (atual)'} · ${h.registradoPor}`"
        >
          <div v-if="h.observacao">{{ h.observacao }}</div>
        </q-timeline-entry>
      </q-timeline>
    </div>

    <q-dialog v-model="reabrindo">
      <q-card style="width: 480px">
        <q-card-section><div class="text-h6">Reabrir o processo</div></q-card-section>
        <q-card-section class="q-gutter-y-md">
          <q-select
            v-model="reabertura.fase"
            :options="p.sequencia.filter((s) => s.fase !== 'ENCERRADA').map((s) => ({ value: s.fase, label: s.nome }))"
            label="Voltar para a fase"
            emit-value
            map-options
            outlined
            dense
          />
          <q-input v-model="reabertura.observacao" type="textarea" autogrow label="Motivo *" outlined />
          <p v-if="erro" role="alert" class="texto-alerta q-mb-none">{{ erro }}</p>
        </q-card-section>
        <q-card-actions align="right">
          <q-btn v-close-popup outline color="primary" label="Cancelar" />
          <q-btn
            unelevated
            color="primary"
            label="Reabrir"
            :disable="!reabertura.fase || !reabertura.observacao.trim()"
            :loading="acao.isPending.value"
            @click="reabrir"
          />
        </q-card-actions>
      </q-card>
    </q-dialog>

    <q-dialog v-model="encerrando">
      <q-card style="min-width: 460px">
        <q-card-section><div class="text-h6">Encerrar o processo</div></q-card-section>
        <q-card-section class="q-gutter-y-md">
          <q-select v-model="fim.situacao" :options="opcoesFim" label="Resultado" emit-value map-options outlined dense />
          <q-input v-model="fim.data" type="date" stack-label label="Data" outlined dense />
          <q-input
            v-model="fim.motivo"
            type="textarea"
            autogrow
            :label="fim.situacao === 'HOMOLOGADA' ? 'Observação' : 'Motivo *'"
            outlined
          />
          <p class="texto-secundario q-mb-none">
            Itens sem resultado ficam como deserto, fracassado ou cancelado, conforme o resultado escolhido.
          </p>
        </q-card-section>
        <q-card-actions align="right">
          <q-btn v-close-popup outline color="primary" label="Cancelar" />
          <q-btn unelevated color="primary" label="Encerrar" :loading="acao.isPending.value" @click="encerrar" />
        </q-card-actions>
      </q-card>
    </q-dialog>
  </div>
</template>

<style scoped>
.subtitulo { font-size: 1rem; font-weight: 600; margin: 0 0 0.5rem; color: var(--q-primary); }
.campos { border: 0; padding: 0; margin: 0; }
.bloco { border: 1px solid var(--grp-interface); border-radius: 8px; padding: 1rem; }
.pendencias { border-left: 4px solid var(--grp-alerta); padding: 0.5rem 1rem; background: color-mix(in srgb, var(--grp-alerta) 6%, var(--grp-fundo)); border-radius: 4px; }
.situacao { padding: 0.75rem 1rem; border-radius: 8px; border-left: 4px solid var(--grp-interface); }
.linha-tempo { display: flex; flex-wrap: wrap; gap: 0.5rem; }
.etapa {
  display: flex;
  align-items: center;
  gap: 0.4rem;
  padding: 0.3rem 0.75rem 0.3rem 0.3rem;
  border-radius: 999px;
  border: 1px solid var(--grp-borda);
  color: var(--grp-texto-secundario);
  font-size: 0.85rem;
}
.etapa .bolinha {
  width: 1.5rem;
  height: 1.5rem;
  border-radius: 50%;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: var(--grp-preenchimento);
  font-weight: 600;
}
.etapa.feita { border-color: var(--grp-interface); color: var(--grp-texto); }
.etapa.feita .bolinha { background: var(--grp-interface); color: var(--grp-fundo); }
.etapa.atual { border-color: var(--q-primary); background: var(--q-primary); color: var(--grp-texto-sobre-primario); }
.etapa.atual .bolinha { background: var(--grp-texto-sobre-primario); color: var(--q-primary); }
</style>
