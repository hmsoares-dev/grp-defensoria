<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { useAcesso, useAdministradorGeral } from '../inicio/usuario'
import { formatarData } from '../receita/formato'
import { type Envio, type ResultadoEnvio, textoEnvio, useConferirEnvio, useCorrigirPncp, useEnviarPncp, useEnviosPncp, useExcluirDoPncp, usePreviaPncp, useSituacaoPncp } from './licitacoes'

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
const conferir = useConferirEnvio(() => props.base)
const pode = useAcesso(props.area)
const geral = useAdministradorGeral()
const excluir = useExcluirDoPncp(() => props.base)
const corrigir = useCorrigirPncp(() => props.base)
const corrigindo = ref(false)
const processo = computed(() => props.base.startsWith('/licitacoes'))
const aConferir = computed(() => envios.data.value?.find((e) => e.aConferir) ?? null)
const recebido = ref<Envio | null>(null)
const ano = ref<number | null>(null)
const numero = ref<number | null>(null)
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
      void envios.refetch()
    }
  })
}

/** Recebido na primeira publicação pede o número do portal; nos outros casos basta confirmar. */
function informar(e: Envio, chegou: boolean) {
  erro.value = null
  if (chegou && e.primeiraPublicacao) {
    ano.value = null
    numero.value = null
    recebido.value = e
    return
  }
  $q.dialog({
    title: chegou ? 'O PNCP recebeu este envio?' : 'O PNCP não recebeu este envio?',
    message: chegou
      ? 'O GRP vai marcar como enviado, sem enviar de novo.'
      : 'O GRP vai liberar um novo envio. Confirme só depois de conferir no portal: se o PNCP tiver recebido, a publicação sairá em duplicidade.',
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Confirmar', unelevated: true, color: 'primary' },
  }).onOk(() => gravarConferencia(e, chegou))
}

async function gravarConferencia(e: Envio, chegou: boolean) {
  erro.value = null
  try {
    await conferir.mutateAsync({ id: e.id, recebido: chegou, ano: ano.value || null, numero: numero.value || null })
    recebido.value = null
    resultado.value = null
    $q.notify({ type: 'positive', message: chegou ? 'Marcado como recebido pelo PNCP.' : 'Liberado para enviar de novo.' })
  } catch (x) {
    erro.value = x instanceof ErroApi ? x.message : 'Não foi possível gravar a conferência.'
  }
}

/** Só o Administrador Geral. A API explica a consequência e a tela pede a justificativa. */
async function excluirPublicacao() {
  erro.value = null
  resultado.value = null
  try {
    resultado.value = await excluir.mutateAsync('/pncp/exclusao')
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível excluir a publicação.'
    void envios.refetch()
  }
}

function abrirCorrecao() {
  ano.value = null
  numero.value = null
  erro.value = null
  corrigindo.value = true
}

