<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { useRegistroAberto } from '../../api/registroAberto'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { useClassificacoesDespesa } from '../orcamento/orcamento'
import { opcoes, useUnidadesGestoras } from '../receita/arrecadacao'
import { formatarData, hojeIso, lerValor, MESES } from '../receita/formato'
import { useNumeroRegra } from '../tabelas/regras'
import {
  calcularDataFinal,
  type Contrato,
  type DadosContrato,
  dadosDoContrato,
  FORMAS_CONTRATACAO,
  type FormaContratacao,
  formatarDocumento,
  MASCARA_PROCESSO,
  opcoesApoio,
  PADRAO_PROCESSO,
  SITUACOES_CONTRATO,
  type SituacaoContrato,
  useFornecedores,
  useItensApoio,
  useSalvarContrato,
} from './contratos'
import DialogoFornecedor from './DialogoFornecedor.vue'

/** Sem "contrato": inclusão. Com "contrato": alteração dos dados principais. */
const props = defineProps<{ contrato?: Contrato | null; inicial?: Partial<DadosContrato> | null }>()
const emit = defineEmits<{ salvo: [contrato: Contrato]; cancelar: [] }>()

const unidades = useUnidadesGestoras('contratos')
const fornecedores = useFornecedores('', false)
const naturezas = useClassificacoesDespesa('NATUREZA')
const classificacoes = useItensApoio('CLASSIFICACAO')
const modalidades = useItensApoio('MODALIDADE')
const fundamentacoes = useItensApoio('FUNDAMENTACAO')
const dispositivos = useItensApoio('DISPOSITIVO_LEGAL')
const centros = useItensApoio('CENTRO_CUSTO')
const indices = useItensApoio('INDICE_REAJUSTE')
const garantias = useItensApoio('MODALIDADE_GARANTIA')
const salvar = useSalvarContrato()

function vazio(): DadosContrato {
  return {
    unidadeGestoraId: null,
    numero: null,
    ano: new Date().getFullYear(),
    // Vindo de um processo de contratação (Planejamento e Licitações), o processo já vem preenchido.
    processoAdministrativo: new URLSearchParams(window.location.search).get('processo') ?? '',
    situacao: 'EM_EXECUCAO',
    objeto: '',
    justificativa: null,
    naturezaDespesaId: null,
    classificacaoId: null,
    rateioCentrosCusto: false,
    formaContratacao: 'LICITACAO',
    modalidadeId: null,
    numeroLicitacao: null,
    fundamentacaoId: null,
    dispositivoLegalId: null,
    valorOriginal: null,
    assinadoPor: null,
    dataAssinatura: null,
    dataPublicacao: null,
    dataInicioVigencia: null,
    dataOrdemServico: null,
    prazoVigencia: 12,
    unidadePrazo: 'MESES',
    comReajuste: false,
    indiceReajusteId: null,
    mesReajuste: null,
    dataReajuste: null,
    reforma: false,
    comGarantia: false,
    garantiaPercentual: null,
    garantiaModalidadeId: null,
    garantiaDataRecebimento: null,
    garantiaDataValidade: null,
    garantiaComDevolucao: false,
    garantiaDataDevolucao: null,
    fornecedorIds: [],
    centroCustoIds: [],
  }
}

const form = reactive<DadosContrato>(
  props.contrato ? dadosDoContrato(props.contrato) : { ...vazio(), ...(props.inicial ?? {}) },
)
const textoValor = () => form.valorOriginal?.toLocaleString('pt-BR', { minimumFractionDigits: 2 }) ?? ''
const textoPercentual = () => (form.garantiaPercentual != null ? String(form.garantiaPercentual).replace('.', ',') : '')
const valorTexto = ref(textoValor())
const percentualTexto = ref(textoPercentual())
const erros = ref<Record<string, string>>({})
const erroGeral = ref<string | null>(null)
const novoFornecedor = ref(false)

