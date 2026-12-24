<script setup lang="ts">
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { opcoesApoio, useItensApoio } from '../contratos/contratos'
import { useAcesso } from '../inicio/usuario'
import { formatarMoeda } from '../receita/formato'
import {
  type Ata,
  type DadosItemAta,
  formatarPrecoUnitario,
  formatarQuantidade,
  type ItemAta,
  lerNumero,
  numeroParaTexto,
  useExcluirItemAta,
  useItensAta,
  useSalvarItemAta,
} from './atas'

const props = defineProps<{ ata: Ata }>()
const $q = useQuasar()

const lista = useItensAta(() => props.ata.id)
const unidades = useItensApoio('UNIDADE_FORNECIMENTO')
const salvar = useSalvarItemAta(() => props.ata.id)
const excluir = useExcluirItemAta()
const podeExcluir = useAcesso('atas').completo

const totais = computed(() => {
  const itens = lista.data.value ?? []
  const registrado = itens.reduce((s, i) => s + i.valorTotal, 0)
  const pedido = itens.reduce((s, i) => s + Math.round(i.quantidadePedida * i.valorUnitario * 100) / 100, 0)
  return { registrado, pedido, saldo: registrado - pedido }
})

const opcoesFornecedor = computed(() => props.ata.fornecedores.map((f) => ({ value: f.id, label: f.nome })))

// ---------- diálogo de inclusão/alteração ----------
const aberto = ref(false)
const editando = ref<ItemAta | null>(null)
const form = reactive<DadosItemAta>(vazio())
const quantidadeTexto = ref('')
const valorTexto = ref('')
const erros = ref<Record<string, string>>({})
const erroGeral = ref<string | null>(null)

function vazio(): DadosItemAta {
  return {
    fornecedorId: props.ata.fornecedores.length === 1 ? props.ata.fornecedores[0]!.id : null,
    codigoSiafisico: '',
    descricao: '',
    especificacao: '',
    unidadeFornecimentoId: null,
    marca: null,
    quantidade: null,
    valorUnitario: null,
  }
}

function novo() {
  editando.value = null
  Object.assign(form, vazio())
  quantidadeTexto.value = ''
  valorTexto.value = ''
  erros.value = {}
  erroGeral.value = null
  aberto.value = true
}

function alterar(i: ItemAta) {
  editando.value = i
  Object.assign(form, {
    fornecedorId: i.fornecedor.id,
    codigoSiafisico: i.codigoSiafisico,
    descricao: i.descricao,
    especificacao: i.especificacao,
    unidadeFornecimentoId: i.unidadeFornecimento.id,
    marca: i.marca,
    quantidade: i.quantidade,
    valorUnitario: i.valorUnitario,
  })
  quantidadeTexto.value = numeroParaTexto(i.quantidade, 3)
  valorTexto.value = numeroParaTexto(i.valorUnitario, 4)
  erros.value = {}
  erroGeral.value = null
  aberto.value = true
}

const totalPrevia = computed(() => {
  const q = lerNumero(quantidadeTexto.value, 3)
  const v = lerNumero(valorTexto.value, 4)
  return Number.isNaN(q) || Number.isNaN(v) ? null : Math.round(q * v * 100) / 100
})

async function enviar() {
  const e: Record<string, string> = {}
  if (!form.fornecedorId) e.fornecedorId = 'Informe o fornecedor'
  if (!form.codigoSiafisico.trim()) e.codigoSiafisico = 'Informe o código'
  if (!form.descricao.trim()) e.descricao = 'Informe a descrição'
  if (!form.especificacao.trim()) e.especificacao = 'Informe a especificação'
  if (!form.unidadeFornecimentoId) e.unidadeFornecimentoId = 'Informe a unidade'
  const q = lerNumero(quantidadeTexto.value, 3)
  if (Number.isNaN(q) || q <= 0) e.quantidade = 'Quantidade maior que zero (até 3 casas)'
  else form.quantidade = q
  const v = lerNumero(valorTexto.value, 4)
  if (Number.isNaN(v) || v <= 0) e.valorUnitario = 'Valor maior que zero (até 4 casas)'
  else form.valorUnitario = v
  erros.value = e
  erroGeral.value = null
  if (Object.keys(e).length) return
  try {
    await salvar.mutateAsync({ id: editando.value?.id ?? null, versao: editando.value?.versao ?? null, dados: { ...form } })
    aberto.value = false
  } catch (err) {
    erroGeral.value = err instanceof ErroApi ? err.message : 'Não foi possível salvar. Tente novamente.'
    if (err instanceof ErroApi) erros.value = { ...err.campos }
  }
}

