<script setup lang="ts">
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { useOrdenacao } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { computed, reactive, ref, watch } from 'vue'
import { ErroApi } from '../../api/cliente'
import { useAcesso } from '../inicio/usuario'
import { formatarData, hojeIso } from '../receita/formato'
import {
  type NovaSituacao,
  type Obra,
  opcoesDominio,
  type Situacao,
  situacaoEncerrada,
  situacaoParalisada,
  useDominiosObras,
  useExcluirSituacao,
  useIncluirSituacao,
  useSituacoes,
} from './obras'
import SeloSituacao from './SeloSituacao.vue'

/**
 * Situações da obra (domínio "situacaoObra" do Audesp). A situação em vigor no fim de cada semestre
 * é a que vai no arquivo da Atualização Semestral de Obras.
 */
const props = defineProps<{ obra: Obra }>()
const $q = useQuasar()
const { editar: podeEditar, completo: podeExcluir } = useAcesso('obras')

const obraId = computed(() => props.obra.id)
const dominios = useDominiosObras()
const historico = useSituacoes(obraId)
const incluir = useIncluirSituacao(obraId)
const excluir = useExcluirSituacao(obraId)

const encerrada = computed(() => props.obra.grupo === 'ENCERRADA')

function vazia(): NovaSituacao {
  return { codigo: null, dataSituacao: hojeIso(), dataParalisacao: null, motivo: null }
}
const form = reactive<NovaSituacao>(vazia())
const opcoesSituacao = computed(() => opcoesDominio(dominios.data.value?.situacaoObra, { data: form.dataSituacao }))
const aberto = ref(false)
const erro = ref<string | null>(null)
const erroExclusao = ref<string | null>(null)

watch(
  () => form.codigo,
  (c) => {
    if (!situacaoParalisada(c)) form.dataParalisacao = null
    if (c !== 49) form.motivo = null
  },
)

function abrir() {
  Object.assign(form, vazia())
  erro.value = null
  aberto.value = true
}

async function salvar() {
  erro.value = null
  if (!form.codigo) return void (erro.value = 'Escolha a situação.')
  if (!form.dataSituacao) return void (erro.value = 'Informe a data da situação.')
  if (situacaoParalisada(form.codigo) && !form.dataParalisacao) return void (erro.value = 'Informe a data da paralisação.')
  if (form.codigo === 49 && !form.motivo?.trim()) return void (erro.value = 'Informe o motivo da paralisação.')
  try {
    await incluir.mutateAsync({ ...form, motivo: form.motivo?.trim() || null })
    aberto.value = false
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar a situação.'
  }
}

