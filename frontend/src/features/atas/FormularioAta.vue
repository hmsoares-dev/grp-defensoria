<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { useRegistroAberto } from '../../api/registroAberto'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import {
  calcularDataFinal,
  FORMAS_CONTRATACAO,
  type FormaContratacao,
  formatarDocumento,
  opcoesApoio,
  useFornecedores,
  useItensApoio,
} from '../contratos/contratos'
import DialogoFornecedor from '../contratos/DialogoFornecedor.vue'
import { opcoes, useUnidadesGestoras } from '../receita/arrecadacao'
import { formatarData } from '../receita/formato'
import {
  type Ata,
  type DadosAta,
  dadosDaAta,
  SITUACOES_ATA,
  type SituacaoAta,
  TIPOS_ATA,
  type TipoAta,
  useSalvarAta,
} from './atas'

/** Sem "ata": inclusão. Com "ata": alteração dos dados da aba Registro de Preço. */
const props = defineProps<{ ata?: Ata | null }>()
const emit = defineEmits<{ salvo: [ata: Ata]; cancelar: [] }>()

const unidades = useUnidadesGestoras('contratos')
const fornecedores = useFornecedores('', false)
const modalidades = useItensApoio('MODALIDADE')
const fundamentacoes = useItensApoio('FUNDAMENTACAO')
const dispositivos = useItensApoio('DISPOSITIVO_LEGAL')
const salvar = useSalvarAta()

function vazio(): DadosAta {
  return {
    unidadeGestoraId: null,
    numero: null,
    ano: new Date().getFullYear(),
    // Vindo de um processo de contratação (Planejamento e Licitações), o processo já vem preenchido.
    processoAdministrativo: new URLSearchParams(window.location.search).get('processo') ?? '',
    tipo: 'FORNECIMENTO',
    situacao: 'EM_EXECUCAO',
    estruturaGestora: null,
    objeto: '',
    justificativa: null,
    fundamentacaoId: null,
    formaContratacao: 'LICITACAO',
    modalidadeId: null,
    numeroLicitacao: null,
    dispositivoLegalId: null,
    dataAssinatura: null,
    dataPublicacao: null,
    dataInicioVigencia: null,
    prazoVigencia: 12,
    unidadePrazo: 'MESES',
    fornecedorIds: [],
  }
}

const form = reactive<DadosAta>(props.ata ? dadosDaAta(props.ata) : vazio())
const aberto = useRegistroAberto({
  registro: () => props.ata,
  versao: (r) => r.versao,
  dados: dadosDaAta,
  preencher: (r) => Object.assign(form, dadosDaAta(r)),
  estado: () => form,
})
const erros = ref<Record<string, string>>({})
const erroGeral = ref<string | null>(null)
const novoFornecedor = ref(false)

const dataFinal = computed(() => calcularDataFinal(form.dataInicioVigencia, form.prazoVigencia, form.unidadePrazo))

