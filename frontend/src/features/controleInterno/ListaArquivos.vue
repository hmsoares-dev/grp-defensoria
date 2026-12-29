<script setup lang="ts">
import { useQuasar } from 'quasar'
import { ref } from 'vue'
import { ARQUIVOS_ACEITOS, DICA_ARQUIVOS, ERRO_TIPO_ARQUIVO } from '../../componentes/arquivos'
import { formatarData } from '../receita/formato'
import { useTamanhoMaximo } from '../tabelas/regras'
import { type Arquivo, type DonoArquivo, useGravar } from './controleInterno'

/** Arquivos de um processo, de um apontamento ou pedido, ou de um documento da prestação de contas. */
const props = defineProps<{ arquivos: Arquivo[]; dono: DonoArquivo; donoId: number; incluir: boolean; excluir: boolean }>()
const $q = useQuasar()
const limite = useTamanhoMaximo('controle_interno')
const { gravar, gravando } = useGravar()
const arquivo = ref<File | null>(null)
const titulo = ref('')
const erro = ref<string | null>(null)

async function anexar() {
  if (!arquivo.value) return void (erro.value = 'Escolha o arquivo.')
  erro.value = limite.erro(arquivo.value)
  if (erro.value) return
  const r = await gravar({ metodo: 'ARQUIVO', dono: props.dono, donoId: props.donoId, titulo: titulo.value ?? '', arquivo: arquivo.value })
  erro.value = r.erro
  if (r.erro) return
  arquivo.value = null
  titulo.value = ''
}
function confirmarExclusao(a: Arquivo) {
  $q.dialog({
    title: 'Excluir arquivo?',
    message: `${a.titulo}. O arquivo não pode ser recuperado.`,
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(async () => {
    const r = await gravar({ metodo: 'DELETE', caminho: `/arquivos/${a.id}` })
    if (r.erro) $q.notify({ message: r.erro, color: 'negative' })
  })
}
const tamanho = (b: number) => (b > 1_048_576 ? `${(b / 1_048_576).toFixed(1).replace('.', ',')} MB` : `${Math.ceil(b / 1024)} KB`)
</script>

<template>
  <div class="q-gutter-y-sm">
    <p v-if="!arquivos.length" class="texto-secundario q-mb-none">Nenhum arquivo.</p>
    <q-list v-else bordered separator class="rounded-borders">
      <q-item v-for="a in arquivos" :key="a.id">
        <q-item-section avatar><q-icon name="sym_r_description" color="primary" /></q-item-section>
        <q-item-section>
          <q-item-label><a :href="`/api/v1/controle-interno/arquivos/${a.id}`" target="_blank">{{ a.titulo }}</a></q-item-label>
          <q-item-label caption>{{ a.nomeArquivo }} · {{ tamanho(a.tamanho) }} · {{ a.criadoPor }} em {{ formatarData(a.criadoEm.slice(0, 10)) }}</q-item-label>
        </q-item-section>
        <q-item-section v-if="excluir" side>
          <q-btn flat dense round color="primary" icon="sym_r_delete" :aria-label="`Excluir ${a.titulo}`" @click="confirmarExclusao(a)" />
        </q-item-section>
      </q-item>
    </q-list>
    <div v-if="incluir" class="row q-col-gutter-sm items-start">
      <q-file v-model="arquivo" class="col-12 col-md-5" :label="`Arquivo${limite.ate.value}`" outlined dense :accept="ARQUIVOS_ACEITOS" :hint="DICA_ARQUIVOS" @rejected="erro = ERRO_TIPO_ARQUIVO">
        <template #prepend><q-icon name="sym_r_attach_file" /></template>
      </q-file>
      <q-input v-model="titulo" class="col-12 col-md-5" label="Título" maxlength="255" outlined dense />
      <div class="col-12 col-md-2">
        <q-btn outline no-caps color="primary" icon="sym_r_upload" label="Anexar" class="full-width" :loading="gravando" @click="anexar" />
      </div>
    </div>
    <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>
  </div>
</template>
