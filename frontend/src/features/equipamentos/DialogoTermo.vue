<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, ref, watch } from 'vue'
import { ErroApi } from '../../api/cliente'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { useAcesso } from '../inicio/usuario'
import { baixarArquivo } from '../obras/obras'
import { type DetalheAparelho, type EstadoTermo, formatarMomento, semAcento, TERMOS, type TipoTermo, useDestinatarios, useGravar } from './equipamentos'

/** O termo: lê, envia para a pessoa assinar no GRP, copia para o SEI ou baixa em Word. */
const props = defineProps<{
  entregaId: number
  termo: TipoTermo
  texto: string
  sei: string | null
  estado: EstadoTermo
  /** Nome de quem deve assinar, para já vir escolhido. */
  assina: string | null
}>()
const emit = defineEmits<{ fechar: [] }>()
const $q = useQuasar()
const podeEditar = useAcesso('equipamentos').editar
const { gravar, gravando } = useGravar()

const estado = ref(props.estado)
watch(() => props.estado, (e) => (estado.value = e))
const envio = computed(() => estado.value.envio)
const erro = ref<string | null>(null)
const baixando = ref(false)

const situacao = computed(() => {
  const e = envio.value
  switch (estado.value.situacao) {
    case 'SEI': return `Assinado no SEI ${props.sei}. Este é o texto guardado, que não muda mais.`
    case 'ASSINADO': return 'Assinado no GRP. O texto não muda mais.'
    case 'FALTA_SEI': return e ? 'Assinado no GRP. Agora falta guardar no SEI e informar o número na entrega.' : 'Este termo é assinado no SEI. Copie o texto para um documento de lá e depois informe o número na entrega.'
    case 'AGUARDANDO': return `Enviado para ${e!.nome} (${e!.login}) em ${formatarMomento(e!.enviadoEm)}. Aguardando a assinatura.`
    case 'RECUSADO': return `${e!.nome} recusou em ${formatarMomento(e!.respondidoEm!)}. Corrija o que for preciso e envie de novo.`
    default: return 'Confira o texto e envie para a pessoa assinar no GRP.'
  }
})

// ---------- Envio ----------
const enviando = ref(false)
const foraDaLista = ref(false)
const login = ref<string | null>(null)
const pessoas = useDestinatarios()
const opcoes = computed(() => (pessoas.data.value ?? []).map((p) => ({ value: p.login, label: `${p.nome} (${p.login})` })))
function abrirEnvio() {
  const nome = semAcento(props.assina ?? '').trim()
  login.value = (pessoas.data.value ?? []).find((p) => semAcento(p.nome).trim() === nome)?.login ?? null
  foraDaLista.value = !opcoes.value.length
  erro.value = null
  enviando.value = true
}
async function gravarTermo(acao: 'envio' | 'cancelamento', dados: unknown): Promise<boolean> {
  const r = await gravar({ metodo: 'POST', caminho: `/entregas/${props.entregaId}/termos/${props.termo}/${acao}`, dados })
  erro.value = r.erro
  if (r.erro) return false
  const entrega = (r.resposta as DetalheAparelho).entregas.find((e) => e.id === props.entregaId)!
  estado.value = props.termo === 'RECEBIMENTO' ? entrega.termoRecebimentoEstado : entrega.termoDevolucaoEstado!
  return true
}
async function enviar() {
  if (!login.value?.trim()) return void (erro.value = foraDaLista.value ? 'Informe o usuário de rede.' : 'Escolha quem vai assinar.')
  if (!(await gravarTermo('envio', { login: login.value }))) return
  enviando.value = false
  $q.notify({ message: `Termo enviado para ${envio.value?.nome}. A pessoa vai encontrar em “Meus termos”, no alto do GRP.`, color: 'primary', icon: 'sym_r_send', timeout: 5000 })
}
function cancelarEnvio() {
  $q.dialog({
    title: 'Cancelar o envio?',
    message: `${envio.value?.nome} deixa de ver o termo. Diga o motivo:`,
    prompt: { model: '', type: 'text', isValid: (v: string) => !!v.trim() && v.length <= 500 },
    cancel: { label: 'Voltar', outline: true, color: 'primary' },
    ok: { label: 'Cancelar o envio', unelevated: true, color: 'negative' },
  }).onOk((motivo: string) => void gravarTermo('cancelamento', { motivo }))
}

