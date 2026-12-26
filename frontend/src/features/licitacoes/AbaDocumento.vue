<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { useRegistroAberto } from '../../api/registroAberto'
import { useAcesso, useAdministradorGeral } from '../inicio/usuario'
import { formatarData } from '../receita/formato'
import {
  DOCUMENTOS,
  type Processo,
  SITUACOES_DOCUMENTO,
  type TipoDocumento,
  useAcaoDocumento,
  useDocumento,
  useDominios,
} from './licitacoes'

/** ETP (art. 18, §1º) ou TR (art. 6º, XXIII) por seções, com as obrigatórias marcadas. */
const props = defineProps<{ processo: Processo; tipo: TipoDocumento }>()
const $q = useQuasar()
const consulta = useDocumento(() => props.processo.resumo.id, props.tipo)
const doc = computed(() => consulta.data.value ?? null)
const dominios = useDominios()
const acao = useAcaoDocumento(() => props.processo.resumo.id, props.tipo)
const pode = useAcesso('licitacoes')
const geral = useAdministradorGeral()

const secoes = computed(() => (dominios.data.value?.secoes ?? []).filter((s) => s.tipo === props.tipo))
const form = reactive<{ responsavel: string; secoes: Record<string, string> }>({ responsavel: '', secoes: {} })
const erro = ref<string | null>(null)
const aviso = ref<string | null>(null)

const aberto = useRegistroAberto({
  registro: () => doc.value,
  versao: (d) => d.versao,
  dados: (d) => [d.responsavel, d.secoes],
  preencher: (d) => {
    form.responsavel = d.responsavel ?? ''
    form.secoes = { ...d.secoes }
  },
  estado: () => form,
})

const preparatoria = computed(() =>
  geral.value
    ? props.processo.resumo.situacao !== 'SUSPENSA'
    : props.processo.resumo.fase === 'PREPARATORIA' && props.processo.resumo.situacao === 'EM_ANDAMENTO',
)
const editavel = computed(() => pode.editar.value && preparatoria.value && (doc.value?.situacao ?? 'RASCUNHO') === 'RASCUNHO')
const preenchidas = computed(() => secoes.value.filter((s) => form.secoes[s.chave]?.trim()).length)

async function executar(acaoDoc: 'conclusao' | 'dispensa' | 'reabertura', corpo?: unknown, sucesso?: string) {
  erro.value = null
  aviso.value = null
  try {
    await acao.mutateAsync({ acao: acaoDoc, corpo })
    aviso.value = sucesso ?? null
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível concluir.'
  }
}

async function gravar(sucesso?: string) {
  erro.value = null
  aviso.value = null
  try {
    aberto.gravado(await acao.mutateAsync({ acao: 'salvar', versao: aberto.versao.value!, corpo: form }))
    aviso.value = sucesso ?? null
    return true
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
    return false
  }
}

const salvar = () => gravar(`${props.tipo} salvo.`)

async function concluir() {
  if (await gravar()) await executar('conclusao', undefined, `${DOCUMENTOS[props.tipo]} concluído.`)
}

function dispensar() {
  $q.dialog({
    title: `Dispensar o ${props.tipo}?`,
    message: 'Informe a justificativa (ex.: contratação de pequeno valor, art. 75, ou objeto comum padronizado).',
    prompt: { model: '', type: 'textarea', outlined: true },
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Dispensar', unelevated: true, color: 'primary' },
  }).onOk((justificativa: string) => executar('dispensa', { justificativa }, `${props.tipo} dispensado.`))
}
</script>

<template>
  <div class="q-gutter-y-md">
    <div class="situacao bg-creme row items-center justify-between">
      <div>
        <strong>{{ DOCUMENTOS[tipo] }}</strong> ·
        {{ SITUACOES_DOCUMENTO[doc?.situacao ?? 'RASCUNHO'] }}
        <span v-if="doc?.concluidoEm" class="texto-secundario">
          por {{ doc.concluidoPor }} em {{ formatarData(doc.concluidoEm.slice(0, 10)) }}
        </span>
        <div v-if="doc?.justificativaDispensa" class="texto-secundario">Justificativa: {{ doc.justificativaDispensa }}</div>
      </div>
      <div class="texto-secundario">{{ preenchidas }} de {{ secoes.length }} seções preenchidas</div>
    </div>

    <p v-if="erro" role="alert" class="texto-alerta">{{ erro }}</p>
    <p v-if="aviso" role="status" class="aviso"><q-icon name="sym_r_check_circle" />{{ aviso }}</p>

    <template v-if="doc?.situacao !== 'DISPENSADO'">
      <q-input v-model="form.responsavel" :readonly="!editavel" label="Responsável pela elaboração" outlined dense style="max-width: 480px" />
      <div v-for="s in secoes" :key="s.chave" class="secao">
        <div class="row items-baseline q-gutter-x-sm">
          <strong>{{ s.inciso }} · {{ s.titulo }}</strong>
          <q-badge v-if="doc?.obrigatorias.includes(s.chave)" color="primary" label="obrigatória" />
          <q-badge v-if="doc?.faltando.includes(s.chave)" color="negative" label="falta preencher" />
        </div>
        <div class="texto-secundario pequeno">{{ s.ajuda }}</div>
        <q-input v-model="form.secoes[s.chave]" :readonly="!editavel" type="textarea" autogrow outlined dense class="q-mt-xs" />
      </div>
    </template>

    <div v-if="pode.editar.value && preparatoria" class="row justify-end q-gutter-sm">
      <template v-if="editavel">
        <q-btn v-if="tipo === 'ETP'" flat no-caps color="primary" label="Dispensar o ETP" @click="dispensar" />
        <q-btn outline color="primary" icon="sym_r_save" label="Salvar rascunho" :loading="acao.isPending.value" @click="salvar" />
        <q-btn unelevated color="primary" icon="sym_r_task_alt" label="Concluir" :loading="acao.isPending.value" @click="concluir" />
      </template>
      <q-btn
        v-else
        outline
        color="primary"
        icon="sym_r_lock_open"
        label="Reabrir para edição"
        @click="executar('reabertura', undefined, 'Documento reaberto.')"
      />
    </div>
  </div>
</template>

<style scoped>
.situacao { padding: 0.75rem 1rem; border-radius: 8px; border-left: 4px solid var(--grp-interface); }
.secao { border-bottom: 1px dashed var(--grp-interface); padding-bottom: 0.75rem; }
.pequeno { font-size: 0.8rem; }
</style>
