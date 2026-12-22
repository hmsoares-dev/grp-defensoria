<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, ref, watch } from 'vue'
import { ErroApi } from '../../api/cliente'
import { useImportarDemandas, urlModeloDemandas } from '../licitacoes/licitacoes'
import { baixarArquivo } from '../obras/obras'
import { opcoes, useUnidadesGestoras } from '../receita/arrecadacao'

/** Importação de demandas pela planilha modelo do Excel (uma linha por item). */
const aberto = defineModel<boolean>({ required: true })
const props = defineProps<{ ano: number | null }>()
const $q = useQuasar()
const unidades = useUnidadesGestoras()
const importar = useImportarDemandas()

const opcoesUg = computed(() => opcoes(unidades.data.value, (u) => u.nome))
const anos = computed(() => {
  const atual = new Date().getFullYear()
  return [atual, atual + 1, atual + 2]
})

const ug = ref<number | null>(null)
const ano = ref<number>(props.ano ?? new Date().getFullYear() + 1)
const arquivo = ref<File | null>(null)
const enviar = ref(false)
const erros = ref<string[]>([])
const erro = ref<string | null>(null)

watch(aberto, (v) => {
  if (v) {
    ano.value = props.ano ?? new Date().getFullYear() + 1
    arquivo.value = null
    erros.value = []
    erro.value = null
  }
})

async function baixarModelo() {
  try {
    await baixarArquivo(urlModeloDemandas(ano.value), 'modelo-demandas-pca.xlsx')
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível baixar a planilha modelo.'
  }
}

async function confirmar() {
  erro.value = null
  erros.value = []
  if (!ug.value || !arquivo.value) {
    erro.value = 'Escolha a Unidade Gestora e o arquivo.'
    return
  }
  try {
    const r = await importar.mutateAsync({ unidadeGestoraId: ug.value, ano: ano.value, enviar: enviar.value, arquivo: arquivo.value })
    if (r.erros.length) {
      erros.value = r.erros
      return
    }
    $q.notify({
      type: 'positive',
      message: `${r.criadas.length} DFD(s) importado(s): ${r.criadas.map((d) => d.numeroAno).join(', ')}${enviar.value ? ', já enviados para análise' : ', em rascunho'}.`,
    })
    aberto.value = false
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível importar.'
  }
}
</script>

<template>
  <q-dialog v-model="aberto">
    <q-card style="min-width: min(640px, 95vw)">
      <q-card-section><div class="text-h6">Importar DFDs de planilha do Excel</div></q-card-section>
      <q-card-section class="q-gutter-y-md">
        <p class="q-mb-none">
          Preencha a planilha modelo com uma linha por item. As linhas com o mesmo "Nº do DFD" viram um só DFD. Número completo, como 40/2026, é mantido.
          Se houver algum erro, nada é importado e a lista do que corrigir aparece aqui.
        </p>
        <q-btn outline no-caps color="primary" icon="sym_r_download" label="Baixar planilha modelo" @click="baixarModelo" />
        <div class="row q-col-gutter-sm">
          <q-select
            v-model="ug"
            class="col-12 col-md-8"
            :options="opcoesUg"
            label="Unidade Gestora *"
            emit-value
            map-options
            outlined
            dense
          />
          <q-select v-model="ano" class="col-12 col-md-4" :options="anos" label="Ano do PCA *" outlined dense />
        </div>
        <q-file v-model="arquivo" accept=".xlsx,.xls" label="Planilha preenchida (.xlsx) *" outlined dense clearable>
          <template #prepend><q-icon name="sym_r_upload_file" /></template>
        </q-file>
        <q-checkbox v-model="enviar" label="Enviar os DFDs para análise logo depois de importar" />
        <p v-if="erro" role="alert" class="texto-alerta q-mb-none">{{ erro }}</p>
        <div v-if="erros.length" role="alert" class="erros">
          <strong>Nada foi importado. Corrija a planilha e envie de novo:</strong>
          <ul>
            <li v-for="(e, i) in erros" :key="i">{{ e }}</li>
          </ul>
        </div>
      </q-card-section>
      <q-card-actions align="right">
        <q-btn v-close-popup outline color="primary" label="Cancelar" />
        <q-btn unelevated color="primary" icon="sym_r_upload" label="Importar" :loading="importar.isPending.value" @click="confirmar" />
      </q-card-actions>
    </q-card>
  </q-dialog>
</template>

<style scoped>
.erros {
  border-left: 4px solid var(--grp-alerta, #a1260d);
  padding: 0.5rem 0.75rem;
  color: var(--grp-alerta, #a1260d);
  max-height: 260px;
  overflow: auto;
}
.erros ul { margin: 0.25rem 0 0; padding-left: 1.2rem; }
</style>
