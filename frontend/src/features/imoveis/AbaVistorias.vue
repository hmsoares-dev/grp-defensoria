<script setup lang="ts">
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { useOrdenacao } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { useAcesso } from '../inicio/usuario'
import { formatarData, hojeIso } from '../receita/formato'
import { type DadosVistoria, type Imovel, TIPOS_VISTORIA, useExcluirRegistro, useSalvarRegistro, useVistorias, type Vistoria } from './imoveis'

/** Vistorias da Unidade (entrada, periódicas, extraordinárias e de saída) com pendências e a próxima prevista. */
const props = defineProps<{ imovel: Imovel }>()
const $q = useQuasar()
const acesso = useAcesso('imoveis')
const lista = useVistorias(() => props.imovel.id)
const salvar = useSalvarRegistro(() => props.imovel.id)
const excluir = useExcluirRegistro(() => props.imovel.id)
const hoje = hojeIso()
const rotuloTipo = (t: string | null) => TIPOS_VISTORIA.find((x) => x.value === t)?.label ?? t ?? ''

const aberto = ref(false)
const editando = ref<Vistoria | null>(null)
const form = reactive<DadosVistoria>({ dataVistoria: null, tipo: 'PERIODICA', responsavel: '', resultado: 'SEM_PENDENCIAS', descricao: null, pendencias: null, proximaVistoria: null })
const erro = ref<string | null>(null)

function abrir(v: Vistoria | null) {
  editando.value = v
  Object.assign(form, v
    ? { ...v }
    : { dataVistoria: hoje, tipo: lista.data.value?.length ? 'PERIODICA' : 'ENTRADA', responsavel: '', resultado: 'SEM_PENDENCIAS', descricao: null, pendencias: null, proximaVistoria: null })
  erro.value = null
  aberto.value = true
}

async function gravar() {
  erro.value = null
  try {
    await salvar.mutateAsync({ base: 'vistorias', id: editando.value?.id ?? null, versao: editando.value?.versao ?? null, dados: { ...form } })
    aberto.value = false
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
  }
}

function confirmarExclusao(v: Vistoria) {
  $q.dialog({
    title: `Excluir a vistoria de ${formatarData(v.dataVistoria!)}?`,
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(async () => {
    try {
      await excluir.mutateAsync({ base: 'vistorias', id: v.id })
    } catch (e) {
      $q.notify({ message: e instanceof ErroApi ? e.message : 'Não foi possível excluir.', color: 'negative' })
    }
  })
}

const { linhas: vistorias, ordenacao } = useOrdenacao(() => lista.data.value, {
  data: (v) => v.dataVistoria,
  tipo: (v) => rotuloTipo(v.tipo),
  responsavel: (v) => v.responsavel,
  resultado: (v) => v.resultado,
  proxima: (v) => v.proximaVistoria,
})
</script>

<template>
  <section class="q-gutter-y-md">
    <div class="row items-center justify-between">
      <p class="texto-secundario q-my-none">A data da próxima vistoria da última registrada gera aviso quando estiver perto ou atrasada.</p>
      <q-btn v-if="acesso.editar.value" unelevated color="primary" no-caps icon="sym_r_add" label="Nova vistoria" @click="abrir(null)" />
    </div>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="!lista.data.value?.length" class="vazio">Nenhuma vistoria registrada.</p>
    <q-markup-table v-else flat bordered dense class="tabela-grp">
      <thead>
        <tr>
          <ThOrdenavel :ordenacao="ordenacao" chave="data">Data</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="tipo">Tipo</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="responsavel">Responsável</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="resultado">Resultado</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="proxima">Próxima</ThOrdenavel>
          <th></th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="v in vistorias" :key="v.id">
          <td>{{ formatarData(v.dataVistoria!) }}</td>
          <td>{{ rotuloTipo(v.tipo) }}</td>
          <td>{{ v.responsavel }}</td>
          <td class="resultado">
            <q-chip v-if="v.resultado === 'COM_PENDENCIAS'" dense square outline color="orange-9" icon="sym_r_warning" class="q-ma-none" label="Com pendências" />
            <q-chip v-else dense square outline color="primary" icon="sym_r_check_circle" class="q-ma-none" label="Sem pendências" />
            <div v-if="v.pendencias" class="texto-secundario">{{ v.pendencias }}</div>
            <div v-if="v.descricao" class="texto-secundario">{{ v.descricao }}</div>
          </td>
          <td>
            <span v-if="v.proximaVistoria" :class="{ 'texto-alerta': v.id === lista.data.value?.[0]?.id && v.proximaVistoria < hoje }">{{ formatarData(v.proximaVistoria) }}</span>
            <span v-else class="texto-secundario">—</span>
          </td>
          <td class="text-right acoes">
            <q-btn v-if="acesso.editar.value" flat dense round color="primary" icon="sym_r_edit" aria-label="Alterar" @click="abrir(v)" />
            <q-btn v-if="acesso.completo.value" flat dense round color="negative" icon="sym_r_delete" aria-label="Excluir" @click="confirmarExclusao(v)" />
          </td>
        </tr>
      </tbody>
    </q-markup-table>

    <q-dialog v-model="aberto">
      <q-card class="dialogo">
        <q-card-section><h2 class="titulo-dialogo">{{ editando ? 'Alterar vistoria' : 'Nova vistoria' }}</h2></q-card-section>
        <q-card-section class="q-pt-none">
          <div class="row q-col-gutter-md">
            <q-input v-model="form.dataVistoria" class="col-6 col-sm-4" type="date" stack-label label="Data *" :max="hoje" outlined dense />
            <q-select v-model="form.tipo" class="col-6 col-sm-8" :options="[...TIPOS_VISTORIA]" emit-value map-options label="Tipo *" outlined dense />
            <q-input v-model="form.responsavel" class="col-12" label="Responsável pela vistoria *" maxlength="200" outlined dense />
            <div class="col-12">
              <q-option-group
                v-model="form.resultado"
                inline
                color="primary"
                :options="[
                  { value: 'SEM_PENDENCIAS', label: 'Sem pendências' },
                  { value: 'COM_PENDENCIAS', label: 'Com pendências' },
                ]"
              />
            </div>
            <q-input v-if="form.resultado === 'COM_PENDENCIAS'" v-model="form.pendencias" class="col-12" type="textarea" autogrow label="Pendências encontradas *" maxlength="4000" outlined dense />
            <q-input v-model="form.descricao" class="col-12" type="textarea" autogrow label="Descrição / observações" maxlength="4000" outlined dense />
            <q-input v-model="form.proximaVistoria" class="col-6 col-sm-4" type="date" stack-label label="Próxima vistoria" outlined dense />
          </div>
          <p v-if="erro" role="alert" class="aviso aviso--alerta q-mt-md"><q-icon name="sym_r_error" />{{ erro }}</p>
        </q-card-section>
        <q-card-actions align="right">
          <q-btn outline color="primary" no-caps label="Cancelar" @click="aberto = false" />
          <q-btn unelevated color="primary" no-caps label="Salvar" :loading="salvar.isPending.value" @click="gravar" />
        </q-card-actions>
      </q-card>
    </q-dialog>
  </section>
</template>

<style scoped>
.dialogo { width: 620px; max-width: 95vw; }
.resultado { white-space: normal; max-width: 380px; }
.acoes { white-space: nowrap; }
.vazio { border: 1px dashed var(--grp-interface); border-radius: 8px; padding: 2rem; text-align: center; color: var(--grp-texto-secundario); }
</style>
