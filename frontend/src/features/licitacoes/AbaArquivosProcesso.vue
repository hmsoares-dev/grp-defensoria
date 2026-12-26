<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { ARQUIVOS_ACEITOS, DICA_ARQUIVOS, ERRO_TIPO_ARQUIVO } from '../../componentes/arquivos'
import { useAcesso, useAdministradorGeral } from '../inicio/usuario'
import { formatarData } from '../receita/formato'
import { useTamanhoMaximo } from '../tabelas/regras'
import { opcoesPncp, type Processo, useAcaoProcesso, useArquivos, useDominios, useEnviarArquivo, useExcluirDoPncp } from './licitacoes'

/** Edital, aviso, atas, termo de homologação etc. Os do tipo do PNCP vão junto na publicação. */
const props = defineProps<{ processo: Processo }>()
const $q = useQuasar()
const id = computed(() => props.processo.resumo.id)
const lista = useArquivos(id)
const dominios = useDominios()
const enviar = useEnviarArquivo(id)
const acao = useAcaoProcesso(id)
const excluirDoPncp = useExcluirDoPncp(() => `/licitacoes/processos/${id.value}`)
const pode = useAcesso('licitacoes')
const geral = useAdministradorGeral()
const limite = useTamanhoMaximo('licitacoes')

const arquivo = ref<File | null>(null)
const titulo = ref('')
const tipo = ref<number | null>(props.processo.resumo.forma === 'LICITACAO' ? 2 : 1)
const erro = ref<string | null>(null)

async function incluir() {
  erro.value = null
  if (!arquivo.value || !tipo.value) {
    erro.value = 'Escolha o arquivo e o tipo de documento.'
    return
  }
  erro.value = limite.erro(arquivo.value)
  if (erro.value) return
  try {
    await enviar.mutateAsync({ titulo: titulo.value || arquivo.value.name, tipoDocumento: tipo.value, arquivo: arquivo.value })
    arquivo.value = null
    titulo.value = ''
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível enviar o arquivo.'
  }
}

function excluir(arquivoId: number, nome: string) {
  $q.dialog({
    title: 'Excluir arquivo?',
    message: `${nome}. Arquivos já publicados no PNCP não podem ser apagados por aqui.`,
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(async () => {
    try {
      await acao.mutateAsync({ metodo: 'DELETE', caminho: `/arquivos/${arquivoId}` })
    } catch (e) {
      $q.notify({ type: 'negative', message: e instanceof ErroApi ? e.message : 'Não foi possível excluir.' })
    }
  })
}

/** Documento publicado: sai do portal e do GRP. A justificativa é pedida pela liberação. */
async function excluirPublicado(arquivoId: number) {
  try {
    const r = await excluirDoPncp.mutateAsync(`/pncp/arquivos/${arquivoId}/exclusao`)
    $q.notify({ type: r.sucesso ? 'positive' : 'negative', message: r.mensagem })
  } catch (e) {
    $q.notify({ type: 'negative', message: e instanceof ErroApi ? e.message : 'Não foi possível excluir.' })
  }
}

function tamanho(bytes: number) {
  return bytes > 1_048_576 ? `${(bytes / 1_048_576).toFixed(1)} MB` : `${Math.ceil(bytes / 1024)} KB`
}
</script>

<template>
  <div class="q-gutter-y-md">
    <div v-if="pode.editar.value" class="envio bg-creme">
      <div class="row q-col-gutter-sm items-start">
        <q-file v-model="arquivo" class="col-12 col-md-4" :label="`Arquivo${limite.ate.value}`" outlined dense :accept="ARQUIVOS_ACEITOS" :hint="DICA_ARQUIVOS" @rejected="erro = ERRO_TIPO_ARQUIVO">
          <template #prepend><q-icon name="sym_r_attach_file" /></template>
        </q-file>
        <q-select
          v-model="tipo"
          class="col-12 col-md-3"
          :options="opcoesPncp(dominios.data.value, 'TIPO_DOCUMENTO', tipo)"
          label="Tipo de documento (PNCP)"
          emit-value
          map-options
          outlined
          dense
        />
        <q-input v-model="titulo" class="col-12 col-md-3" label="Título" outlined dense />
        <div class="col-12 col-md-2">
          <q-btn unelevated color="primary" icon="sym_r_upload" label="Anexar" class="full-width" :loading="enviar.isPending.value" @click="incluir" />
        </div>
      </div>
      <p v-if="erro" role="alert" class="texto-alerta q-mb-none q-mt-sm">{{ erro }}</p>
    </div>

    <p v-if="lista.data.value?.length === 0" class="texto-secundario">Nenhum arquivo. Para publicar uma licitação no PNCP é preciso o edital.</p>
    <q-list v-else bordered separator class="rounded-borders">
      <q-item v-for="a in lista.data.value" :key="a.id">
        <q-item-section avatar><q-icon name="sym_r_description" color="primary" /></q-item-section>
        <q-item-section>
          <q-item-label>
            <a :href="`/api/v1/licitacoes/processos/${processo.resumo.id}/arquivos/${a.id}`" target="_blank">{{ a.titulo }}</a>
          </q-item-label>
          <q-item-label caption>
            {{ a.tipo }} · {{ a.nomeArquivo }} · {{ tamanho(a.tamanho) }} · {{ a.criadoPor }} em {{ formatarData(a.criadoEm.slice(0, 10)) }}
          </q-item-label>
        </q-item-section>
        <q-item-section side>
          <q-badge v-if="a.pncpSequencial" color="primary" :label="`no PNCP (nº ${a.pncpSequencial})`" />
          <q-btn
            v-if="a.pncpSequencial && geral"
            flat
            dense
            no-caps
            size="sm"
            color="negative"
            icon="sym_r_delete"
            label="Excluir do PNCP"
            :loading="excluirDoPncp.isPending.value"
            @click="excluirPublicado(a.id)"
          />
          <q-btn
            v-if="!a.pncpSequencial && pode.editar.value"
            flat
            dense
            round
            color="primary"
            icon="sym_r_delete"
            :aria-label="`Excluir ${a.titulo}`"
            @click="excluir(a.id, a.titulo)"
          />
        </q-item-section>
      </q-item>
    </q-list>
  </div>
</template>

<style scoped>
.envio { padding: 1rem; border-radius: 8px; border: 1px solid var(--grp-interface); }
</style>