// ---------- Cópia ----------
async function copiar() {
  try {
    await navigator.clipboard.writeText(props.texto)
    $q.notify({ message: 'Texto copiado. Agora cole no documento do SEI.', color: 'primary', icon: 'sym_r_check_circle', timeout: 3000 })
  } catch {
    erro.value = 'O navegador não deixou copiar. Selecione o texto e use Ctrl+C.'
  }
}
async function baixar() {
  erro.value = null
  baixando.value = true
  try {
    await baixarArquivo(`/equipamentos/entregas/${props.entregaId}/termos/${props.termo}/word`, 'termo.docx')
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível baixar o termo.'
  } finally {
    baixando.value = false
  }
}
</script>

<template>
  <q-card class="dialogo" role="dialog" aria-labelledby="titulo-termo">
    <q-card-section>
      <h2 id="titulo-termo" class="titulo-dialogo">{{ TERMOS[termo] }}</h2>
      <p class="texto-secundario q-mb-none">{{ situacao }}</p>
      <p v-if="estado.situacao === 'RECUSADO'" class="aviso q-mt-sm q-mb-none"><q-icon name="sym_r_comment" />Motivo: {{ envio?.motivo }}</p>
    </q-card-section>
    <q-card-section class="q-pt-none corpo">
      <div class="folha" tabindex="0" role="document" aria-label="Texto do termo">{{ texto }}<div v-if="envio?.assinatura" class="assinatura">{{ envio.assinatura }}</div></div>
    </q-card-section>
    <q-card-section v-if="enviando" class="envio bg-creme">
      <SelectPesquisavel v-if="!foraDaLista" v-model="login" :opcoes="opcoes" rotulo="Quem vai assinar *" vazio="Ninguém com esse nome" />
      <q-input v-else v-model="login" label="Usuário de rede de quem vai assinar *" maxlength="100" hint="O mesmo que a pessoa usa para entrar no computador, como ana.lima" outlined dense />
      <q-checkbox v-if="opcoes.length" v-model="foraDaLista" dense class="q-mt-sm" label="A pessoa não está na lista de usuários do GRP" @update:model-value="login = null" />
    </q-card-section>
    <q-card-section v-if="erro" class="q-py-sm"><p role="alert" class="aviso aviso--alerta q-mb-none"><q-icon name="sym_r_error" />{{ erro }}</p></q-card-section>
    <q-card-actions v-if="enviando" align="right">
      <q-btn outline color="primary" no-caps label="Voltar" @click="enviando = false" />
      <q-btn unelevated color="primary" no-caps icon="sym_r_send" label="Enviar" :loading="gravando" @click="enviar" />
    </q-card-actions>
    <q-card-actions v-else align="right">
      <q-btn flat color="primary" no-caps label="Fechar" @click="emit('fechar')" />
      <q-btn flat color="primary" no-caps icon="sym_r_content_copy" label="Copiar texto" @click="copiar" />
      <q-btn outline color="primary" no-caps icon="sym_r_download" label="Baixar em Word" :loading="baixando" @click="baixar" />
      <template v-if="podeEditar">
        <q-btn v-if="estado.situacao === 'AGUARDANDO'" outline color="negative" no-caps label="Cancelar o envio" :loading="gravando" @click="cancelarEnvio" />
        <q-btn v-if="estado.podeEnviar" unelevated color="primary" no-caps icon="sym_r_send" label="Enviar para assinatura" :disable="pessoas.isPending.value" @click="abrirEnvio" />
      </template>
    </q-card-actions>
  </q-card>
</template>

<style scoped>
.dialogo { width: 760px; max-width: 95vw; }
.corpo { max-height: 58vh; overflow-y: auto; }
.folha { white-space: pre-line; border: 1px solid var(--grp-borda); border-radius: 8px; padding: 20px; }
.assinatura { margin-top: 20px; padding-top: 12px; border-top: 1px solid var(--grp-borda); font-weight: 600; }
</style>