async function gravarCorrecao() {
  erro.value = null
  try {
    await corrigir.mutateAsync({ ano: ano.value || null, numero: numero.value || null })
    corrigindo.value = false
    resultado.value = null
    $q.notify({ type: 'positive', message: 'Registro corrigido. Nada foi enviado ao PNCP.' })
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível corrigir o registro.'
  }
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

    <div v-if="aConferir" class="conferir" role="alert">
      <strong>Envio sem confirmação do PNCP: {{ aConferir.operacao }}</strong>
      <p class="q-my-sm">
        A resposta não chegou ou não foi clara, e o PNCP pode ter recebido. Confira no portal e informe abaixo. Até lá, o GRP não
        envia nada mais, para não publicar em duplicidade.
      </p>
      <div v-if="pode.editar.value" class="row q-gutter-sm">
        <q-btn outline color="primary" icon="sym_r_check" label="O PNCP recebeu" @click="informar(aConferir, true)" />
        <q-btn outline color="primary" icon="sym_r_close" label="O PNCP não recebeu" @click="informar(aConferir, false)" />
      </div>
    </div>

    <q-dialog :model-value="!!recebido" @update:model-value="recebido = null">
      <q-card v-if="recebido" style="width: 420px">
        <q-card-section>
          <h3 class="subtitulo">Dados que aparecem no PNCP</h3>
          <p class="texto-secundario">Copie do portal, para o GRP ligar os próximos envios a esta publicação.</p>
          <div class="q-gutter-y-sm">
            <q-input v-if="recebido.processoId" v-model.number="ano" type="number" label="Ano no PNCP *" outlined dense />
            <q-input v-model.number="numero" type="number" label="Número (sequencial) no PNCP *" outlined dense />
          </div>
          <p v-if="erro" role="alert" class="texto-alerta q-mt-sm q-mb-none">{{ erro }}</p>
        </q-card-section>
        <q-card-actions align="right">
          <q-btn outline color="primary" label="Cancelar" @click="recebido = null" />
          <q-btn unelevated color="primary" label="Gravar" :loading="conferir.isPending.value" @click="gravarConferencia(recebido, true)" />
        </q-card-actions>
      </q-card>
    </q-dialog>

    <q-dialog v-model="corrigindo">
      <q-card style="width: 460px">
        <q-card-section>
          <h3 class="subtitulo">Corrigir o registro do PNCP</h3>
          <p class="texto-secundario">
            Acerta só o que o GRP guarda, sem enviar nada. Copie do portal o número da publicação ou deixe em branco se ela não
            existe mais lá.
          </p>
          <div class="q-gutter-y-sm">
            <q-input v-if="processo" v-model.number="ano" type="number" label="Ano no PNCP" outlined dense />
            <q-input v-model.number="numero" type="number" label="Número (sequencial) no PNCP" outlined dense />
          </div>
          <p v-if="erro" role="alert" class="texto-alerta q-mt-sm q-mb-none">{{ erro }}</p>
        </q-card-section>
        <q-card-actions align="right">
          <q-btn v-close-popup outline color="primary" label="Cancelar" />
          <q-btn unelevated color="primary" label="Gravar" :loading="corrigir.isPending.value" @click="gravarCorrecao" />
        </q-card-actions>
      </q-card>
    </q-dialog>

    <div class="row q-gutter-sm">
      <q-btn outline color="primary" icon="sym_r_preview" label="Ver o que será enviado" @click="verPrevia = true; previa.refetch()" />
      <q-btn
        v-if="pode.editar.value"
        unelevated
        color="primary"
        icon="sym_r_cloud_upload"
        :label="publicado ? 'Enviar alterações ao PNCP' : 'Publicar no PNCP'"
        :disable="bloqueado || !!aConferir || (publicado && !pendente)"
        :loading="enviar.isPending.value"
        @click="confirmar"
      />
      <template v-if="geral">
        <q-btn
          v-if="publicado"
          flat
          color="negative"
          icon="sym_r_cloud_off"
          label="Excluir do PNCP"
          :disable="!!aConferir"
          :loading="excluir.isPending.value"
          @click="excluirPublicacao"
        />
        <q-btn flat color="primary" icon="sym_r_edit_note" label="Corrigir o registro do PNCP" @click="abrirCorrecao" />
      </template>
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
          :icon="e.aConferir ? 'sym_r_help' : e.sucesso ? 'sym_r_check_circle' : e.situacao === 'ENVIANDO' ? 'sym_r_schedule' : 'sym_r_error'"
          :header-class="e.sucesso || (e.situacao === 'ENVIANDO' && !e.aConferir) ? '' : 'text-negative'"
          :label="`${e.operacao} · ${textoEnvio(e)}`"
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
.conferir { padding: 0.75rem 1rem; border-radius: 8px; border: 2px solid var(--q-negative); }
.subtitulo { font-size: 1rem; font-weight: 600; margin: 0.5rem 0; color: var(--q-primary); }
.json {
  font-size: 0.75rem;
  max-height: 320px;
  overflow: auto;
  background: var(--grp-preenchimento);
  padding: 0.5rem;
  border-radius: 4px;
  white-space: pre-wrap;
  word-break: break-all;
}
</style>
