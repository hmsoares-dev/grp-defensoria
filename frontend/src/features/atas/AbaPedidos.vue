<script setup lang="ts">
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { criarOrdenacao, ordenarLista, useOrdenacao } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { useAcesso } from '../inicio/usuario'
import { formatarData, formatarMoeda, hojeIso } from '../receita/formato'
import {
  type Ata,
  formatarPrecoUnitario,
  formatarQuantidade,
  lerNumero,
  type PedidoAta,
  useExcluirPedido,
  useIncluirPedido,
  useItensAta,
  usePedidosAta,
} from './atas'

const props = defineProps<{ ata: Ata }>()
const $q = useQuasar()

const pedidos = usePedidosAta(() => props.ata.id)
const itens = useItensAta(() => props.ata.id)
const incluir = useIncluirPedido(() => props.ata.id)
const excluir = useExcluirPedido()
const podeExcluir = useAcesso('atas').completo

/** Por que não dá para fazer pedido agora (ou null se dá). */
const bloqueio = computed(() => {
  if (props.ata.situacao === 'ENCERRADA') return 'A ARP está encerrada e não recebe pedidos.'
  if ((itens.data.value ?? []).length === 0) return 'Cadastre os itens da ARP antes de fazer pedidos.'
  return null
})

const totalPedido = computed(() => (pedidos.data.value ?? []).reduce((s, p) => s + p.valorTotal, 0))

// ---------- novo pedido ----------
const aberto = ref(false)
const form = reactive({ dataPedido: hojeIso(), notaEmpenho: '', observacao: '', fornecedorId: null as number | null })
const quantidades = reactive<Record<number, string>>({})
const erroGeral = ref<string | null>(null)
const errosItem = ref<Record<number, string>>({})

const fornecedoresComItens = computed(() => {
  const vistos = new Map<number, string>()
  for (const i of itens.data.value ?? []) vistos.set(i.fornecedor.id, i.fornecedor.nome)
  return [...vistos].map(([value, label]) => ({ value, label }))
})
const itensDoFornecedor = computed(() =>
  (itens.data.value ?? []).filter((i) => i.fornecedor.id === form.fornecedorId),
)
const totalPrevia = computed(() =>
  itensDoFornecedor.value.reduce((s, i) => {
    const q = lerNumero(quantidades[i.id] ?? '', 3)
    return Number.isNaN(q) ? s : s + Math.round(q * i.valorUnitario * 100) / 100
  }, 0),
)

function novo() {
  Object.assign(form, { dataPedido: hojeIso(), notaEmpenho: '', observacao: '' })
  form.fornecedorId = fornecedoresComItens.value.length === 1 ? fornecedoresComItens.value[0]!.value : null
  Object.keys(quantidades).forEach((k) => delete quantidades[Number(k)])
  erroGeral.value = null
  errosItem.value = {}
  aberto.value = true
}

async function enviar() {
  const e: Record<number, string> = {}
  const escolhidos: { itemId: number; quantidade: number }[] = []
  for (const i of itensDoFornecedor.value) {
    const texto = (quantidades[i.id] ?? '').trim()
    if (!texto) continue
    const q = lerNumero(texto, 3)
    if (Number.isNaN(q) || q <= 0) e[i.id] = 'Quantidade inválida'
    else if (q > i.saldo) e[i.id] = `Passa do saldo (${formatarQuantidade(i.saldo)})`
    else escolhidos.push({ itemId: i.id, quantidade: q })
  }
  errosItem.value = e
  erroGeral.value = null
  if (!form.dataPedido) erroGeral.value = 'Informe a data do pedido.'
  else if (form.dataPedido < props.ata.dataInicioVigencia || form.dataPedido > props.ata.dataFinal)
    erroGeral.value = `A data do pedido precisa estar na vigência da ARP (${formatarData(props.ata.dataInicioVigencia)} a ${formatarData(props.ata.dataFinal)}).`
  else if (Object.keys(e).length) erroGeral.value = 'Confira as quantidades marcadas.'
  else if (escolhidos.length === 0) erroGeral.value = 'Informe a quantidade de ao menos um item.'
  if (erroGeral.value) return
  try {
    await incluir.mutateAsync({
      dataPedido: form.dataPedido,
      notaEmpenho: form.notaEmpenho.trim() || null,
      observacao: form.observacao.trim() || null,
      itens: escolhidos,
    })
    aberto.value = false
  } catch (err) {
    erroGeral.value = err instanceof ErroApi ? err.message : 'Não foi possível salvar. Tente novamente.'
  }
}

