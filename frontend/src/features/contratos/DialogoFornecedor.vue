<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import AvisoDaConsulta from '../consultas/AvisoDaConsulta.vue'
import { usePreenchimento } from '../consultas/preenchimento'
import { cnpjValido, cpfValido, type DadosFornecedor, type Fornecedor, formatarDocumento, useSalvarFornecedor } from './contratos'

/** Sem "fornecedor": inclusão. Com "fornecedor": alteração. */
const props = defineProps<{ fornecedor?: Fornecedor | null }>()
const aberto = defineModel<boolean>({ required: true })
const emit = defineEmits<{ salvo: [fornecedor: Fornecedor] }>()

const salvar = useSalvarFornecedor()
const editando = computed(() => !!props.fornecedor)

function vazio(): DadosFornecedor {
  return {
    tipoPessoa: 'JURIDICA',
    documento: '',
    nome: '',
    nomeFantasia: null,
    inscricaoEstadual: null,
    inscricaoMunicipal: null,
    email: null,
    telefone: null,
    cep: null,
    logradouro: null,
    numero: null,
    complemento: null,
    bairro: null,
    municipio: null,
    uf: null,
    ativo: true,
  }
}

const form = reactive<DadosFornecedor>(vazio())
const erros = ref<Record<string, string>>({})
const erroGeral = ref<string | null>(null)
const { iniciar, pelaReceita, peloCep, avisoCnpj, avisoCep, consultandoCnpj, consultandoCep, cnpjLigado } = usePreenchimento(form)
const pj = computed(() => form.tipoPessoa === 'JURIDICA')

let versao: string | null = null
function preencher() {
  const f = props.fornecedor
  versao = f?.versao ?? null
  Object.assign(form, vazio(), f ? { ...f, documento: formatarDocumento(f.documento) } : {})
  erros.value = {}
  erroGeral.value = null
  iniciar(f?.documento)
}

async function enviar() {
  erroGeral.value = null
  const e: Record<string, string> = {}
  if (pj.value && !cnpjValido(form.documento)) e.documento = 'CNPJ inválido'
  if (!pj.value && !cpfValido(form.documento)) e.documento = 'CPF inválido'
  if (!form.nome.trim()) e.nome = pj.value ? 'Informe a razão social' : 'Informe o nome'
  if (form.cep && form.cep.replace(/\D/g, '').length !== 8) e.cep = 'CEP com 8 dígitos'
  if (form.email && !/^\S+@\S+\.\S+$/.test(form.email)) e.email = 'E-mail inválido'
  erros.value = e
  if (Object.keys(e).length) return
  try {
    const salvo = await salvar.mutateAsync({ id: props.fornecedor?.id ?? null, versao, dados: { ...form, nome: form.nome.trim() } })
    emit('salvo', salvo)
    aberto.value = false
  } catch (err) {
    erroGeral.value = err instanceof ErroApi ? err.message : 'Não foi possível salvar. Tente novamente.'
    if (err instanceof ErroApi) erros.value = { ...err.campos }
  }
}
</script>

