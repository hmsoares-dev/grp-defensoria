<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { baixarArquivo } from '../obras/obras'
import { formatarMomento, TERMOS } from './equipamentos'
import { type MeuTermo, useMeusTermos, useResponderTermo } from './meusTermos'

/** Termos que a pessoa recebeu: lê, assina ou recusa. */
const $q = useQuasar()
const consulta = useMeusTermos()
const { responder, respondendo } = useResponderTermo()
const semLogin = computed(() => consulta.data.value?.semLogin === true)
const termos = computed(() => consulta.data.value?.termos ?? [])
const esperando = computed(() => termos.value.filter((t) => t.situacao === 'AGUARDANDO'))
const respondidos = computed(() => termos.value.filter((t) => t.situacao !== 'AGUARDANDO'))

const tela = reactive<{ aberta: boolean; id: number | null }>({ aberta: false, id: null })
const termo = computed(() => termos.value.find((t) => t.id === tela.id))
const concordo = ref(false)
const recusando = ref(false)
const motivo = ref('')
const erro = ref<string | null>(null)
function abrir(t: MeuTermo) {
  Object.assign(tela, { aberta: true, id: t.id })
  concordo.value = false
  recusando.value = false
  motivo.value = ''
  erro.value = null
}
async function assinar() {
  if (!concordo.value) return void (erro.value = 'Para assinar, marque que leu e concorda com o termo.')
  erro.value = await responder(tela.id!, 'assinatura', { concordo: true })
  if (!erro.value) $q.notify({ message: 'Termo assinado.', color: 'primary', icon: 'sym_r_check_circle', timeout: 3000 })
}
async function recusar() {
  if (!motivo.value.trim()) return void (erro.value = 'Explique por que não vai assinar.')
  erro.value = await responder(tela.id!, 'recusa', { motivo: motivo.value })
  if (erro.value) return
  tela.aberta = false
  $q.notify({ message: 'Recusa registrada. A área que cuida dos equipamentos vai ver o motivo.', color: 'primary', icon: 'sym_r_check_circle', timeout: 4000 })
}
async function baixar() {
  try {
    await baixarArquivo(`/meus-termos/${tela.id}/word`, 'termo.docx')
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível baixar o termo.'
  }
}
</script>

