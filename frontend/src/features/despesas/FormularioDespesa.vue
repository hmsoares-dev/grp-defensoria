<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { useRegistroAberto } from '../../api/registroAberto'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { formatarDocumento, opcoesApoio, useFornecedores, useItensApoio } from '../contratos/contratos'
import DialogoFornecedor from '../contratos/DialogoFornecedor.vue'
import { opcoes, useUnidadesGestoras } from '../receita/arrecadacao'
import {
  type DadosDespesa,
  dadosDaDespesa,
  type Despesa,
  SITUACOES_DESPESA,
  type SituacaoDespesa,
  useSalvarDespesa,
} from './despesas'

/** Sem "despesa": inclusão. Com "despesa": alteração. Campos da aba "Despesa sem contrato" do sistema atual. */
const props = defineProps<{ despesa?: Despesa | null }>()
const emit = defineEmits<{ salvo: [despesa: Despesa]; cancelar: [] }>()

const unidades = useUnidadesGestoras('contratos')
const fornecedores = useFornecedores('', false)
const classificacoes = useItensApoio('CLASSIFICACAO')
const centros = useItensApoio('CENTRO_CUSTO')
const salvar = useSalvarDespesa()

function vazio(): DadosDespesa {
  return {
    unidadeGestoraId: null,
    processoAdministrativo: '',
    processoPagamento: null,
    situacao: 'EM_EXECUCAO',
    objeto: '',
    justificativa: null,
    classificacaoId: null,
    fornecedorIds: [],
    centroCustoIds: [],
  }
}

const form = reactive<DadosDespesa>(props.despesa ? dadosDaDespesa(props.despesa) : vazio())
const erros = ref<Record<string, string>>({})
const erroGeral = ref<string | null>(null)
const novoFornecedor = ref(false)

const aberto = useRegistroAberto({
  registro: () => props.despesa,
  versao: (r) => r.versao,
  dados: dadosDaDespesa,
  preencher: (r) => Object.assign(form, dadosDaDespesa(r)),
  estado: () => form,
})

/** UGs liberadas para Contratos (valem também para despesa sem contrato); na alteração, a atual continua na lista. */
const opcoesUg = computed(() => {
  const lista = [...(unidades.data.value ?? [])]
  const atual = props.despesa?.unidadeGestora
  if (atual && !lista.some((u) => u.id === atual.id)) lista.push(atual)
  return opcoes(lista, (u) => u.nome)
})
const opcoesFornecedor = computed(() =>
  (fornecedores.data.value ?? [])
    .filter((f) => f.ativo || form.fornecedorIds.includes(f.id))
    .map((f) => ({ value: f.id, label: `${f.nome} (${formatarDocumento(f.documento)})` })),
)
const filtroFornecedor = ref('')
const fornecedoresFiltrados = computed(() => {
  const t = filtroFornecedor.value.trim().toLowerCase()
  return t ? opcoesFornecedor.value.filter((o) => o.label.toLowerCase().includes(t)) : opcoesFornecedor.value
})
function filtrarFornecedor(valor: string, atualizar: (fn: () => void) => void) {
  atualizar(() => {
    filtroFornecedor.value = valor
  })
}
const opcoesSituacao = (Object.keys(SITUACOES_DESPESA) as SituacaoDespesa[]).map((s) => ({
  value: s,
  label: SITUACOES_DESPESA[s],
}))

function fornecedorCriado(id: number) {
  if (!form.fornecedorIds.includes(id)) form.fornecedorIds.push(id)
}

function validar(): boolean {
  const e: Record<string, string> = {}
  if (!form.unidadeGestoraId) e.unidadeGestoraId = 'Informe a estrutura (Unidade Gestora)'
  if (!form.processoAdministrativo.trim()) e.processoAdministrativo = 'Informe o processo administrativo'
  if (!form.objeto.trim()) e.objeto = 'Informe o objeto'
  if (form.fornecedorIds.length === 0) e.fornecedorIds = 'Informe ao menos um fornecedor'
  erros.value = e
  return Object.keys(e).length === 0
}

async function enviar() {
  erroGeral.value = null
  if (!validar()) {
    erroGeral.value = 'Há campos inválidos ou não preenchidos. Confira os campos marcados.'
    return
  }
  const dados: DadosDespesa = {
    ...form,
    processoAdministrativo: form.processoAdministrativo.trim(),
    objeto: form.objeto.trim(),
  }
  try {
    const salvo = await salvar.mutateAsync({ id: props.despesa?.id ?? null, versao: aberto.versao.value, dados })
    if (props.despesa) aberto.gravado(salvo)
    emit('salvo', salvo)
  } catch (e) {
    erroGeral.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar. Tente novamente.'
    if (e instanceof ErroApi) erros.value = { ...e.campos }
  }
}
</script>