function confirmarExclusao(i: ItemAta) {
  $q.dialog({
    title: 'Excluir item?',
    message: `“${i.descricao}${i.marca ? ` (${i.marca})` : ''}” será retirado da ARP.`,
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(() =>
    excluir.mutateAsync(i.id).catch((err) =>
      $q.notify({ type: 'negative', message: err instanceof ErroApi ? err.message : 'Não foi possível excluir.' }),
    ),
  )
}

const colunas = colunasOrdenaveis([
  { name: 'codigo', label: 'Cód. item', field: 'codigoSiafisico', align: 'left' as const },
  { name: 'descricao', label: 'Descrição / marca', field: 'descricao', align: 'left' as const },
  { name: 'fornecedor', label: 'Fornecedor', field: (i: ItemAta) => i.fornecedor.nome, align: 'left' as const },
  { name: 'unidade', label: 'Unid. forn.', field: (i: ItemAta) => i.unidadeFornecimento.descricao, align: 'left' as const },
  { name: 'quantidade', label: 'Quantidade', field: 'quantidade', align: 'right' as const },
  { name: 'unitario', label: 'Valor unitário', field: 'valorUnitario', align: 'right' as const },
  { name: 'total', label: 'Valor total', field: 'valorTotal', align: 'right' as const },
  { name: 'saldo', label: 'Saldo', field: 'saldo', align: 'right' as const },
  { name: 'acoes', label: 'Ações', field: 'id', align: 'right' as const, headerClasses: 'sr-only' },
])
</script>

<template>
  <div class="q-gutter-y-md">
    <div class="row items-center justify-between">
      <dl class="resumo">
        <div><dt>Valor registrado</dt><dd class="codigo">{{ formatarMoeda(totais.registrado) }}</dd></div>
        <div><dt>Já pedido</dt><dd class="codigo">{{ formatarMoeda(totais.pedido) }}</dd></div>
        <div><dt>Saldo</dt><dd class="codigo"><strong>{{ formatarMoeda(totais.saldo) }}</strong></dd></div>
      </dl>
      <q-btn unelevated color="primary" icon="sym_r_add" label="Novo item da ARP" @click="novo" />
    </div>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="(lista.data.value ?? []).length === 0" class="texto-secundario">
      Nenhum item registrado. Use “Novo item da ARP” para incluir os itens e preços registrados.
    </p>
    <q-table
      v-else
      class="tabela-grp"
      flat
      bordered
      dense
      :rows="lista.data.value ?? []"
      :columns="colunas"
      row-key="id"
      :pagination="{ rowsPerPage: 0 }"
      hide-bottom
    >
      <template #body="{ row: i }: { row: ItemAta }">
        <q-tr>
          <q-td class="codigo">{{ i.codigoSiafisico }}</q-td>
          <q-td class="quebra">
            {{ i.descricao }}
            <div v-if="i.marca" class="texto-secundario pequeno">{{ i.marca }}</div>
          </q-td>
          <q-td class="quebra pequeno">{{ i.fornecedor.nome }}</q-td>
          <q-td>{{ i.unidadeFornecimento.descricao }}</q-td>
          <q-td class="text-right codigo">{{ formatarQuantidade(i.quantidade) }}</q-td>
          <q-td class="text-right codigo">{{ formatarPrecoUnitario(i.valorUnitario) }}</q-td>
          <q-td class="text-right codigo">{{ formatarMoeda(i.valorTotal) }}</q-td>
          <q-td class="text-right codigo" :class="{ 'texto-alerta': i.saldo === 0 }">{{ formatarQuantidade(i.saldo) }}</q-td>
          <q-td class="text-right">
            <q-btn flat dense round color="primary" icon="sym_r_edit" :aria-label="`Alterar ${i.descricao}`" @click="alterar(i)" />
            <q-btn
              v-if="podeExcluir && i.quantidadePedida === 0"
              flat
              dense
              round
              color="primary"
              icon="sym_r_delete"
              :aria-label="`Excluir ${i.descricao}`"
              @click="confirmarExclusao(i)"
            />
          </q-td>
        </q-tr>
      </template>
    </q-table>

    <q-dialog v-model="aberto">
      <q-card class="dialogo">
        <q-form novalidate @submit.prevent="enviar">
          <q-card-section>
            <h2 class="titulo-dialogo">{{ editando ? 'Alterar item da ARP' : 'Novo item da ARP' }}</h2>
          </q-card-section>
          <q-card-section class="row q-col-gutter-md">
            <q-select
              v-model="form.fornecedorId"
              class="col-12"
              :options="opcoesFornecedor"
              label="Fornecedor *"
              emit-value
              map-options
              outlined
              dense
              :error="!!erros.fornecedorId"
              :error-message="erros.fornecedorId"
            />
            <q-input
              v-model="form.codigoSiafisico"
              class="col-12 col-md-4"
              label="Código Siafisico *"
              hint="Código do item no catálogo BEC"
              outlined
              dense
              maxlength="20"
              :error="!!erros.codigoSiafisico"
              :error-message="erros.codigoSiafisico"
            />
            <q-input
              v-model="form.descricao"
              class="col-12 col-md-8"
              label="Descrição ou resumo *"
              outlined
              dense
              maxlength="300"
              :error="!!erros.descricao"
              :error-message="erros.descricao"
            />
            <q-input
              v-model="form.especificacao"
              class="col-12"
              label="Especificação *"
              type="textarea"
              autogrow
              outlined
              dense
              maxlength="4000"
              :error="!!erros.especificacao"
              :error-message="erros.especificacao"
            />
            <q-select
              v-model="form.unidadeFornecimentoId"
              class="col-12 col-md-4"
              :options="opcoesApoio(unidades.data.value, [form.unidadeFornecimentoId])"
              label="Unidade de fornecimento *"
              emit-value
              map-options
              outlined
              dense
              :error="!!erros.unidadeFornecimentoId"
              :error-message="erros.unidadeFornecimentoId"
            />
            <q-input v-model="form.marca" class="col-12 col-md-8" label="Marca" outlined dense maxlength="200" />
            <q-input
              v-model="quantidadeTexto"
              class="col-6 col-md-4"
              label="Quantidade *"
              inputmode="decimal"
              outlined
              dense
              :error="!!erros.quantidade"
              :error-message="erros.quantidade"
            />
            <q-input
              v-model="valorTexto"
              class="col-6 col-md-4"
              label="Valor unitário (R$) *"
              placeholder="0,00"
              inputmode="decimal"
              outlined
              dense
              :error="!!erros.valorUnitario"
              :error-message="erros.valorUnitario"
            />
            <div class="col-12 col-md-4 total-previa" aria-live="polite">
              <span class="texto-secundario">Valor total</span>
              <strong class="codigo">{{ totalPrevia == null ? '—' : formatarMoeda(totalPrevia) }}</strong>
            </div>
            <p v-if="editando && editando.quantidadePedida > 0" class="col-12 texto-secundario q-mb-none">
              Já foram pedidos {{ formatarQuantidade(editando.quantidadePedida) }}: a quantidade não pode ficar menor que isso.
            </p>
            <p v-if="erroGeral" role="alert" class="col-12 aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erroGeral }}</p>
          </q-card-section>
          <q-card-actions align="right">
            <q-btn outline color="primary" label="Cancelar" v-close-popup />
            <q-btn type="submit" unelevated color="primary" icon="sym_r_save" label="Salvar" :loading="salvar.isPending.value" />
          </q-card-actions>
        </q-form>
      </q-card>
    </q-dialog>
  </div>
</template>

<style scoped>
.resumo { display: flex; gap: 2rem; margin: 0; }
.resumo dt { font-size: 0.8rem; color: var(--grp-texto-secundario); }
.resumo dd { margin: 0; font-size: 1.05rem; }
.pequeno { font-size: 0.78rem; }
.quebra { white-space: normal; min-width: 160px; }
.dialogo { width: 760px; max-width: 95vw; }
.total-previa { display: flex; flex-direction: column; justify-content: center; }
</style>
