<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { useAcesso } from '../inicio/usuario'
import { formatarData } from '../receita/formato'
import { type ResultadoEnvio, useEnviarPncp, useEnviosPncp, usePreviaPncp, useSituacaoPncp } from './licitacoes'

/** Prévia do que será enviado ao PNCP, botão de envio e histórico. Usado no PCA e no processo. */
const props = withDefaults(
  defineProps<{ base: string; pendente: boolean; publicado: boolean; o: string; area?: string; bloqueado?: boolean }>(),
  { area: 'licitacoes.pncp', bloqueado: false },
)
const $q = useQuasar()

const verPrevia = ref(false)
const previa = usePreviaPncp(() => props.base, verPrevia)
const envios = useEnviosPncp(() => props.base)
const situacao = useSituacaoPncp()
const enviar = useEnviarPncp(() => props.base)
const pode = useAcesso(props.area)
const resultado = ref<ResultadoEnvio | null>(null)
const erro = ref<string | null>(null)

const ambiente = computed(() => situacao.data.value?.status.ambiente ?? '')
const producao = computed(() => ambiente.value === 'PRODUCAO')

function confirmar() {
  $q.dialog({
    title: producao.value ? 'Publicar no PNCP (produção)?' : 'Enviar ao PNCP de treinamento?',
    message: producao.value
      ? `O envio publica ${props.o} no Portal Nacional de Contratações Públicas, aberto a qualquer pessoa. Confira a prévia antes.`
      : `O envio vai para o ambiente de treinamento do PNCP (testes), não para o portal oficial.`,
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Enviar', unelevated: true, color: 'primary' },
  }).onOk(async () => {
    erro.value = null
    try {
      resultado.value = await enviar.mutateAsync()
    } catch (e) {
      erro.value = e instanceof ErroApi ? e.message : 'Não foi possível enviar.'
    }
  })
}

function json(texto: string | null) {
  if (!texto) return ''
  try {
    return JSON.stringify(JSON.parse(texto), null, 2)
  } catch {
    return texto
  }
}
</script>

<template>
  <div class="q-gutter-y-md">
    <div class="situacao bg-creme">
      <div>
        <span class="texto-secundario">Situação no PNCP:</span>
        <strong v-if="!publicado"> ainda não publicado</strong>
        <strong v-else-if="pendente"> publicado, com alterações a reenviar</strong>
        <strong v-else> publicado e em dia</strong>
      </div>
      <div class="texto-secundario">
        Ambiente: <strong>{{ producao ? 'Produção (portal oficial)' : 'Treinamento (testes)' }}</strong>
        <template v-if="situacao.data.value && !situacao.data.value.status.configurado">
          · usuário do PNCP ainda não configurado no servidor (veja
          <router-link to="/licitacoes/pncp">Integração com o PNCP</router-link>)
        </template>
      </div>
    </div>

    <div class="row q-gutter-sm">
      <q-btn outline color="primary" icon="sym_r_preview" label="Ver o que será enviado" @click="verPrevia = true; previa.refetch()" />
      <q-btn
        v-if="pode.editar.value"
        unelevated
        color="primary"
        icon="sym_r_cloud_upload"
        :label="publicado ? 'Enviar alterações ao PNCP' : 'Publicar no PNCP'"
        :disable="bloqueado || (publicado && !pendente)"
        :loading="enviar.isPending.value"
        @click="confirmar"
      />
    </div>

    <p v-if="erro" role="alert" class="texto-alerta">{{ erro }}</p>
    <div v-if="resultado" role="status" :class="resultado.sucesso ? 'aviso' : 'texto-alerta'">
      <q-icon :name="resultado.sucesso ? 'sym_r_check_circle' : 'sym_r_error'" /> {{ resultado.mensagem }}
    </div>

    <div v-if="verPrevia">
      <h3 class="subtitulo">Prévia do envio</h3>
      <p v-if="previa.isFetching.value" class="texto-secundario">Montando…</p>
      <p v-else-if="previa.error.value" class="texto-alerta">{{ previa.error.value.message }}</p>
      <p v-else-if="previa.data.value?.length === 0" class="texto-secundario">Nada a enviar: o PNCP já está em dia.</p>
      <q-list v-else bordered separator class="rounded-borders">
        <q-expansion-item
          v-for="(op, i) in previa.data.value"
          :key="i"
          :label="op.descricao"
          :caption="`${op.metodo} ${op.endereco}`"
          icon="sym_r_send"
          dense
        >
          <pre class="json">{{ json(op.conteudo) }}</pre>
        </q-expansion-item>
      </q-list>
    </div>

    <div>
      <h3 class="subtitulo">Histórico de envios</h3>
      <p v-if="!envios.data.value?.length" class="texto-secundario">Nenhum envio ainda.</p>
      <q-list v-else bordered separator class="rounded-borders">
        <q-expansion-item
          v-for="e in envios.data.value"
          :key="e.id"
          :icon="e.sucesso ? 'sym_r_check_circle' : 'sym_r_error'"
          :header-class="e.sucesso ? '' : 'text-negative'"
          :label="`${e.operacao} · ${e.sucesso ? 'ok' : 'falhou'} (HTTP ${e.statusHttp ?? '-'})`"
          :caption="`${formatarData(e.enviadoEm.slice(0, 10))} ${e.enviadoEm.slice(11, 16)} · ${e.enviadoPor} · ${e.ambiente === 'PRODUCAO' ? 'produção' : 'treinamento'}`"
          dense
        >
          <div class="q-pa-sm">
            <div class="texto-secundario">{{ e.metodo }} {{ e.endereco }}</div>
            <pre v-if="e.conteudo" class="json">{{ json(e.conteudo) }}</pre>
            <div class="texto-secundario">Resposta:</div>
            <pre class="json">{{ json(e.resposta) || '(vazia)' }}</pre>
          </div>
        </q-expansion-item>
      </q-list>
    </div>
  </div>
</template>

<style scoped>
.situacao { padding: 0.75rem 1rem; border-radius: 8px; border-left: 4px solid var(--grp-interface); }
.subtitulo { font-size: 1rem; font-weight: 600; margin: 0.5rem 0; color: var(--q-primary); }
.json {
  font-size: 0.75rem;
  max-height: 320px;
  overflow: auto;
  background: #f6f6f0;
  padding: 0.5rem;
  border-radius: 4px;
  white-space: pre-wrap;
  word-break: break-all;
}
</style>
