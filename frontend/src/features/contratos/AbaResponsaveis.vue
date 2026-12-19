<script setup lang="ts">
import { useQuasar } from 'quasar'
import { reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { formatarData } from '../receita/formato'
import {
  type DadosResponsavel,
  opcoesApoio,
  PAPEIS,
  type Responsavel,
  useExcluirResponsavel,
  useItensApoio,
  useResponsaveis,
  useSalvarResponsavel,
} from './contratos'

const props = defineProps<{ contratoId: number }>()
const $q = useQuasar()

const lista = useResponsaveis(() => props.contratoId)
const centros = useItensApoio('CENTRO_CUSTO')
const salvar = useSalvarResponsavel(() => props.contratoId)
const excluir = useExcluirResponsavel(() => props.contratoId)

const aberto = ref(false)
const editandoId = ref<number | null>(null)
const form = reactive<DadosResponsavel>({
  papel: 'GESTOR',
  nome: '',
  identificacao: null,
  centroCustoId: null,
  dataPublicacao: null,
  dataFim: null,
})
const erros = ref<Record<string, string>>({})
const erroGeral = ref<string | null>(null)

function abrir(r: Responsavel | null) {
  editandoId.value = r?.id ?? null
  Object.assign(form, {
    papel: r?.papel ?? 'GESTOR',
    nome: r?.nome ?? '',
    identificacao: r?.identificacao ?? null,
    centroCustoId: r?.centroCusto?.id ?? null,
    dataPublicacao: r?.dataPublicacao ?? null,
    dataFim: r?.dataFim ?? null,
  })
  erros.value = {}
  erroGeral.value = null
  aberto.value = true
}

async function enviar() {
  const e: Record<string, string> = {}
  if (!form.nome.trim()) e.nome = 'Informe o nome'
  if (form.dataPublicacao && form.dataFim && form.dataFim < form.dataPublicacao) e.dataFim = 'Não pode ser anterior à publicação'
  erros.value = e
  if (Object.keys(e).length) return
  try {
    await salvar.mutateAsync({ id: editandoId.value, dados: { ...form, nome: form.nome.trim() } })
    aberto.value = false
  } catch (err) {
    erroGeral.value = err instanceof ErroApi ? err.message : 'Não foi possível salvar. Tente novamente.'
  }
}

function confirmarExclusao(r: Responsavel) {
  $q.dialog({
    title: `Retirar ${PAPEIS[r.papel].toLowerCase()}?`,
    message: `${r.nome} deixará de constar como ${PAPEIS[r.papel].toLowerCase()} deste contrato.`,
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Retirar', unelevated: true, color: 'negative' },
  }).onOk(() => excluir.mutate(r.id))
}

const colunas = [
  { name: 'papel', label: 'Tipo', field: 'papel', align: 'left' as const },
  { name: 'nome', label: 'Nome', field: 'nome', align: 'left' as const },
  { name: 'centro', label: 'Centro de custo', field: 'id', align: 'left' as const },
  { name: 'publicacao', label: 'Publicação no DOE/PNCP', field: 'dataPublicacao', align: 'left' as const },
  { name: 'fim', label: 'Data final', field: 'dataFim', align: 'left' as const },
  { name: 'alterado', label: 'Alterado por/data', field: 'alteradoEm', align: 'left' as const },
  { name: 'acoes', label: 'Ações', field: 'id', align: 'right' as const, headerClasses: 'sr-only' },
]
</script>

<template>
  <div class="q-gutter-y-md">
    <div class="row justify-between items-center">
      <p class="texto-secundario q-mb-none">Servidores designados como gestor ou fiscal deste contrato.</p>
      <q-btn unelevated color="primary" icon="sym_r_add" label="Incluir gestor/fiscal" @click="abrir(null)" />
    </div>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="lista.data.value?.length === 0" class="texto-secundario">Nenhum gestor ou fiscal incluído.</p>
    <q-table
      v-else-if="lista.data.value"
      class="tabela-grp"
      flat
      bordered
      dense
      :rows="lista.data.value"
      :columns="colunas"
      row-key="id"
      hide-bottom
      :pagination="{ rowsPerPage: 0 }"
    >
      <template #body="{ row: r }: { row: Responsavel }">
        <q-tr>
          <q-td>{{ PAPEIS[r.papel] }}</q-td>
          <q-td>
            {{ r.nome }} <span v-if="r.identificacao" class="texto-secundario codigo">{{ r.identificacao }}</span>
          </q-td>
          <q-td>{{ r.centroCusto?.descricao ?? '—' }}</q-td>
          <q-td>{{ r.dataPublicacao ? formatarData(r.dataPublicacao) : '—' }}</q-td>
          <q-td>{{ r.dataFim ? formatarData(r.dataFim) : '—' }}</q-td>
          <q-td class="texto-secundario">{{ r.alteradoPor }} · {{ formatarData(r.alteradoEm.slice(0, 10)) }}</q-td>
          <q-td class="text-right">
            <q-btn flat dense no-caps color="primary" icon="sym_r_edit" label="Alterar" @click="abrir(r)" />
            <q-btn flat dense no-caps color="primary" icon="sym_r_person_remove" label="Retirar" @click="confirmarExclusao(r)" />
          </q-td>
        </q-tr>
      </template>
    </q-table>

    <q-dialog v-model="aberto">
      <q-card class="dialogo" role="dialog" aria-labelledby="titulo-responsavel">
        <q-form novalidate @submit.prevent="enviar">
          <q-card-section>
            <h2 id="titulo-responsavel" class="titulo-dialogo">{{ editandoId ? 'Alterar' : 'Incluir' }} gestor/fiscal</h2>
          </q-card-section>
          <q-card-section class="row q-col-gutter-md">
            <q-option-group
              v-model="form.papel"
              class="col-12"
              :options="[
                { value: 'GESTOR', label: 'Gestor' },
                { value: 'FISCAL', label: 'Fiscal' },
              ]"
              type="radio"
              inline
              aria-label="Tipo"
            />
            <q-input
              v-model="form.nome"
              class="col-12 col-sm-8"
              label="Nome do servidor *"
              outlined
              dense
              maxlength="200"
              :error="!!erros.nome"
              :error-message="erros.nome"
            />
            <q-input v-model="form.identificacao" class="col-12 col-sm-4" label="Matrícula ou login" outlined dense maxlength="50" />
            <SelectPesquisavel
              v-model="form.centroCustoId"
              class="col-12"
              :opcoes="opcoesApoio(centros.data.value, [form.centroCustoId])"
              rotulo="Centro de custo"
            />
            <q-input v-model="form.dataPublicacao" class="col-6" type="date" stack-label label="Publicação no DOE/PNCP" outlined dense />
            <q-input
              v-model="form.dataFim"
              class="col-6"
              type="date"
              stack-label
              label="Data final"
              outlined
              dense
              :error="!!erros.dataFim"
              :error-message="erros.dataFim"
            />
            <p v-if="erroGeral" role="alert" class="col-12 aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erroGeral }}</p>
          </q-card-section>
          <q-card-actions align="right" class="q-pa-md">
            <q-btn v-close-popup outline color="primary" label="Cancelar" />
            <q-btn type="submit" unelevated color="primary" label="Salvar" :loading="salvar.isPending.value" />
          </q-card-actions>
        </q-form>
      </q-card>
    </q-dialog>
  </div>
</template>

<style scoped>
.dialogo { width: 100%; max-width: 600px; }
</style>
