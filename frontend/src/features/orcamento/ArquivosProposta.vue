<script setup lang="ts">
import { ARQUIVOS_ACEITOS, DICA_ARQUIVOS, ERRO_TIPO_ARQUIVO } from '../../componentes/arquivos'
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { computed, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { useAcesso } from '../inicio/usuario'
import { formatarTamanho } from '../contratos/contratos'
import { useTamanhoMaximo } from '../tabelas/regras'
import {
  type ArquivoLoa,
  type EtapaArquivo,
  urlArquivoProposta,
  useArquivosProposta,
  useExcluirArquivoProposta,
  useGuardarArquivoProposta,
} from './importacao'

/** Arquivos guardados com a POS ou a PLOA do exercício (PDF, planilha, ofícios). */
const props = defineProps<{ exercicio: number; etapa: EtapaArquivo }>()
const sigla = computed(() => props.etapa.toUpperCase())
const $q = useQuasar()

const lista = useArquivosProposta(() => props.exercicio, () => props.etapa)
const guardar = useGuardarArquivoProposta()
const excluir = useExcluirArquivoProposta()
const { editar: podeAlterar, completo: podeExcluir } = useAcesso('orcamento')

const tamanho = useTamanhoMaximo('orcamento')
const titulo = ref('')
const arquivo = ref<File | null>(null)
const erros = ref<Record<string, string>>({})
const erroGeral = ref<string | null>(null)
const aviso = ref<string | null>(null)

async function enviar() {
  const e: Record<string, string> = {}
  if (!titulo.value.trim()) e.titulo = 'Informe o título'
  if (!arquivo.value) e.arquivo = 'Escolha o arquivo'
  else {
    const grande = tamanho.erro(arquivo.value)
    if (grande) e.arquivo = grande
  }
  erros.value = e
  erroGeral.value = null
  aviso.value = null
  if (Object.keys(e).length) return
  try {
    const salvo = await guardar.mutateAsync({ exercicio: props.exercicio, etapa: props.etapa, titulo: titulo.value.trim(), arquivo: arquivo.value! })
    aviso.value = `“${salvo.titulo}” guardado.`
    titulo.value = ''
    arquivo.value = null
  } catch (err) {
    erroGeral.value = err instanceof ErroApi ? err.message : 'Não foi possível enviar. Tente novamente.'
  }
}

function confirmarExclusao(a: ArquivoLoa) {
  $q.dialog({
    title: 'Excluir arquivo?',
    message: `“${a.titulo}” (${a.nomeArquivo}) será apagado do sistema.`,
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(async () => {
    try {
      await excluir.mutateAsync(a.id)
      aviso.value = 'Arquivo excluído.'
    } catch (err) {
      erroGeral.value = err instanceof ErroApi ? err.message : 'Não foi possível excluir.'
    }
  })
}

function quando(iso: string) {
  return new Date(iso).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' })
}

function selecionou(f: File | null) {
  if (f && !titulo.value.trim()) titulo.value = f.name.replace(/\.[^.]+$/, '')
}

const colunas = colunasOrdenaveis([
  { name: 'titulo', label: 'Título', field: 'titulo', align: 'left' as const },
  { name: 'arquivo', label: 'Arquivo', field: 'nomeArquivo', align: 'left' as const },
  { name: 'enviado', label: 'Enviado por', field: 'criadoEm', align: 'left' as const },
  { name: 'acoes', label: 'Ações', field: 'id', align: 'right' as const, headerClasses: 'sr-only' },
])
</script>

<template>
  <div class="q-gutter-y-md">
    <q-form v-if="podeAlterar" class="envio bg-creme q-pa-md" novalidate @submit.prevent="enviar">
      <h2 class="titulo-dialogo q-mb-sm">Guardar arquivo da {{ sigla }}</h2>
      <p class="texto-secundario q-mb-md">
        Guarde aqui o PDF, a planilha e outros documentos da {{ sigla }} {{ exercicio }}. O arquivo fica no sistema para
        consulta e download.
      </p>
      <div class="row q-col-gutter-md items-start">
        <q-file
          v-model="arquivo"
          class="col-12 col-md-5"
          :label="`Arquivo *${tamanho.ate.value}`"
          outlined
          dense
          clearable
          bg-color="white"
          :accept="ARQUIVOS_ACEITOS"
          :hint="DICA_ARQUIVOS"
          :error="!!erros.arquivo"
          :error-message="erros.arquivo"
          @rejected="erros.arquivo = ERRO_TIPO_ARQUIVO"
          @update:model-value="selecionou"
        >
          <template #prepend><q-icon name="sym_r_upload_file" class="icone-interface" /></template>
        </q-file>
        <q-input
          v-model="titulo"
          class="col-12 col-md-5"
          label="Título *"
          :placeholder="`Ex.: ${sigla} ${exercicio} enviada à Secretaria da Fazenda`"
          outlined
          dense
          bg-color="white"
          maxlength="200"
          :error="!!erros.titulo"
          :error-message="erros.titulo"
        />
        <div class="col-12 col-md-2">
          <q-btn type="submit" unelevated color="primary" icon="sym_r_upload" label="Guardar" :loading="guardar.isPending.value" />
        </div>
      </div>
      <p v-if="erroGeral" role="alert" class="aviso aviso--alerta q-mt-sm"><q-icon name="sym_r_error" />{{ erroGeral }}</p>
    </q-form>

    <p v-if="aviso" role="status" class="aviso"><q-icon name="sym_r_check_circle" class="icone-interface" />{{ aviso }}</p>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="(lista.data.value ?? []).length === 0" class="vazio">Nenhum arquivo guardado para a {{ sigla }} {{ exercicio }}.</p>
    <q-table
      v-else
      class="tabela-grp"
      flat
      bordered
      dense
      :rows="lista.data.value ?? []"
      :columns="colunas"
      row-key="id"
      hide-bottom
      :pagination="{ rowsPerPage: 0 }"
    >
      <template #body="{ row: a }: { row: ArquivoLoa }">
        <q-tr>
          <q-td class="text-weight-medium">{{ a.titulo }}</q-td>
          <q-td>{{ a.nomeArquivo }} <span class="texto-secundario">({{ formatarTamanho(a.tamanho) }})</span></q-td>
          <q-td>{{ a.criadoPor }} <span class="texto-secundario">em {{ quando(a.criadoEm) }}</span></q-td>
          <q-td class="text-right">
            <q-btn
              flat
              dense
              no-caps
              color="primary"
              icon="sym_r_download"
              label="Abrir"
              :href="urlArquivoProposta(a.id)"
              target="_blank"
              :aria-label="`Abrir ${a.titulo}`"
            />
            <q-btn
              v-if="podeExcluir"
              flat
              dense
              round
              color="primary"
              icon="sym_r_delete"
              :aria-label="`Excluir ${a.titulo}`"
              @click="confirmarExclusao(a)"
            >
              <q-tooltip>Excluir</q-tooltip>
            </q-btn>
          </q-td>
        </q-tr>
      </template>
    </q-table>
  </div>
</template>

<style scoped>
.envio { border: 1px solid var(--grp-borda); border-radius: 8px; }
.vazio {
  border: 1px dashed var(--grp-interface);
  border-radius: 8px;
  padding: 2rem;
  text-align: center;
  color: var(--grp-texto-secundario);
}
</style>