function confirmarExclusao(s: Situacao) {
  erroExclusao.value = null
  $q.dialog({
    title: 'Excluir esta situação?',
    message: `${s.codigo} - ${s.descricao}, de ${formatarData(s.dataSituacao)}.`,
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(async () => {
    try {
      await excluir.mutateAsync(s.id)
    } catch (e) {
      erroExclusao.value = e instanceof ErroApi ? e.message : 'Não foi possível excluir.'
    }
  })
}

const { linhas: situacoes, ordenacao } = useOrdenacao(() => historico.data.value, {
  data: (s) => s.dataSituacao,
  situacao: (s) => s.codigo,
  paralisada: (s) => s.dataParalisacao,
  motivo: (s) => s.motivo,
  registrada: (s) => s.criadoPor,
})
</script>

<template>
  <section class="q-gutter-y-md">
    <div class="row items-center justify-between">
      <p class="texto-secundario q-my-none col">
        Registre cada mudança de situação da obra. No fim de junho e de dezembro, a situação em vigor vai para o TCE-SP
        na Atualização Semestral de Obras.
      </p>
      <q-btn
        v-if="podeEditar && !encerrada"
        unelevated
        color="primary"
        icon="sym_r_add"
        label="Nova situação"
        @click="abrir"
      />
    </div>
    <p v-if="encerrada" class="aviso">
      <q-icon name="sym_r_task_alt" />A obra está encerrada. Para corrigir, exclua a situação de encerramento.
    </p>
    <p v-if="erroExclusao" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erroExclusao }}</p>

    <p v-if="historico.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="(historico.data.value ?? []).length === 0" class="vazio">
      Nenhuma situação registrada. Comece por “10 - Em execução” quando a obra iniciar.
    </p>
    <q-markup-table v-else flat bordered dense class="tabela-grp">
      <thead>
        <tr>
          <ThOrdenavel :ordenacao="ordenacao" chave="data">Data</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="situacao">Situação</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="paralisada">Paralisada desde</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="motivo">Motivo</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="registrada">Registrada por</ThOrdenavel>
          <th aria-label="Ações"></th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="s in situacoes" :key="s.id" :class="{ 'text-weight-bold': s.id === historico.data.value?.[0]?.id }">
          <td class="codigo">{{ formatarData(s.dataSituacao) }}</td>
          <td class="quebra">
            <SeloSituacao :grupo="s.grupo" class="q-mr-sm" />
            {{ s.codigo }} - {{ s.descricao }}
          </td>
          <td>{{ s.dataParalisacao ? formatarData(s.dataParalisacao) : '—' }}</td>
          <td class="quebra">{{ s.motivo ?? '—' }}</td>
          <td class="texto-secundario">{{ s.criadoPor }} · {{ formatarData(s.criadoEm.slice(0, 10)) }}</td>
          <td class="text-right">
            <q-btn
              v-if="podeExcluir"
              flat
              dense
              no-caps
              color="primary"
              icon="sym_r_delete"
              label="Excluir"
              :aria-label="`Excluir situação de ${formatarData(s.dataSituacao)}`"
              @click="confirmarExclusao(s)"
            />
          </td>
        </tr>
      </tbody>
    </q-markup-table>

    <q-dialog v-model="aberto">
      <q-card class="dialogo" role="dialog" aria-labelledby="titulo-situacao">
        <q-form novalidate @submit.prevent="salvar">
          <q-card-section>
            <h2 id="titulo-situacao" class="titulo-dialogo">Nova situação da obra</h2>
          </q-card-section>
          <q-card-section class="row q-col-gutter-md">
            <q-select
              v-model="form.codigo"
              class="col-12"
              :options="opcoesSituacao"
              label="Situação *"
              emit-value
              map-options
              outlined
              dense
              options-dense
            />
            <q-input
              v-model="form.dataSituacao"
              class="col-12 col-sm-6"
              type="date"
              stack-label
              label="Data da situação *"
              outlined
              dense
              :max="hojeIso()"
            />
            <q-input
              v-if="situacaoParalisada(form.codigo)"
              v-model="form.dataParalisacao"
              class="col-12 col-sm-6"
              type="date"
              stack-label
              label="Data da paralisação *"
              outlined
              dense
              :max="form.dataSituacao ?? hojeIso()"
            />
            <q-input
              v-if="form.codigo === 49"
              v-model="form.motivo"
              class="col-12"
              type="textarea"
              autogrow
              maxlength="500"
              label="Motivo da paralisação *"
              outlined
              dense
            />
            <p v-if="situacaoEncerrada(form.codigo)" class="col-12 aviso">
              <q-icon name="sym_r_info" />Depois de encerrada, a obra não recebe novas situações.
            </p>
            <p v-if="erro" role="alert" class="col-12 aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>
          </q-card-section>
          <q-card-actions align="right" class="q-pa-md">
            <q-btn v-close-popup outline color="primary" label="Cancelar" />
            <q-btn type="submit" unelevated color="primary" label="Salvar" :loading="incluir.isPending.value" />
          </q-card-actions>
        </q-form>
      </q-card>
    </q-dialog>
  </section>
</template>

<style scoped>
.dialogo { width: 100%; max-width: 640px; }
.quebra { white-space: normal; }
.vazio {
  border: 1px dashed var(--grp-interface);
  border-radius: 8px;
  padding: 2rem;
  text-align: center;
  color: var(--grp-texto-secundario);
}
</style>