const aberto = useRegistroAberto({
  registro: () => props.contrato,
  versao: (c) => c.versao,
  dados: dadosDoContrato,
  preencher: (c) => {
    Object.assign(form, dadosDoContrato(c))
    valorTexto.value = textoValor()
    percentualTexto.value = textoPercentual()
  },
  estado: () => [form, valorTexto.value, percentualTexto.value],
})

/** Garantia acima do limite da lei na data do contrato: só aviso, porque a lei admite o maior com justificativa. */
const dataContrato = computed(() => form.dataAssinatura || form.dataInicioVigencia || hojeIso())
const garantiaMaxima = useNumeroRegra('CONTRATO_GARANTIA_MAXIMA', dataContrato)
const garantiaJustificada = useNumeroRegra('CONTRATO_GARANTIA_MAXIMA_JUSTIFICADA', dataContrato)
const avisoGarantia = computed(() => {
  const p = lerValor(percentualTexto.value)
  const [maxima, justificada] = [garantiaMaxima.value, garantiaJustificada.value]
  if (!form.comGarantia || Number.isNaN(p) || maxima == null || justificada == null || p <= maxima) return null
  const n = (v: number) => `${v.toLocaleString('pt-BR')}%`
  return p <= justificada
    ? `Acima de ${n(maxima)}, a garantia exige justificativa no processo (até ${n(justificada)}, art. 98 da Lei 14.133/2021).`
    : `A garantia passa de ${n(justificada)}, o maior percentual do art. 98 da Lei 14.133/2021. Confira o contrato.`
})

const dataFinal = computed(() => calcularDataFinal(form.dataInicioVigencia, form.prazoVigencia, form.unidadePrazo))

/** UGs liberadas para Contratos; na alteração, a UG atual do contrato continua na lista mesmo se não estiver mais. */
const opcoesUg = computed(() => {
  const lista = [...(unidades.data.value ?? [])]
  const atual = props.contrato?.unidadeGestora
  if (atual && !lista.some((u) => u.id === atual.id)) lista.push(atual)
  return opcoes(lista, (u) => u.nome)
})
const opcoesNatureza = computed(() => opcoes(naturezas.data.value, (n) => n.descricao))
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
const opcoesSituacao = (Object.keys(SITUACOES_CONTRATO) as SituacaoContrato[]).map((s) => ({
  value: s,
  label: SITUACOES_CONTRATO[s],
}))
const opcoesForma = (Object.keys(FORMAS_CONTRATACAO) as FormaContratacao[]).map((f) => ({
  value: f,
  label: FORMAS_CONTRATACAO[f],
}))
const opcoesMes = MESES.map((m, i) => ({ value: i + 1, label: m }))

function fornecedorCriado(id: number) {
  if (!form.fornecedorIds.includes(id)) form.fornecedorIds.push(id)
}