const opcoesUg = computed(() => {
  const lista = [...(unidades.data.value ?? [])]
  const atual = props.ata?.unidadeGestora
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
const opcoesTipo = (Object.keys(TIPOS_ATA) as TipoAta[]).map((t) => ({ value: t, label: TIPOS_ATA[t] }))
const opcoesSituacao = (Object.keys(SITUACOES_ATA) as SituacaoAta[]).map((s) => ({ value: s, label: SITUACOES_ATA[s] }))
const opcoesForma = (Object.keys(FORMAS_CONTRATACAO) as FormaContratacao[]).map((f) => ({
  value: f,
  label: FORMAS_CONTRATACAO[f],
}))

function fornecedorCriado(id: number) {
  if (!form.fornecedorIds.includes(id)) form.fornecedorIds.push(id)
}

function validar(): boolean {
  const e: Record<string, string> = {}
  if (!form.unidadeGestoraId) e.unidadeGestoraId = 'Informe a Unidade Gestora'
  if (!form.numero || form.numero < 1) e.numero = 'Informe o número'
  if (!form.ano || form.ano < 1990 || form.ano > 2100) e.ano = 'Ano inválido'
  if (!form.processoAdministrativo.trim()) e.processoAdministrativo = 'Informe o processo administrativo'
  if (!form.objeto.trim()) e.objeto = 'Informe o objeto'
  if (form.fornecedorIds.length === 0) e.fornecedorIds = 'Informe ao menos um fornecedor'
  if (form.formaContratacao === 'LICITACAO' && !form.modalidadeId) e.modalidadeId = 'Informe a modalidade'
  if (!form.dataInicioVigencia) e.dataInicioVigencia = 'Informe o início da vigência'
  if (!form.prazoVigencia || form.prazoVigencia < 1) e.prazoVigencia = 'Informe o prazo'
  if (form.dataAssinatura && form.dataPublicacao && form.dataPublicacao < form.dataAssinatura)
    e.dataPublicacao = 'Não pode ser anterior à assinatura'
  erros.value = e
  return Object.keys(e).length === 0
}

async function enviar() {
  erroGeral.value = null
  if (!validar()) {
    erroGeral.value = 'Há campos inválidos ou não preenchidos. Confira os campos marcados.'
    return
  }
  const dados: DadosAta = { ...form, processoAdministrativo: form.processoAdministrativo.trim(), objeto: form.objeto.trim() }
  try {
    const salva = await salvar.mutateAsync({ id: props.ata?.id ?? null, versao: aberto.versao.value, dados })
    if (props.ata) aberto.gravado(salva)
    emit('salvo', salva)
  } catch (e) {
    erroGeral.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar. Tente novamente.'
    if (e instanceof ErroApi) erros.value = { ...e.campos }
  }
}
</script>

<template>
  <q-form novalidate class="q-gutter-y-lg" @submit.prevent="enviar">
    <fieldset class="bloco">
      <legend>Identificação</legend>
      <div class="row q-col-gutter-md">
        <SelectPesquisavel v-model="form.unidadeGestoraId" class="col-12 col-md-6" :opcoes="opcoesUg" rotulo="Unidade Gestora *" />
        <q-input
          v-model.number="form.numero"
          class="col-6 col-md-3"
          label="Número da ARP *"
          type="number"
          outlined
          dense
          :error="!!erros.numero"
          :error-message="erros.numero"
        />
        <q-input
          v-model.number="form.ano"
          class="col-6 col-md-3"
          label="Ano *"
          type="number"
          outlined
          dense
          :error="!!erros.ano"
          :error-message="erros.ano"
        />
        <p v-if="erros.unidadeGestoraId" class="col-12 texto-alerta erro-campo">{{ erros.unidadeGestoraId }}</p>
        <q-input
          v-model="form.estruturaGestora"
          class="col-12 col-md-6"
          label="Estrutura gestora"
          placeholder="Ex.: Departamento de Logística"
          outlined
          dense
          maxlength="200"
        />
        <q-input
          v-model="form.processoAdministrativo"
          class="col-12 col-md-6"
          label="Processo administrativo *"
          placeholder="Ex.: 26099/2024"
          outlined
          dense
          maxlength="30"
          :error="!!erros.processoAdministrativo"
          :error-message="erros.processoAdministrativo"
        />
        <q-select
          v-model="form.tipo"
          class="col-6 col-md-3"
          :options="opcoesTipo"
          label="Tipo da ARP *"
          emit-value
          map-options
          outlined
          dense
        />
        <q-select
          v-model="form.situacao"
          class="col-6 col-md-3"
          :options="opcoesSituacao"
          label="Status da ARP *"
          emit-value
          map-options
          outlined
          dense
        />
        <SelectPesquisavel
          v-model="form.fundamentacaoId"
          class="col-12 col-md-6"
          :opcoes="opcoesApoio(fundamentacoes.data.value, [form.fundamentacaoId])"
          rotulo="Fundamentação"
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
      <legend>Fornecedores</legend>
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
            hint="Uma ARP pode ter vários fornecedores, cada um com os seus itens"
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
      </div>
    </fieldset>

    <fieldset class="bloco">
      <legend>Licitação</legend>
      <div class="row q-col-gutter-md">
        <q-option-group
          v-model="form.formaContratacao"
          class="col-12"
          :options="opcoesForma"
          type="radio"
          inline
          aria-label="Forma de contratação"
        />
        <SelectPesquisavel
          v-model="form.modalidadeId"
          class="col-12 col-md-4"
          :opcoes="opcoesApoio(modalidades.data.value, [form.modalidadeId])"
          :rotulo="form.formaContratacao === 'LICITACAO' ? 'Modalidade *' : 'Modalidade'"
        />
        <q-input
          v-model="form.numeroLicitacao"
          class="col-12 col-md-4"
          label="Nº da licitação / dispensa / inexigibilidade"
          outlined
          dense
          maxlength="30"
        />
        <SelectPesquisavel
          v-model="form.dispositivoLegalId"
          class="col-12 col-md-4"
          :opcoes="opcoesApoio(dispositivos.data.value, [form.dispositivoLegalId])"
          rotulo="Dispositivo legal"
        />
        <p v-if="erros.modalidadeId" class="col-12 texto-alerta erro-campo">{{ erros.modalidadeId }}</p>
      </div>
    </fieldset>

    <fieldset class="bloco">
      <legend>Datas e vigência</legend>
      <div class="row q-col-gutter-md">
        <q-input v-model="form.dataAssinatura" class="col-6 col-md-3" type="date" stack-label label="Assinatura" outlined dense />
        <q-input
          v-model="form.dataPublicacao"
          class="col-6 col-md-3"
          type="date"
          stack-label
          label="Publicação no DOE/PNCP"
          outlined
          dense
          :error="!!erros.dataPublicacao"
          :error-message="erros.dataPublicacao"
        />
        <q-input
          v-model="form.dataInicioVigencia"
          class="col-6 col-md-3"
          type="date"
          stack-label
          label="Início da vigência *"
          outlined
          dense
          :error="!!erros.dataInicioVigencia"
          :error-message="erros.dataInicioVigencia"
        />
        <div class="col-6 col-md-3 row q-col-gutter-sm items-start">
          <q-input
            v-model.number="form.prazoVigencia"
            class="col-6"
            type="number"
            label="Prazo *"
            outlined
            dense
            :error="!!erros.prazoVigencia"
            :error-message="erros.prazoVigencia"
          />
          <q-option-group
            v-model="form.unidadePrazo"
            class="col-6"
            :options="[
              { value: 'MESES', label: 'meses' },
              { value: 'DIAS', label: 'dias' },
            ]"
            type="radio"
            aria-label="Prazo em"
          />
        </div>
        <div class="col-12 data-final" aria-live="polite">
          <q-icon name="sym_r_event_available" class="icone-interface" size="20px" />
          <span v-if="dataFinal">Vigência até <strong>{{ formatarData(dataFinal) }}</strong></span>
          <span v-else class="texto-secundario">Informe início e prazo para ver a data final</span>
        </div>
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
        :label="ata ? 'Salvar alterações' : 'Salvar ARP'"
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
.data-final { display: flex; align-items: center; gap: 0.4rem; }
</style>
