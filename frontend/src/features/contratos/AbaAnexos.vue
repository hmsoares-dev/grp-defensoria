<script setup lang="ts">
import { ARQUIVOS_ACEITOS, DICA_ARQUIVOS, ERRO_TIPO_ARQUIVO } from '../../componentes/arquivos'
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { computed, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { formatarData } from '../receita/formato'
import { moduloDaBase, useAcesso } from '../inicio/usuario'
import { useTamanhoMaximo } from '../tabelas/regras'
import {
  type Anexo,
  formatarTamanho,
  opcoesApoio,
  useAlterarTituloAnexo,
  useAnexos,
  useDesativarAnexo,
  useIncluirAnexo,
  useItensApoio,
} from './contratos'

/** Anexos de um contrato (contratoId) ou de outro dono, pelo caminho na API (base). */
const props = defineProps<{ contratoId?: number; base?: string }>()
const $q = useQuasar()

const base = computed(() => props.base ?? `/contratos/${props.contratoId}`)
const lista = useAnexos(base)
const tipos = useItensApoio('TIPO_ANEXO')
const incluir = useIncluirAnexo(base)
const desativar = useDesativarAnexo(base)
const alterarTitulo = useAlterarTituloAnexo(base)
const { editar: podeEditar, completo: podeDesativar } = useAcesso(() => moduloDaBase(base.value))
const tamanho = useTamanhoMaximo(() => moduloDaBase(base.value))
const mostrarInativos = ref(false)
const visiveis = computed(() => (lista.data.value ?? []).filter((a) => mostrarInativos.value || a.ativo))

const titulo = ref('')
const tipoAnexoId = ref<number | null>(null)
const arquivo = ref<File | null>(null)
const erros = ref<Record<string, string>>({})
const erroGeral = ref<string | null>(null)

async function enviar() {
  const e: Record<string, string> = {}
  if (!titulo.value.trim()) e.titulo = 'Informe o título'
  if (!tipoAnexoId.value) e.tipo = 'Informe o tipo'
  if (!arquivo.value) e.arquivo = 'Escolha o arquivo'
  else {
    const grande = tamanho.erro(arquivo.value)
    if (grande) e.arquivo = grande
  }
  erros.value = e
  erroGeral.value = null
  if (Object.keys(e).length) return
  try {
    await incluir.mutateAsync({ titulo: titulo.value.trim(), tipoAnexoId: tipoAnexoId.value!, arquivo: arquivo.value! })
    titulo.value = ''
    tipoAnexoId.value = null
    arquivo.value = null
  } catch (err) {
    erroGeral.value = err instanceof ErroApi ? err.message : 'Não foi possível enviar. Tente novamente.'
  }
}

const editando = ref<Anexo | null>(null)
const novoTitulo = ref('')
const erroTitulo = ref<string | null>(null)

function abrirEdicao(a: Anexo) {
  editando.value = a
  novoTitulo.value = a.titulo
  erroTitulo.value = null
}

async function salvarTitulo() {
  const t = novoTitulo.value.trim()
  if (!t) {
    erroTitulo.value = 'Informe o título'
    return
  }
  try {
    await alterarTitulo.mutateAsync({ id: editando.value!.id, versao: editando.value!.versao, titulo: t })
    editando.value = null
  } catch (err) {
    erroTitulo.value = err instanceof ErroApi ? err.message : 'Não foi possível salvar. Tente novamente.'
  }
}

function confirmarDesativacao(a: Anexo) {
  $q.dialog({
    title: 'Desativar anexo?',
    message: `“${a.titulo}” sai da lista, mas continua guardado no sistema com o registro de quem desativou.`,
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Desativar', unelevated: true, color: 'negative' },
  }).onOk(() => desativar.mutate(a.id))
}

const colunas = colunasOrdenaveis([
  { name: 'titulo', label: 'Título', field: 'titulo', align: 'left' as const },
  { name: 'tipo', label: 'Tipo', field: (a: Anexo) => a.tipoAnexo.descricao, align: 'left' as const },
  { name: 'arquivo', label: 'Arquivo', field: 'nomeArquivo', align: 'left' as const },
  { name: 'incluido', label: 'Incluído por/data', field: 'criadoEm', align: 'left' as const },
  { name: 'acoes', label: 'Ações', field: 'id', align: 'right' as const, headerClasses: 'sr-only' },
])
</script>

<template>
  <div class="q-gutter-y-md">
    <q-form class="envio bg-creme" novalidate @submit.prevent="enviar">
      <h2 class="titulo-dialogo q-mb-md">Incluir anexo</h2>
      <div class="row q-col-gutter-md items-start">
        <q-input
          v-model="titulo"
          class="col-12 col-md-4"
          label="Título *"
          outlined
          dense
          maxlength="200"
          :error="!!erros.titulo"
          :error-message="erros.titulo"
        />
        <q-select
          v-model="tipoAnexoId"
          class="col-12 col-md-3"
          :options="opcoesApoio(tipos.data.value, [tipoAnexoId])"
          label="Tipo *"
          emit-value
          map-options
          outlined
          dense
          :error="!!erros.tipo"
          :error-message="erros.tipo"
        />
        <q-file
          v-model="arquivo"
          class="col-12 col-md-3"
          :label="`Arquivo *${tamanho.ate.value}`"
          outlined
          dense
          clearable
          :accept="ARQUIVOS_ACEITOS"
          :hint="DICA_ARQUIVOS"
          :error="!!erros.arquivo"
          :error-message="erros.arquivo"
          @rejected="erros.arquivo = ERRO_TIPO_ARQUIVO"
        >
          <template #prepend><q-icon name="sym_r_upload_file" class="icone-interface" /></template>
        </q-file>
        <div class="col-12 col-md-2">
          <q-btn type="submit" unelevated color="primary" icon="sym_r_upload" label="Enviar" :loading="incluir.isPending.value" />
        </div>
      </div>
      <p v-if="erroGeral" role="alert" class="aviso aviso--alerta q-mt-sm"><q-icon name="sym_r_error" />{{ erroGeral }}</p>
    </q-form>

    <div class="row justify-end">
      <q-toggle v-model="mostrarInativos" label="Mostrar anexos desativados" />
    </div>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="visiveis.length === 0" class="texto-secundario">Nenhum anexo.</p>
    <q-table
      v-else
      class="tabela-grp"
      flat
      bordered
      dense
      :rows="visiveis"
      :columns="colunas"
      row-key="id"
      hide-bottom
      :pagination="{ rowsPerPage: 0 }"
    >
      <template #body="{ row: a }: { row: Anexo }">
        <q-tr :class="{ 'linha-estornada': !a.ativo }">
          <q-td>
            {{ a.titulo }}
            <div v-if="!a.ativo" class="texto-secundario">
              Desativado por {{ a.desativadoPor }} em {{ formatarData(a.desativadoEm!.slice(0, 10)) }}
            </div>
          </q-td>
          <q-td>{{ a.tipoAnexo.descricao }}</q-td>
          <q-td>{{ a.nomeArquivo }} <span class="texto-secundario">({{ formatarTamanho(a.tamanho) }})</span></q-td>
          <q-td class="texto-secundario">{{ a.criadoPor }} · {{ formatarData(a.criadoEm.slice(0, 10)) }}</q-td>
          <q-td class="text-right">
            <q-btn
              flat
              dense
              no-caps
              color="primary"
              icon="sym_r_download"
              label="Baixar"
              :href="`/api/v1/anexos/${a.id}/arquivo`"
              target="_blank"
            />
            <q-btn
              v-if="a.ativo && podeEditar"
              flat
              dense
              no-caps
              color="primary"
              icon="sym_r_edit"
              label="Editar título"
              @click="abrirEdicao(a)"
            />
            <q-btn
              v-if="a.ativo && podeDesativar"
              flat
              dense
              no-caps
              color="primary"
              icon="sym_r_block"
              label="Desativar"
              @click="confirmarDesativacao(a)"
            />
          </q-td>
        </q-tr>
      </template>
    </q-table>

    <q-dialog :model-value="!!editando" @update:model-value="(v: boolean) => { if (!v) editando = null }">
      <q-card class="dialogo" style="width: min(560px, 92vw)" role="dialog" aria-labelledby="titulo-editar-anexo">
        <q-form novalidate @submit.prevent="salvarTitulo">
          <q-card-section>
            <h2 id="titulo-editar-anexo" class="titulo-dialogo">Editar título do anexo</h2>
            <p class="texto-secundario q-mb-none">Arquivo: {{ editando?.nomeArquivo }}</p>
          </q-card-section>
          <q-card-section>
            <q-input
              v-model="novoTitulo"
              label="Título *"
              outlined
              dense
              autofocus
              maxlength="200"
              :error="!!erroTitulo"
              :error-message="erroTitulo ?? undefined"
            />
          </q-card-section>
          <q-card-actions align="right" class="q-px-md q-pb-md">
            <q-btn outline color="primary" label="Cancelar" @click="editando = null" />
            <q-btn type="submit" unelevated color="primary" label="Salvar" :loading="alterarTitulo.isPending.value" />
          </q-card-actions>
        </q-form>
      </q-card>
    </q-dialog>
  </div>
</template>

<style scoped>
.envio {
  padding: 1rem;
  border-radius: 8px;
  border: 1px solid var(--grp-interface);
}
</style>