function confirmarExclusao(p: PedidoAta) {
  $q.dialog({
    title: 'Excluir pedido?',
    message: `O pedido de ${formatarData(p.dataPedido)} (${formatarMoeda(p.valorTotal)}) será apagado e as quantidades voltam ao saldo.`,
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(() => excluir.mutate(p.id))
}

const { linhas: itensParaPedido, ordenacao: ordenacaoItens } = useOrdenacao(() => itensDoFornecedor.value, {
  codigo: (i) => i.codigoSiafisico,
  descricao: (i) => i.descricao,
  unidade: (i) => i.unidadeFornecimento.descricao,
  unitario: (i) => i.valorUnitario,
  saldo: (i) => i.saldo,
})

// Ordenação pelo cabeçalho dos itens de cada pedido (vale para todos os pedidos)
const ordenacaoPedido = criarOrdenacao()
type LinhaPedido = NonNullable<typeof pedidos.data.value>[number]['itens'][number]
const itensDoPedido = (itens: LinhaPedido[]) =>
  ordenarLista(itens, ordenacaoPedido, {
    codigo: (l) => l.codigoSiafisico,
    descricao: (l) => l.descricao,
    marca: (l) => l.marca,
    unidade: (l) => l.unidade,
    quantidade: (l) => l.quantidade,
    unitario: (l) => l.valorUnitario,
    total: (l) => l.valorTotal,
  })
</script>

<template>
  <div class="q-gutter-y-md">
    <div class="row items-center justify-between">
      <p class="q-mb-none">
        <span class="texto-secundario">Total pedido:</span> <strong class="codigo">{{ formatarMoeda(totalPedido) }}</strong>
      </p>
      <div class="column items-end">
        <q-btn unelevated color="primary" icon="sym_r_add_shopping_cart" label="Novo pedido" :disable="!!bloqueio" @click="novo" />
        <span v-if="bloqueio" class="texto-secundario pequeno q-mt-xs">{{ bloqueio }}</span>
      </div>
    </div>

    <p v-if="pedidos.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="(pedidos.data.value ?? []).length === 0" class="texto-secundario">Nenhum pedido feito a esta ARP.</p>
    <q-list v-else bordered separator class="pedidos">
      <q-expansion-item v-for="p in pedidos.data.value" :key="p.id" expand-separator>
        <template #header>
          <q-item-section>
            <q-item-label>
              <strong>{{ formatarData(p.dataPedido) }}</strong>
              <span v-if="p.notaEmpenho" class="q-ml-md">NE <span class="codigo">{{ p.notaEmpenho }}</span></span>
            </q-item-label>
            <q-item-label caption>{{ p.fornecedor.nome }} · {{ p.itens.length }} item(ns) · por {{ p.criadoPor }}</q-item-label>
          </q-item-section>
          <q-item-section side class="codigo">{{ formatarMoeda(p.valorTotal) }}</q-item-section>
        </template>
        <div class="q-pa-md">
          <table class="tabela-simples">
            <thead>
              <tr>
                <ThOrdenavel :ordenacao="ordenacaoPedido" chave="codigo">Cód.</ThOrdenavel>
                <ThOrdenavel :ordenacao="ordenacaoPedido" chave="descricao">Descrição</ThOrdenavel>
                <ThOrdenavel :ordenacao="ordenacaoPedido" chave="marca">Marca</ThOrdenavel>
                <ThOrdenavel :ordenacao="ordenacaoPedido" chave="unidade">Unid.</ThOrdenavel>
                <ThOrdenavel :ordenacao="ordenacaoPedido" chave="quantidade" alinhar="right">Quantidade</ThOrdenavel>
                <ThOrdenavel :ordenacao="ordenacaoPedido" chave="unitario" alinhar="right">Unitário</ThOrdenavel>
                <ThOrdenavel :ordenacao="ordenacaoPedido" chave="total" alinhar="right">Total</ThOrdenavel>
              </tr>
            </thead>
            <tbody>
              <tr v-for="l in itensDoPedido(p.itens)" :key="l.itemId">
                <td class="codigo">{{ l.codigoSiafisico }}</td>
                <td>{{ l.descricao }}</td>
                <td>{{ l.marca ?? '—' }}</td>
                <td>{{ l.unidade }}</td>
                <td class="text-right codigo">{{ formatarQuantidade(l.quantidade) }}</td>
                <td class="text-right codigo">{{ formatarPrecoUnitario(l.valorUnitario) }}</td>
                <td class="text-right codigo">{{ formatarMoeda(l.valorTotal) }}</td>
              </tr>
            </tbody>
          </table>
          <p v-if="p.observacao" class="q-mt-sm q-mb-none"><span class="texto-secundario">Observação:</span> {{ p.observacao }}</p>
          <div v-if="podeExcluir" class="row justify-end q-mt-sm">
            <q-btn flat dense no-caps color="primary" icon="sym_r_delete" label="Excluir pedido" @click="confirmarExclusao(p)" />
          </div>
        </div>
      </q-expansion-item>
    </q-list>

    <q-dialog v-model="aberto">
      <q-card class="dialogo">
        <q-form novalidate @submit.prevent="enviar">
          <q-card-section>
            <h2 class="titulo-dialogo">Novo pedido</h2>
            <p class="texto-secundario q-mb-none">Informe a quantidade só dos itens pedidos. O pedido baixa o saldo da ARP.</p>
          </q-card-section>
          <q-card-section class="row q-col-gutter-md">
            <q-input v-model="form.dataPedido" class="col-6 col-md-3" type="date" stack-label label="Data do pedido *" outlined dense />
            <q-input v-model="form.notaEmpenho" class="col-6 col-md-3" label="Nota de empenho" placeholder="2026NE00001" outlined dense maxlength="30" />
            <q-select
              v-model="form.fornecedorId"
              class="col-12 col-md-6"
              :options="fornecedoresComItens"
              label="Fornecedor *"
              emit-value
              map-options
              outlined
              dense
            />
            <div class="col-12">
              <p v-if="!form.fornecedorId" class="texto-secundario">Escolha o fornecedor para ver os itens dele.</p>
              <table v-else class="tabela-simples">
                <thead>
                  <tr><ThOrdenavel :ordenacao="ordenacaoItens" chave="codigo">Cód.</ThOrdenavel><ThOrdenavel :ordenacao="ordenacaoItens" chave="descricao">Descrição / marca</ThOrdenavel><ThOrdenavel :ordenacao="ordenacaoItens" chave="unidade">Unid.</ThOrdenavel><ThOrdenavel :ordenacao="ordenacaoItens" chave="unitario" alinhar="right">Unitário</ThOrdenavel><ThOrdenavel :ordenacao="ordenacaoItens" chave="saldo" alinhar="right">Saldo</ThOrdenavel><th>Quantidade</th></tr>
                </thead>
                <tbody>
                  <tr v-for="i in itensParaPedido" :key="i.id">
                    <td class="codigo">{{ i.codigoSiafisico }}</td>
                    <td>{{ i.descricao }}<span v-if="i.marca" class="texto-secundario"> · {{ i.marca }}</span></td>
                    <td>{{ i.unidadeFornecimento.descricao }}</td>
                    <td class="text-right codigo">{{ formatarPrecoUnitario(i.valorUnitario) }}</td>
                    <td class="text-right codigo">{{ formatarQuantidade(i.saldo) }}</td>
                    <td class="campo-qtd">
                      <q-input
                        v-model="quantidades[i.id]"
                        dense
                        outlined
                        inputmode="decimal"
                        :disable="i.saldo <= 0"
                        :aria-label="`Quantidade de ${i.descricao}`"
                        :error="!!errosItem[i.id]"
                        :error-message="errosItem[i.id]"
                      />
                    </td>
                  </tr>
                </tbody>
              </table>
            </div>
            <q-input v-model="form.observacao" class="col-12" label="Observação" type="textarea" autogrow outlined dense maxlength="2000" />
            <p class="col-12 q-mb-none" aria-live="polite">
              <span class="texto-secundario">Valor do pedido:</span> <strong class="codigo">{{ formatarMoeda(totalPrevia) }}</strong>
            </p>
            <p v-if="erroGeral" role="alert" class="col-12 aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erroGeral }}</p>
          </q-card-section>
          <q-card-actions align="right">
            <q-btn outline color="primary" label="Cancelar" v-close-popup />
            <q-btn type="submit" unelevated color="primary" icon="sym_r_save" label="Inserir pedido" :loading="incluir.isPending.value" />
          </q-card-actions>
        </q-form>
      </q-card>
    </q-dialog>
  </div>
</template>

<style scoped>
.pequeno { font-size: 0.78rem; }
.dialogo { width: 900px; max-width: 95vw; }
.tabela-simples { width: 100%; border-collapse: collapse; font-size: 0.88rem; }
.tabela-simples th { text-align: left; color: var(--grp-primario); border-bottom: 1px solid var(--grp-interface); padding: 0.3rem; }
.tabela-simples td { border-bottom: 1px solid var(--grp-divisoria); padding: 0.3rem; vertical-align: top; }
.campo-qtd { width: 140px; }
</style>