<template>
  <q-dialog v-model="aberto" @before-show="preencher">
    <q-card class="dialogo" role="dialog" aria-labelledby="titulo-fornecedor">
      <q-form novalidate @submit.prevent="enviar">
        <q-card-section>
          <h2 id="titulo-fornecedor" class="titulo-dialogo">{{ editando ? 'Alterar fornecedor' : 'Novo fornecedor' }}</h2>
        </q-card-section>
        <q-card-section class="row q-col-gutter-md">
          <q-option-group
            v-model="form.tipoPessoa"
            class="col-12"
            :options="[
              { value: 'JURIDICA', label: 'Pessoa jurídica' },
              { value: 'FISICA', label: 'Pessoa física' },
            ]"
            type="radio"
            inline
            aria-label="Tipo de pessoa"
          />
          <q-input
            v-model="form.documento"
            class="col-12 col-sm-5"
            :label="pj ? 'CNPJ *' : 'CPF *'"
            :mask="pj ? 'XX.XXX.XXX/XXXX-##' : '###.###.###-##'"
            :hint="pj ? 'Aceita CNPJ com letras (ex.: 12.ABC.345/01DE-35)' : undefined"
            outlined
            dense
            :error="!!erros.documento"
            :error-message="erros.documento"
            :loading="consultandoCnpj"
            @update:model-value="(v) => pj && pelaReceita(v, cnpjValido)"
          >
            <template v-if="pj && cnpjLigado === 'PERMITE'" #append>
              <q-btn flat dense round color="primary" icon="sym_r_travel_explore" aria-label="Consultar o CNPJ na Receita Federal" :disable="consultandoCnpj" @click="pelaReceita(form.documento, cnpjValido, true)">
                <q-tooltip>Consultar na Receita Federal</q-tooltip>
              </q-btn>
            </template>
          </q-input>
          <q-input
            v-model="form.nome"
            class="col-12 col-sm-7"
            :label="pj ? 'Razão social *' : 'Nome *'"
            outlined
            dense
            maxlength="200"
            :error="!!erros.nome"
            :error-message="erros.nome"
          />
          <AvisoDaConsulta v-if="pj" :aviso="avisoCnpj" />
          <template v-if="pj">
            <q-input v-model="form.nomeFantasia" class="col-12 col-sm-6" label="Nome fantasia" outlined dense maxlength="200" />
            <q-input v-model="form.inscricaoEstadual" class="col-6 col-sm-3" label="Inscrição estadual" outlined dense maxlength="30" />
            <q-input v-model="form.inscricaoMunicipal" class="col-6 col-sm-3" label="Inscrição municipal" outlined dense maxlength="30" />
          </template>
          <q-input
            v-model="form.email"
            class="col-12 col-sm-7"
            label="E-mail"
            type="email"
            outlined
            dense
            maxlength="150"
            :error="!!erros.email"
            :error-message="erros.email"
          />
          <q-input v-model="form.telefone" class="col-12 col-sm-5" label="Telefone" outlined dense maxlength="30" />
          <q-input
            v-model="form.cep"
            class="col-6 col-sm-3"
            label="CEP"
            mask="#####-###"
            outlined
            dense
            :error="!!erros.cep"
            :error-message="erros.cep"
            :loading="consultandoCep"
            @update:model-value="peloCep"
          />
          <q-input v-model="form.logradouro" class="col-12 col-sm-7" label="Logradouro" outlined dense maxlength="200" />
          <q-input v-model="form.numero" class="col-6 col-sm-2" label="Número" outlined dense maxlength="20" />
          <q-input v-model="form.complemento" class="col-12 col-sm-4" label="Complemento" outlined dense maxlength="100" />
          <q-input v-model="form.bairro" class="col-12 col-sm-4" label="Bairro" outlined dense maxlength="100" />
          <q-input v-model="form.municipio" class="col-9 col-sm-3" label="Município" outlined dense maxlength="100" />
          <q-input v-model="form.uf" class="col-3 col-sm-1" label="UF" mask="AA" outlined dense />
          <AvisoDaConsulta :aviso="avisoCep" />
          <q-checkbox v-if="editando" v-model="form.ativo" class="col-12" label="Ativo (aparece para escolher em novos contratos)" />
          <p v-if="erroGeral" role="alert" class="col-12 aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erroGeral }}</p>
        </q-card-section>
        <q-card-actions align="right" class="q-pa-md">
          <q-btn v-close-popup outline color="primary" label="Cancelar" />
          <q-btn type="submit" unelevated color="primary" label="Salvar" :loading="salvar.isPending.value" />
        </q-card-actions>
      </q-form>
    </q-card>
  </q-dialog>
</template>

<style scoped>
.dialogo { width: 100%; max-width: 760px; }
</style>
