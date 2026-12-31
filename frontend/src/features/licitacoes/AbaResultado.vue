<script setup lang="ts">
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { useOrdenacao } from '../../componentes/ordenacao'
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { formatarDocumento, useFornecedores } from '../contratos/contratos'
import DialogoFornecedor from '../contratos/DialogoFornecedor.vue'
import { useAcesso, useAdministradorGeral } from '../inicio/usuario'
import { formatarData, formatarMoeda, formatarPrecoUnitario, hojeIso } from '../receita/formato'
import {
  type ItemProcesso,
  percentualEconomia,
  PORTES,
  encerrado,
  type Processo,
  rotulos,
  SITUACOES_ITEM,
  type SituacaoItem,
  useAcaoProcesso,
} from './licitacoes'

/** Resultado por item: vencedor, preço homologado ou item deserto/fracassado/cancelado. */
const props = defineProps<{ processo: Processo }>()
const acao = useAcaoProcesso(() => props.processo.resumo.id)
const pode = useAcesso('licitacoes')
const geral = useAdministradorGeral()
const fornecedores = useFornecedores('', true)

const fases = ['PREPARATORIA', 'DIVULGACAO']
const liberado = computed(
  () =>
    !fases.includes(props.processo.resumo.fase) &&
    (props.processo.resumo.situacao === 'EM_ANDAMENTO' || (geral.value && encerrado(props.processo))),
)
const editavel = computed(() => pode.editar.value && liberado.value)

const dialogo = ref(false)
const novoFornecedor = ref(false)
const item = ref<ItemProcesso | null>(null)
const erro = ref<string | null>(null)
const form = reactive<{
  situacao: SituacaoItem
  fornecedorId: number | null
  porteFornecedor: number
  quantidadeHomologada: number | null
  valorUnitarioHomologado: number | null
  dataResultado: string
}>({ situacao: 'HOMOLOGADO', fornecedorId: null, porteFornecedor: 3, quantidadeHomologada: null, valorUnitarioHomologado: null, dataResultado: hojeIso() })

const opcoesFornecedor = computed(() =>
  (fornecedores.data.value ?? []).map((f) => ({ value: f.id, label: `${f.nome} (${formatarDocumento(f.documento)})` })),
)
const opcoesPorte = Object.entries(PORTES).map(([v, l]) => ({ value: Number(v), label: l }))

function abrir(i: ItemProcesso) {
  item.value = i
  Object.assign(form, {
    situacao: i.situacao === 'EM_ANDAMENTO' ? 'HOMOLOGADO' : i.situacao,
    fornecedorId: i.fornecedor?.id ?? null,
    porteFornecedor: i.porteFornecedor ?? 3,
    quantidadeHomologada: i.quantidadeHomologada ?? i.quantidade,
    valorUnitarioHomologado: i.valorUnitarioHomologado,
    dataResultado: i.dataResultado ?? hojeIso(),
  })
  erro.value = null
  dialogo.value = true
}

async function gravar() {
  erro.value = null
  try {
    await acao.mutateAsync({ metodo: 'PUT', caminho: `/itens/${item.value!.id}/resultado`, versao: item.value!.versao, corpo: form })
    dialogo.value = false
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
  }
}

const estimado = computed(() =>
  props.processo.itens.filter((i) => i.situacao === 'HOMOLOGADO').reduce((s, i) => s + (i.valorTotalEstimado ?? 0), 0),
)
const homologado = computed(() => props.processo.itens.reduce((s, i) => s + (i.valorTotalHomologado ?? 0), 0))

const { linhas: itensOrdenados, ordenacao } = useOrdenacao(() => props.processo.itens, {
  item: (i) => i.numeroItem,
  situacao: (i) => SITUACOES_ITEM[i.situacao],
  fornecedor: (i) => i.fornecedor?.nome,
  quantidade: (i) => i.quantidadeHomologada ?? i.quantidade,
  estimado: (i) => i.valorUnitarioEstimado,
  homologado: (i) => i.valorUnitarioHomologado,
  total: (i) => i.valorTotalHomologado,
  pncp: (i) => i.pncpResultadoEnviado,
})
</script>