function validar(): boolean {
  const e: Record<string, string> = {}
  if (!form.unidadeGestoraId) e.unidadeGestoraId = 'Informe a Unidade Gestora'
  if (!form.numero || form.numero < 1) e.numero = 'Informe o número'
  if (!form.ano || form.ano < 1990 || form.ano > 2100) e.ano = 'Ano inválido'
  if (!form.processoAdministrativo.trim()) e.processoAdministrativo = 'Informe o processo administrativo'
  else if (!PADRAO_PROCESSO.test(form.processoAdministrativo.trim()))
    e.processoAdministrativo = 'Use o formato AAAA/NNNNNNN (ex.: 2026/0014587)'
  if (!form.objeto.trim()) e.objeto = 'Informe o objeto'
  if (form.fornecedorIds.length === 0) e.fornecedorIds = 'Informe ao menos um fornecedor'
  if (form.formaContratacao === 'LICITACAO' && !form.modalidadeId) e.modalidadeId = 'Informe a modalidade'
  const valor = lerValor(valorTexto.value)
  if (Number.isNaN(valor)) e.valorOriginal = 'Informe o valor (ex.: 1.234,56)'
  else form.valorOriginal = valor
  const hoje = hojeIso()
  if (!form.dataInicioVigencia) e.dataInicioVigencia = 'Informe o início da vigência'
  else if (form.dataInicioVigencia > hoje) e.dataInicioVigencia = 'Não pode ser data futura'
  if (form.dataAssinatura && form.dataAssinatura > hoje) e.dataAssinatura = 'Não pode ser data futura'
  if (form.dataPublicacao && form.dataPublicacao > hoje) e.dataPublicacao = 'Não pode ser data futura'
  if (!form.prazoVigencia || form.prazoVigencia < 1) e.prazoVigencia = 'Informe o prazo'
  if (form.dataAssinatura && form.dataPublicacao && form.dataPublicacao < form.dataAssinatura)
    e.dataPublicacao = 'Não pode ser anterior à assinatura'
  if (form.comReajuste) {
    if (!form.indiceReajusteId) e.indiceReajusteId = 'Informe o índice'
    if (!form.mesReajuste) e.mesReajuste = 'Informe o mês'
  }
  if (form.comGarantia) {
    const p = lerValor(percentualTexto.value)
    if (Number.isNaN(p) || p <= 0 || p > 100) e.garantiaPercentual = 'Percentual entre 0,01 e 100'
    else form.garantiaPercentual = p
    if (!form.garantiaModalidadeId) e.garantiaModalidadeId = 'Informe a modalidade'
    if (form.garantiaComDevolucao && form.garantiaDataRecebimento && form.garantiaDataDevolucao && form.garantiaDataDevolucao < form.garantiaDataRecebimento)
      e.garantiaDataDevolucao = 'Não pode ser anterior ao recebimento'
  }
  if (form.comGarantia && form.garantiaDataRecebimento && form.garantiaDataValidade && form.garantiaDataValidade < form.garantiaDataRecebimento)
    e.garantiaDataValidade = 'Não pode ser anterior ao recebimento'
  if (form.rateioCentrosCusto && form.centroCustoIds.length < 2)
    e.centroCustoIds = 'Para ratear, informe ao menos dois centros de custo'
  erros.value = e
  return Object.keys(e).length === 0
}