<template>
  <q-form novalidate class="q-gutter-y-lg" @submit.prevent="enviar">
    <fieldset class="bloco">
      <legend>Despesa sem contrato</legend>
      <div class="row q-col-gutter-md">
        <SelectPesquisavel
          v-model="form.unidadeGestoraId"
          class="col-12 col-md-6"
          :opcoes="opcoesUg"
          rotulo="Estrutura (Unidade Gestora) *"
        />
        <q-select
          v-model="form.situacao"
          class="col-12 col-md-3"
          :options="opcoesSituacao"
          label="Status da despesa *"
          emit-value
          map-options
          outlined
          dense
        />
        <SelectPesquisavel
          v-model="form.classificacaoId"
          class="col-12 col-md-3"
          :opcoes="opcoesApoio(classificacoes.data.value, [form.classificacaoId])"
          rotulo="Classificação da despesa"
        />
        <p v-if="erros.unidadeGestoraId" class="col-12 texto-alerta erro-campo">{{ erros.unidadeGestoraId }}</p>
        <q-input
          v-model="form.processoAdministrativo"
          class="col-12 col-md-6"
          label="Número do processo administrativo *"
          placeholder="Ex.: 0000001348/2014"
          outlined
          dense
          maxlength="30"
          :error="!!erros.processoAdministrativo"
          :error-message="erros.processoAdministrativo"
        />
        <q-input
          v-model="form.processoPagamento"
          class="col-12 col-md-6"
          label="Número do processo de pagamento"
          outlined
          dense
          maxlength="30"
        />
        <q-input
          v-model="form.objeto"
          class="col-12"
          label="Objeto *"
          type="textarea"
          autogrow
          outlined
          dense
          maxlength="2000"
          :error="!!erros.objeto"
          :error-message="erros.objeto"
        />
        <q-input
          v-model="form.justificativa"
          class="col-12"
          label="Justificativa / observação"
          type="textarea"
          autogrow
          outlined
          dense
          maxlength="2000"
        />
      </div>
    </fieldset>

    <fieldset class="bloco">
      <legend>Fornecedores e centros de custo</legend>
      <div class="row q-col-gutter-md items-start">
        <div class="col-12 col-md-8">
          <q-select
            v-model="form.fornecedorIds"
            :options="fornecedoresFiltrados"
            label="Fornecedor(es) *"
            multiple
            emit-value
            map-options
            use-chips
            use-input
            input-debounce="0"
            outlined
            dense
            :error="!!erros.fornecedorIds"
            :error-message="erros.fornecedorIds"
            @filter="filtrarFornecedor"
          >
            <template #no-option>
              <q-item><q-item-section class="texto-secundario">Nenhum fornecedor encontrado</q-item-section></q-item>
            </template>
          </q-select>
        </div>
        <div class="col-12 col-md-4">
          <q-btn outline color="primary" icon="sym_r_person_add" label="Cadastrar fornecedor" @click="novoFornecedor = true" />
        </div>
        <q-select
          v-model="form.centroCustoIds"
          class="col-12 col-md-8"
          :options="opcoesApoio(centros.data.value, form.centroCustoIds)"
          label="Centro(s) de custo"
          multiple
          emit-value
          map-options
          use-chips
          outlined
          dense
        >
          <template #no-option>
            <q-item>
              <q-item-section class="texto-secundario">Nenhum centro de custo cadastrado (Tabelas › Centros de custo)</q-item-section>
            </q-item>
          </template>
        </q-select>
      </div>
    </fieldset>

    <p v-if="erroGeral" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erroGeral }}</p>
    <div class="row justify-end q-gutter-sm">
      <q-btn outline color="primary" label="Cancelar" @click="emit('cancelar')" />
      <q-btn
        type="submit"
        unelevated
        color="primary"
        icon="sym_r_save"
        :label="despesa ? 'Salvar alterações' : 'Salvar despesa'"
        :loading="salvar.isPending.value"
      />
    </div>

    <DialogoFornecedor v-model="novoFornecedor" @salvo="(f) => fornecedorCriado(f.id)" />
  </q-form>
</template>

<style scoped>
.bloco {
  border: 1px solid var(--grp-interface);
  border-radius: 8px;
  padding: 0.75rem 1rem 1rem;
  margin: 0;
}
.bloco legend {
  color: var(--grp-primario);
  font-weight: 700;
  padding: 0 0.4rem;
}
.erro-campo { margin: -0.5rem 0 0; font-size: 0.8rem; }
</style>
