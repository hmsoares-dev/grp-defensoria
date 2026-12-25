<script setup lang="ts">
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { cnpjValido } from '../contratos/contratos'
import { useAcesso } from '../inicio/usuario'
import {
  type DadosUnidadeGestora,
  formatarCnpj,
  modulosDaUnidade,
  type UnidadeGestoraCadastro,
  useCadastroUnidadesGestoras,
  useSalvarUnidadeGestora,
} from './unidadesGestoras'

/** Tabelas › Unidades Gestoras: incluir, alterar, ativar/desativar e escolher os módulos que usam cada UG. */
const $q = useQuasar()
const lista = useCadastroUnidadesGestoras()
const salvar = useSalvarUnidadeGestora()
const podeEditar = useAcesso('tabelas').editar

const aberto = ref(false)
const editando = ref<UnidadeGestoraCadastro | null>(null)
const form = reactive<DadosUnidadeGestora>(vazio())
const erros = reactive<Record<string, string>>({})
const erroGeral = ref<string | null>(null)

function vazio(): DadosUnidadeGestora {
  return { codigo: '', nome: '', sigla: '', cnpj: '', ativa: true, usaReceita: true, usaOrcamento: true, usaContratos: true, audespMunicipio: null, audespEntidade: null }
}

function limparErros() {
  for (const k of Object.keys(erros)) delete erros[k]
  erroGeral.value = null
}

function abrir(u: UnidadeGestoraCadastro | null) {
  editando.value = u
  Object.assign(
    form,
    u
      ? {
          codigo: u.codigo,
          nome: u.nome,
          sigla: u.sigla ?? '',
          cnpj: formatarCnpj(u.cnpj),
          ativa: u.ativa,
          usaReceita: u.usaReceita,
          usaOrcamento: u.usaOrcamento,
          usaContratos: u.usaContratos,
          audespMunicipio: u.audespMunicipio,
          audespEntidade: u.audespEntidade,
        }
      : vazio(),
  )
  limparErros()
  aberto.value = true
}

/** Campo numérico apagado vira "" no v-model.number. */
function numeroOuNulo(v: number | string | null): number | null {
  return v === null || v === '' ? null : Number(v)
}

function validar(): boolean {
  limparErros()
  if (!editando.value && !/^\d{6}$/.test(form.codigo.trim())) erros.codigo = 'O código da UG tem 6 números (ex.: 420101)'
  if (!form.nome.trim()) erros.nome = 'Informe o nome'
  if (form.cnpj && !cnpjValido(form.cnpj)) erros.cnpj = 'CNPJ inválido'
  if (form.audespMunicipio != null && (form.audespMunicipio < 1 || form.audespMunicipio > 9999))
    erros.audespMunicipio = 'O código do município no Audesp vai de 1 a 9999'
  if (form.audespEntidade != null && (form.audespEntidade < 1 || form.audespEntidade > 99999))
    erros.audespEntidade = 'O código da entidade no Audesp vai de 1 a 99999'
  return Object.keys(erros).length === 0
}

async function enviar() {
  if (!validar()) return
  try {
    await salvar.mutateAsync({
      id: editando.value?.id ?? null,
      versao: editando.value?.versao ?? null,
      dados: {
        ...form,
        codigo: form.codigo.trim(),
        nome: form.nome.trim(),
        cnpj: form.cnpj.toUpperCase().replace(/[^A-Z0-9]/g, ''),
        audespMunicipio: numeroOuNulo(form.audespMunicipio),
        audespEntidade: numeroOuNulo(form.audespEntidade),
      },
    })
    aberto.value = false
    $q.notify({ message: 'Unidade Gestora salva.', color: 'primary', icon: 'sym_r_check_circle', timeout: 2000 })
  } catch (e) {
    if (e instanceof ErroApi) {
      Object.assign(erros, e.campos)
      erroGeral.value = e.message
    } else {
      erroGeral.value = 'Não foi possível salvar.'
    }
  }
}