async function enviar() {
  erroGeral.value = null
  if (!validar()) {
    erroGeral.value = 'Há campos inválidos ou não preenchidos. Confira os campos marcados.'
    return
  }
  const dados: DadosContrato = {
    ...form,
    processoAdministrativo: form.processoAdministrativo.trim(),
    objeto: form.objeto.trim(),
    modalidadeId: form.modalidadeId,
    garantiaPercentual: form.comGarantia ? form.garantiaPercentual : null,
    garantiaDataDevolucao: form.garantiaComDevolucao ? form.garantiaDataDevolucao : null,
  }
  try {
    const salvo = await salvar.mutateAsync({ id: props.contrato?.id ?? null, versao: aberto.versao.value, dados })
    if (props.contrato) aberto.gravado(salvo)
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
      <legend>Identificação</legend>
      <div class="row q-col-gutter-md">
        <SelectPesquisavel
          v-model="form.unidadeGestoraId"
          class="col-12 col-md-6"
          :opcoes="opcoesUg"
          rotulo="Unidade Gestora *"
        />
        <q-input
          v-model.number="form.numero"
          class="col-6 col-md-3"
          label="Número do contrato *"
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
          v-model="form.processoAdministrativo"
          class="col-12 col-md-4"
          label="Processo administrativo *"
          :mask="MASCARA_PROCESSO"
          hint="Ano/número: 2026/0014587"
          outlined
          dense
          :error="!!erros.processoAdministrativo"
          :error-message="erros.processoAdministrativo"
        />
        <q-select
          v-model="form.situacao"
          class="col-12 col-md-4"
          :options="opcoesSituacao"
          label="Status do contrato *"
          emit-value
          map-options
          outlined
          dense
        />
        <SelectPesquisavel
          v-model="form.classificacaoId"
          class="col-12 col-md-4"
          :opcoes="opcoesApoio(classificacoes.data.value, [form.classificacaoId])"
          rotulo="Classificação da despesa"
        />
        <SelectPesquisavel
          v-model="form.naturezaDespesaId"
          class="col-12 col-md-4"
          :opcoes="opcoesNatureza"
          rotulo="Natureza de despesa"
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
            hint="Pode haver mais de um (ex.: locação com dois proprietários)"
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
          :error="!!erros.centroCustoIds"
          :error-message="erros.centroCustoIds"
        >
          <template #no-option>
            <q-item>
              <q-item-section class="texto-secundario">
                Nenhum centro de custo cadastrado (Contratos › Cadastros › Centros de custo)
              </q-item-section>
            </q-item>
          </template>
        </q-select>
        <q-checkbox v-model="form.rateioCentrosCusto" class="col-12 col-md-4" label="Valores com rateio entre centros de custo" />
      </div>
    </fieldset>

    <fieldset class="bloco">
      <legend>Contratação</legend>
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
        <p v-if="erros.modalidadeId" class="col-12 texto-alerta erro-campo">{{ erros.modalidadeId }}</p>
        <SelectPesquisavel
          v-model="form.fundamentacaoId"
          class="col-12 col-md-6"
          :opcoes="opcoesApoio(fundamentacoes.data.value, [form.fundamentacaoId])"
          rotulo="Fundamentação"
        />
        <SelectPesquisavel
          v-model="form.dispositivoLegalId"
          class="col-12 col-md-6"
          :opcoes="opcoesApoio(dispositivos.data.value, [form.dispositivoLegalId])"
          rotulo="Dispositivo legal"
        />
        <q-checkbox v-model="form.reforma" class="col-12" label="Reforma de edifício ou de equipamento (limite próprio de acréscimo, art. 125)" />
      </div>
    </fieldset>

    <fieldset class="bloco">
      <legend>Valor, datas e vigência</legend>
      <div class="row q-col-gutter-md">
        <q-input
          v-model="valorTexto"
          class="col-12 col-md-4"
          label="Valor original (R$) *"
          placeholder="0,00"
          inputmode="decimal"
          outlined
          dense
          :error="!!erros.valorOriginal"
          :error-message="erros.valorOriginal"
        />
        <q-input v-model="form.assinadoPor" class="col-12 col-md-8" label="Assinado por" outlined dense maxlength="200" />
        <q-input
          v-model="form.dataAssinatura"
          class="col-6 col-md-3"
          type="date"
          stack-label
          label="Assinatura"
          :max="hojeIso()"
          outlined
          dense
          :error="!!erros.dataAssinatura"
          :error-message="erros.dataAssinatura"
        />
        <q-input
          v-model="form.dataPublicacao"
          class="col-6 col-md-3"
          type="date"
          stack-label
          label="Publicação no DOE/PNCP"
          :max="hojeIso()"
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
          :max="hojeIso()"
          outlined
          dense
          :error="!!erros.dataInicioVigencia"
          :error-message="erros.dataInicioVigencia"
        />
        <q-input
          v-model="form.dataOrdemServico"
          class="col-6 col-md-3"
          type="date"
          stack-label
          label="Ordem de serviço"
          outlined
          dense
        />
        <q-input
          v-model.number="form.prazoVigencia"
          class="col-6 col-md-3"
          type="number"
          label="Prazo de vigência *"
          outlined
          dense
          :error="!!erros.prazoVigencia"
          :error-message="erros.prazoVigencia"
        />
        <q-option-group
          v-model="form.unidadePrazo"
          class="col-6 col-md-3"
          :options="[
            { value: 'MESES', label: 'meses' },
            { value: 'DIAS', label: 'dias' },
          ]"
          type="radio"
          inline
          aria-label="Prazo em"
        />
        <div class="col-12 col-md-6 data-final" aria-live="polite">
          <q-icon name="sym_r_event_available" class="icone-interface" size="20px" />
          <span v-if="dataFinal">Vigência até <strong>{{ formatarData(dataFinal) }}</strong></span>
          <span v-else class="texto-secundario">Informe início e prazo para ver a data final</span>
        </div>
      </div>
    </fieldset>

    <fieldset class="bloco">
      <legend>Reajuste e garantia</legend>
      <div class="row q-col-gutter-md">
        <q-checkbox v-model="form.comReajuste" class="col-12" label="Contrato com reajuste" />
        <template v-if="form.comReajuste">
          <SelectPesquisavel
            v-model="form.indiceReajusteId"
            class="col-12 col-md-4"
            :opcoes="opcoesApoio(indices.data.value, [form.indiceReajusteId])"
            rotulo="Índice *"
          />
          <q-select
            v-model="form.mesReajuste"
            class="col-6 col-md-4"
            :options="opcoesMes"
            label="Mês de reajuste *"
            emit-value
            map-options
            outlined
            dense
            :error="!!erros.mesReajuste"
            :error-message="erros.mesReajuste"
          />
          <q-input v-model="form.dataReajuste" class="col-6 col-md-4" type="date" stack-label label="Data de reajuste" outlined dense />
          <p v-if="erros.indiceReajusteId" class="col-12 texto-alerta erro-campo">{{ erros.indiceReajusteId }}</p>
        </template>
        <q-checkbox v-model="form.comGarantia" class="col-12" label="Contrato com garantia" />
        <template v-if="form.comGarantia">
          <q-input
            v-model="percentualTexto"
            class="col-6 col-md-3"
            label="Percentual (%) *"
            inputmode="decimal"
            outlined
            dense
            :error="!!erros.garantiaPercentual"
            :error-message="erros.garantiaPercentual"
          />
          <SelectPesquisavel
            v-model="form.garantiaModalidadeId"
            class="col-12 col-md-3"
            :opcoes="opcoesApoio(garantias.data.value, [form.garantiaModalidadeId])"
            rotulo="Modalidade da garantia *"
          />
          <q-input
            v-model="form.garantiaDataRecebimento"
            class="col-6 col-md-3"
            type="date"
            stack-label
            label="Recebimento"
            outlined
            dense
          />
          <q-input
            v-model="form.garantiaDataValidade"
            class="col-6 col-md-3"
            type="date"
            stack-label
            label="Validade"
            hint="Fim da apólice, da fiança ou do título. Sem a data, o GRP não avisa."
            outlined
            dense
            :error="!!erros.garantiaDataValidade"
            :error-message="erros.garantiaDataValidade"
          />
          <q-checkbox v-model="form.garantiaComDevolucao" class="col-12 col-md-3" label="Garantia com devolução" />
          <q-input
            v-model="form.garantiaDataDevolucao"
            :disable="!form.garantiaComDevolucao"
            class="col-6 col-md-3"
            type="date"
            stack-label
            label="Data da devolução"
            :hint="form.garantiaComDevolucao ? 'Preencha quando a garantia for devolvida.' : undefined"
            outlined
            dense
            :error="!!erros.garantiaDataDevolucao"
            :error-message="erros.garantiaDataDevolucao"
          />
          <p v-if="avisoGarantia" role="status" class="col-12 aviso q-mb-none"><q-icon name="sym_r_info" />{{ avisoGarantia }}</p>
          <p v-if="erros.garantiaModalidadeId" class="col-12 texto-alerta erro-campo">{{ erros.garantiaModalidadeId }}</p>
        </template>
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
        :label="contrato ? 'Salvar alterações' : 'Salvar contrato'"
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