<template>
  <div class="q-gutter-y-md">
    <p v-if="!liberado && processo.resumo.situacao === 'EM_ANDAMENTO'" class="texto-secundario">
      O resultado é registrado depois da divulgação, a partir da fase de propostas.
    </p>
    <div v-if="homologado" class="resumo bg-creme">
      <div><span class="texto-secundario">Estimado (itens homologados)</span> {{ formatarMoeda(estimado) }}</div>
      <div><span class="texto-secundario">Homologado</span> <strong>{{ formatarMoeda(homologado) }}</strong></div>
      <div><span class="texto-secundario">Economia</span> {{ formatarMoeda(estimado - homologado) }} ({{ percentualEconomia(estimado, homologado).toLocaleString('pt-BR') }}%)</div>
    </div>

    <q-markup-table flat bordered dense class="tabela-grp">
      <thead>
        <tr>
          <ThOrdenavel :ordenacao="ordenacao" chave="item">Item</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="situacao">Situação</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="fornecedor">Fornecedor</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="quantidade" alinhar="right">Qtde</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="estimado" alinhar="right">Estimado un.</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="homologado" alinhar="right">Homologado un.</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="total" alinhar="right">Total homologado</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="pncp">PNCP</ThOrdenavel>
          <th v-if="editavel" />
        </tr>
      </thead>
      <tbody>
        <tr v-for="i in itensOrdenados" :key="i.id">
          <td class="quebra">{{ i.numeroItem }} · {{ i.descricao }}</td>
          <td>
            {{ SITUACOES_ITEM[i.situacao] }}
            <div v-if="i.dataResultado" class="texto-secundario">{{ formatarData(i.dataResultado) }}</div>
          </td>
          <td class="quebra">
            <template v-if="i.fornecedor">
              {{ i.fornecedor.nome }}
              <div class="texto-secundario codigo">{{ formatarDocumento(i.fornecedor.documento) }} · {{ PORTES[i.porteFornecedor ?? 5] }}</div>
            </template>
          </td>
          <td class="text-right">{{ (i.quantidadeHomologada ?? i.quantidade).toLocaleString('pt-BR') }}</td>
          <td class="text-right codigo">{{ i.valorUnitarioEstimado != null ? formatarPrecoUnitario(i.valorUnitarioEstimado) : '—' }}</td>
          <td class="text-right codigo">{{ i.valorUnitarioHomologado != null ? formatarPrecoUnitario(i.valorUnitarioHomologado) : '—' }}</td>
          <td class="text-right codigo">{{ i.valorTotalHomologado != null ? formatarMoeda(i.valorTotalHomologado) : '—' }}</td>
          <td>{{ i.pncpResultadoEnviado ? 'enviado' : '' }}</td>
          <td v-if="editavel" class="text-right">
            <q-btn flat dense no-caps color="primary" icon="sym_r_edit" label="Resultado" @click="abrir(i)" />
          </td>
        </tr>
      </tbody>
    </q-markup-table>

    <q-dialog v-model="dialogo">
      <q-card style="min-width: min(720px, 95vw)">
        <q-card-section>
          <div class="text-h6">Resultado do item {{ item?.numeroItem }}</div>
          <div class="texto-secundario">{{ item?.descricao }}</div>
        </q-card-section>
        <q-card-section>
          <div class="row q-col-gutter-sm">
            <q-select
              v-model="form.situacao"
              class="col-12 col-md-6"
              :options="rotulos(SITUACOES_ITEM).filter((o) => o.value !== 'EM_ANDAMENTO')"
              label="Situação *"
              emit-value
              map-options
              outlined
              dense
            />
            <q-input v-model="form.dataResultado" class="col-12 col-md-6" type="date" stack-label label="Data do resultado *" outlined dense />
            <template v-if="form.situacao === 'HOMOLOGADO'">
              <SelectPesquisavel v-model="form.fornecedorId" class="col-12 col-md-9" :opcoes="opcoesFornecedor" rotulo="Fornecedor vencedor *" />
              <div class="col-12 col-md-3 row items-center">
                <q-btn flat dense no-caps color="primary" icon="sym_r_add" label="Novo fornecedor" @click="novoFornecedor = true" />
              </div>
              <q-select v-model="form.porteFornecedor" class="col-12 col-md-4" :options="opcoesPorte" label="Porte" emit-value map-options outlined dense />
              <q-input v-model.number="form.quantidadeHomologada" class="col-6 col-md-4" type="number" step="any" label="Quantidade homologada *" outlined dense />
              <q-input v-model.number="form.valorUnitarioHomologado" class="col-6 col-md-4" type="number" step="0.0001" label="Valor unitário homologado *" outlined dense />
            </template>
          </div>
          <p v-if="erro" role="alert" class="texto-alerta q-mt-sm">{{ erro }}</p>
        </q-card-section>
        <q-card-actions align="right">
          <q-btn v-close-popup outline color="primary" label="Cancelar" />
          <q-btn unelevated color="primary" label="Salvar" :loading="acao.isPending.value" @click="gravar" />
        </q-card-actions>
      </q-card>
    </q-dialog>
    <DialogoFornecedor v-model="novoFornecedor" @salvo="(f) => (form.fornecedorId = f.id)" />
  </div>
</template>

<style scoped>
.quebra { white-space: normal; min-width: 180px; }
.resumo {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem 2rem;
  padding: 0.75rem 1rem;
  border-radius: 8px;
  border-left: 4px solid var(--grp-interface);
}
</style>