const colunas = colunasOrdenaveis([
  { name: 'codigo', label: 'Código', field: 'codigo', align: 'left' as const },
  { name: 'sigla', label: 'Sigla', field: 'sigla', align: 'left' as const },
  { name: 'nome', label: 'Nome', field: 'nome', align: 'left' as const },
  { name: 'cnpj', label: 'CNPJ', field: 'cnpj', align: 'left' as const },
  { name: 'modulos', label: 'Usada em', field: (u: UnidadeGestoraCadastro) => modulosDaUnidade(u), align: 'left' as const },
  { name: 'situacao', label: 'Situação', field: 'ativa', align: 'left' as const },
  { name: 'acoes', label: 'Ações', field: 'id', align: 'right' as const, headerClasses: 'sr-only' },
])
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between">
      <div>
        <p class="sobretitulo">Tabelas</p>
        <h1 class="titulo-pagina">Unidades Gestoras</h1>
      </div>
      <q-btn v-if="podeEditar" unelevated color="primary" icon="sym_r_add" label="Adicionar" @click="abrir(null)" />
    </header>
    <p class="texto-secundario q-mb-none">
      As UGs marcadas para um módulo aparecem para escolher nas telas de inclusão dele (por exemplo, Nova receita e
      Previsão de Receita). UGs inativas não aparecem para novos lançamentos, mas continuam nos registros antigos.
    </p>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="lista.isError.value" role="alert" class="aviso aviso--alerta">
      <q-icon name="sym_r_error" />Não foi possível carregar as Unidades Gestoras.
    </p>
    <p v-else-if="lista.data.value?.length === 0" class="texto-secundario">Nenhuma Unidade Gestora cadastrada.</p>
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
      <template #body="{ row: u }: { row: UnidadeGestoraCadastro }">
        <q-tr :class="{ 'linha-estornada': !u.ativa }">
          <q-td class="codigo">{{ u.codigo }}</q-td>
          <q-td>{{ u.sigla }}</q-td>
          <q-td>{{ u.nome }}</q-td>
          <q-td class="codigo">{{ formatarCnpj(u.cnpj) }}</q-td>
          <q-td>{{ modulosDaUnidade(u) }}</q-td>
          <q-td>{{ u.ativa ? 'Ativa' : 'Inativa' }}</q-td>
          <q-td class="text-right no-wrap">
            <q-btn
              v-if="podeEditar"
              flat
              dense
              no-caps
              color="primary"
              icon="sym_r_edit"
              label="Alterar"
              :aria-label="`Alterar UG ${u.codigo}`"
              @click="abrir(u)"
            />
          </q-td>
        </q-tr>
      </template>
    </q-table>

    <q-dialog v-model="aberto">
      <q-card class="dialogo" role="dialog" aria-labelledby="titulo-ug">
        <q-form novalidate @submit.prevent="enviar">
          <q-card-section>
            <h2 id="titulo-ug" class="titulo-dialogo">{{ editando ? 'Alterar' : 'Adicionar' }} Unidade Gestora</h2>
          </q-card-section>
          <q-card-section class="row q-col-gutter-md">
            <q-input
              v-model="form.codigo"
              class="col-12 col-sm-4"
              label="Código *"
              mask="######"
              outlined
              dense
              :readonly="!!editando"
              :hint="editando ? 'O código não pode ser alterado' : 'Ex.: 420101'"
              :error="!!erros.codigo"
              :error-message="erros.codigo"
              :autofocus="!editando"
            />
            <q-input
              v-model="form.sigla"
              class="col-12 col-sm-4"
              label="Sigla"
              maxlength="20"
              outlined
              dense
              :error="!!erros.sigla"
              :error-message="erros.sigla"
            />
            <q-input
              v-model="form.cnpj"
              class="col-12 col-sm-4"
              label="CNPJ"
              mask="XX.XXX.XXX/XXXX-##"
              outlined
              dense
              :error="!!erros.cnpj"
              :error-message="erros.cnpj"
            />
            <q-input
              v-model="form.nome"
              class="col-12"
              label="Nome *"
              maxlength="200"
              outlined
              dense
              :error="!!erros.nome"
              :error-message="erros.nome"
              :autofocus="!!editando"
            />
            <div class="col-12">
              <fieldset class="grupo-modulos">
                <legend>Usar esta UG nos módulos</legend>
                <q-checkbox v-model="form.usaReceita" label="Receita" />
                <q-checkbox v-model="form.usaOrcamento" label="Orçamento" />
                <q-checkbox v-model="form.usaContratos" label="Contratos" />
              </fieldset>
            </div>
            <div class="col-12">
              <fieldset class="grupo-modulos">
                <legend>Códigos no Audesp (TCE-SP)</legend>
                <p class="texto-secundario q-my-xs">
                  Usados nos arquivos de envio ao TCE-SP (obras). Veja os códigos no cadastro da entidade no Audesp.
                </p>
                <div class="row q-col-gutter-md">
                  <q-input
                    v-model.number="form.audespMunicipio"
                    class="col-12 col-sm-6"
                    type="number"
                    label="Município no Audesp"
                    outlined
                    dense
                    clearable
                    :error="!!erros.audespMunicipio"
                    :error-message="erros.audespMunicipio"
                    @clear="form.audespMunicipio = null"
                  />
                  <q-input
                    v-model.number="form.audespEntidade"
                    class="col-12 col-sm-6"
                    type="number"
                    label="Entidade no Audesp"
                    outlined
                    dense
                    clearable
                    :error="!!erros.audespEntidade"
                    :error-message="erros.audespEntidade"
                    @clear="form.audespEntidade = null"
                  />
                </div>
              </fieldset>
            </div>
            <div v-if="editando" class="col-12">
              <q-checkbox v-model="form.ativa" label="Ativa" />
            </div>
            <p v-if="erroGeral" role="alert" class="col-12 aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erroGeral }}</p>
          </q-card-section>
          <q-card-actions align="right" class="q-pa-md">
            <q-btn v-close-popup outline color="primary" label="Cancelar" />
            <q-btn type="submit" unelevated color="primary" label="Salvar" :loading="salvar.isPending.value" />
          </q-card-actions>
        </q-form>
      </q-card>
    </q-dialog>
  </section>
</template>

<style scoped>
.dialogo { width: 100%; max-width: 640px; }
.grupo-modulos { border: 1px solid var(--grp-interface); border-radius: 4px; padding: 0.25rem 0.75rem 0.5rem; margin: 0; }
.grupo-modulos legend { color: var(--grp-texto); font-size: 0.85rem; padding: 0 0.25rem; }
</style>