<template>
  <section class="q-gutter-y-md">
    <header>
      <p class="sobretitulo">Gestão de Recursos Públicos</p>
      <h1 class="titulo-pagina">Meus termos</h1>
      <p class="texto-secundario q-mb-none">Termos de recebimento e de devolução de equipamentos enviados para você assinar.</p>
    </header>
    <p v-if="consulta.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="consulta.isError.value" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />Não foi possível carregar os seus termos.</p>
    <template v-else>
      <p v-if="semLogin" class="aviso" role="note">
        <q-icon name="sym_r_info" />Este GRP está sem login com senha. Por isso aparecem os termos de todas as pessoas, e a assinatura fica registrada, mas não comprova quem assinou.
      </p>
      <section>
        <h2 class="titulo-secao">Para assinar ({{ esperando.length }})</h2>
        <p v-if="!esperando.length" class="vazio">Nenhum termo esperando a sua assinatura.</p>
        <q-card v-for="t in esperando" :key="t.id" flat bordered class="q-mb-sm">
          <q-card-section class="linha">
            <div>
              <strong>{{ TERMOS[t.termo] }}</strong>: {{ t.equipamento }}
              <div class="texto-secundario">Enviado por {{ t.enviadoPor }} em {{ formatarMomento(t.enviadoEm) }}<template v-if="semLogin"> para {{ t.nome }} ({{ t.login }})</template></div>
            </div>
            <q-btn unelevated no-caps color="primary" icon="sym_r_signature" label="Ler e assinar" :aria-label="`Ler e assinar: ${t.equipamento}`" @click="abrir(t)" />
          </q-card-section>
        </q-card>
      </section>
      <section v-if="respondidos.length">
        <h2 class="titulo-secao">Já respondidos ({{ respondidos.length }})</h2>
        <q-card v-for="t in respondidos" :key="t.id" flat bordered class="q-mb-sm">
          <q-card-section class="linha">
            <div>
              <strong>{{ TERMOS[t.termo] }}</strong>: {{ t.equipamento }}
              <div class="texto-secundario">
                {{ t.situacao === 'ASSINADO' ? 'Assinado' : 'Recusado' }} em {{ formatarMomento(t.respondidoEm!) }}<template v-if="semLogin">, {{ t.nome }}</template><template v-if="t.motivo">. Motivo: {{ t.motivo }}</template>
              </div>
            </div>
            <q-btn outline no-caps color="primary" icon="sym_r_description" label="Ver o termo" :aria-label="`Ver o termo: ${t.equipamento}`" @click="abrir(t)" />
          </q-card-section>
        </q-card>
      </section>
    </template>

    <q-dialog v-model="tela.aberta">
      <q-card v-if="termo" class="dialogo" role="dialog" aria-labelledby="titulo-meu-termo">
        <q-card-section>
          <h2 id="titulo-meu-termo" class="titulo-dialogo">{{ TERMOS[termo.termo] }}</h2>
          <p class="texto-secundario q-mb-none">{{ termo.situacao === 'AGUARDANDO' ? `Quem assina: ${termo.nome} (${termo.login}). Leia até o fim antes de assinar.` : termo.nome }}</p>
        </q-card-section>
        <q-card-section class="q-pt-none corpo">
          <div class="folha" tabindex="0" role="document" aria-label="Texto do termo">{{ termo.texto }}<div v-if="termo.assinatura" class="assinatura">{{ termo.assinatura }}</div></div>
        </q-card-section>
        <q-card-section v-if="termo.situacao === 'AGUARDANDO'" class="q-pb-none">
          <q-input v-if="recusando" v-model="motivo" type="textarea" rows="2" label="Por que não vai assinar *" maxlength="500" outlined dense />
          <q-checkbox v-else v-model="concordo" dense label="Li o termo e concordo com ele." />
        </q-card-section>
        <q-card-section v-if="erro" class="q-pb-none"><p role="alert" class="aviso aviso--alerta q-mb-none"><q-icon name="sym_r_error" />{{ erro }}</p></q-card-section>
        <q-card-actions align="right" class="q-pa-md">
          <template v-if="recusando">
            <q-btn outline no-caps color="primary" label="Voltar" @click="recusando = false" />
            <q-btn unelevated no-caps color="negative" label="Recusar o termo" :loading="respondendo" @click="recusar" />
          </template>
          <template v-else>
            <q-btn flat no-caps color="primary" label="Fechar" @click="tela.aberta = false" />
            <q-btn outline no-caps color="primary" icon="sym_r_download" label="Baixar em Word" @click="baixar" />
            <template v-if="termo.situacao === 'AGUARDANDO'">
              <q-btn outline no-caps color="negative" label="Não concordo" @click="recusando = true" />
              <q-btn unelevated no-caps color="primary" icon="sym_r_signature" label="Assinar" :loading="respondendo" @click="assinar" />
            </template>
          </template>
        </q-card-actions>
      </q-card>
    </q-dialog>
  </section>
</template>

<style scoped>
.titulo-secao { font-size: 1.05rem; line-height: 1.5rem; font-weight: 600; margin: 8px 0; }
.linha { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 12px; }
.dialogo { width: 760px; max-width: 95vw; }
.corpo { max-height: 55vh; overflow-y: auto; }
.folha { white-space: pre-line; border: 1px solid var(--grp-borda); border-radius: 8px; padding: 20px; }
.assinatura { margin-top: 20px; padding-top: 12px; border-top: 1px solid var(--grp-borda); font-weight: 600; }
.vazio { border: 1px dashed var(--grp-interface); border-radius: 8px; padding: 1.5rem; text-align: center; color: var(--grp-texto-secundario); }
</style>
