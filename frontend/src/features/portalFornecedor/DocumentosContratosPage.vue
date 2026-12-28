<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, ref } from 'vue'
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { useAcesso } from '../inicio/usuario'
import { formatarInstante, formatarMes, mesesEntre, mesSeguinte } from './comum'
import { type ContratoDocumentos, type DocumentoPedido, useDocumentosContratos, useMudarDocumentosContrato, useTiposDocumento } from './portalFornecedor'

/** Portal do fornecedor › Documentos por contrato: os tipos que o fornecedor deve juntar, a partir de que mês e até quando. */
const $q = useQuasar()
const podeEditar = useAcesso('portal.documentos').editar
const lista = useDocumentosContratos()
const tipos = useTiposDocumento()
const { incluir, encerrar } = useMudarDocumentosContrato()
const agora = new Date()
const mesAtual = `${agora.getFullYear()}-${String(agora.getMonth() + 1).padStart(2, '0')}`

const busca = ref('')
const filtrados = computed(() => {
  const t = busca.value.trim().toLowerCase()
  return (lista.data.value ?? []).filter((c) => !t || [c.numero, c.objeto, ...c.fornecedores].some((v) => v.toLowerCase().includes(t)))
})
const emVigor = (c: ContratoDocumentos) => c.documentos.filter((d) => !d.fim || d.fim >= mesAtual)
const encerrados = (c: ContratoDocumentos) => c.documentos.filter((d) => d.fim && d.fim < mesAtual)

const abertoId = ref<number | null>(null)
const aberto = computed(() => lista.data.value?.find((c) => c.id === abertoId.value) ?? null)
const novos = ref<string[]>([])
const inicio = ref(mesAtual)
const retirando = ref<DocumentoPedido | null>(null)
const aPartirDe = ref(mesAtual)
const erro = ref<string | null>(null)

const opcoesMes = (meses: string[]) => meses.map((m) => ({ value: m, label: formatarMes(m) }))
const mesesInicio = computed(() => (aberto.value ? opcoesMes(mesesEntre(aberto.value.inicio, aberto.value.fim)) : []))
const mesesFim = computed(() => {
  const ate = aberto.value && aberto.value.fim > mesAtual ? aberto.value.fim : mesAtual
  return opcoesMes(mesesEntre(mesAtual, mesSeguinte(ate)))
})
const disponiveis = computed(() =>
  (tipos.data.value ?? []).filter((t) => !aberto.value?.documentos.some((d) => d.codigo === t.codigo && !d.fim)),
)

function abrir(c: ContratoDocumentos) {
  abertoId.value = c.id
  novos.value = []
  inicio.value = mesAtual < c.inicio ? c.inicio : mesAtual > c.fim ? c.fim : mesAtual
  retirando.value = null
  erro.value = null
}

function retirar(d: DocumentoPedido) {
  retirando.value = d
  aPartirDe.value = mesSeguinte(mesAtual)
  erro.value = null
}

async function gravar(acao: () => Promise<unknown>, aviso: string) {
  erro.value = null
  try {
    await acao()
    novos.value = []
    retirando.value = null
    $q.notify({ type: 'positive', message: aviso })
  } catch (e) {
    erro.value = e instanceof Error ? e.message : 'Não foi possível gravar.'
  }
}

function salvar() {
  if (!novos.value.length) {
    erro.value = 'Marque ao menos um tipo de documento.'
    return
  }
  return gravar(() => incluir.mutateAsync({ contratoId: aberto.value!.id, tipos: novos.value, inicio: inicio.value }), 'Documentos incluídos no contrato.')
}

const colunas = colunasOrdenaveis([
  { name: 'numero', label: 'Contrato', field: 'numero', align: 'left' as const },
  { name: 'fornecedor', label: 'Fornecedor', field: (c: ContratoDocumentos) => c.fornecedores.join(', '), align: 'left' as const },
  { name: 'objeto', label: 'Objeto', field: 'objeto', align: 'left' as const },
  { name: 'documentos', label: 'Documentos pedidos', field: (c: ContratoDocumentos) => emVigor(c).length, align: 'left' as const },
  { name: 'acoes', label: 'Ações', field: 'id', align: 'right' as const, headerClasses: 'sr-only' },
])
</script>

<template>
  <section class="q-gutter-y-md">
    <header>
      <p class="sobretitulo">Portal do fornecedor</p>
      <h1 class="titulo-pagina">Documentos por contrato</h1>
      <p class="texto-secundario q-my-none">
        O que o fornecedor deve juntar em cada contrato, todo mês. Os tipos são criados e alterados em
        <router-link to="/tabelas/documentos-portal">Tabelas, Tipos de documento do portal</router-link>.
      </p>
    </header>
    <q-input v-model="busca" class="busca" type="search" outlined dense label="Contrato, fornecedor ou objeto" />
    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="lista.error.value" class="texto-alerta">Não foi possível carregar: {{ lista.error.value.message }}</p>
    <p v-else-if="!filtrados.length" class="texto-secundario">Nenhum contrato encontrado.</p>
    <q-table v-else class="tabela-grp" flat bordered dense wrap-cells :rows="filtrados" :columns="colunas" row-key="id" :pagination="{ rowsPerPage: 20 }" rows-per-page-label="Linhas por página">
      <template #body="{ row: c }: { row: ContratoDocumentos }">
        <q-tr>
          <q-td><span class="codigo">{{ c.numero }}</span><div class="texto-secundario">{{ c.unidadeGestora }}{{ c.vigente ? '' : ' · encerrado' }}</div></q-td>
          <q-td>{{ c.fornecedores.join(', ') }}</q-td>
          <q-td>{{ c.objeto }}</q-td>
          <q-td>
            <template v-if="emVigor(c).length">{{ emVigor(c).map((d) => d.nome).join('; ') }}</template>
            <span v-else class="texto-secundario">Não definidos</span>
          </q-td>
          <q-td class="text-right">
            <q-btn flat dense color="primary" :label="podeEditar ? 'Definir' : 'Ver'" :aria-label="`${podeEditar ? 'Definir' : 'Ver'} documentos do contrato ${c.numero}`" @click="abrir(c)" />
          </q-td>
        </q-tr>
      </template>
    </q-table>

    <q-dialog :model-value="!!aberto" @update:model-value="abertoId = null">
      <q-card v-if="aberto" class="dialogo">
        <q-card-section>
          <h2 class="titulo-dialogo">Documentos do contrato {{ aberto.numero }}</h2>
          <p class="texto-secundario q-my-none">{{ aberto.fornecedores.join(', ') }} · {{ aberto.objeto }}</p>
        </q-card-section>
        <q-card-section class="q-pt-none">
          <h3 class="subtitulo">O fornecedor deve juntar</h3>
          <p v-if="!emVigor(aberto).length" class="aviso">
            <q-icon name="sym_r_info" />Nada definido. Assim, o portal mostra todos os tipos e não cobra nenhum.
          </p>
          <ul v-else class="documentos">
            <li v-for="d in emVigor(aberto)" :key="d.id">
              <div class="row items-center justify-between">
                <span>
                  {{ d.nome }}
                  <span class="texto-secundario">desde {{ formatarMes(d.inicio) }}{{ d.fim ? `, até ${formatarMes(d.fim)}` : '' }}</span>
                </span>
                <q-btn v-if="podeEditar && !d.fim" flat dense color="negative" label="Deixar de pedir" :aria-label="`Deixar de pedir ${d.nome}`" @click="retirar(d)" />
              </div>
              <div v-if="retirando?.id === d.id" class="row items-center q-gutter-sm q-mt-xs">
                <q-select v-model="aPartirDe" class="mes" :options="mesesFim" emit-value map-options outlined dense label="A partir de" />
                <q-btn outline color="primary" label="Cancelar" @click="retirando = null" />
                <q-btn unelevated color="negative" label="Confirmar" :loading="encerrar.isPending.value" @click="gravar(() => encerrar.mutateAsync({ id: d.id, aPartirDe }), 'Mudança gravada.')" />
              </div>
            </li>
          </ul>

          <template v-if="podeEditar && disponiveis.length">
            <h3 class="subtitulo">Incluir documentos</h3>
            <div class="column"><q-checkbox v-for="t in disponiveis" :key="t.codigo" v-model="novos" :val="t.codigo" :label="t.nome" dense class="q-py-xs" /></div>
            <q-select v-model="inicio" class="mes q-mt-sm" :options="mesesInicio" emit-value map-options outlined dense label="A partir do mês de referência" />
          </template>
          <p v-if="erro" role="alert" class="aviso aviso--alerta q-mt-sm"><q-icon name="sym_r_error" />{{ erro }}</p>

          <details v-if="aberto.documentos.length" class="q-mt-md">
            <summary>Histórico</summary>
            <ul class="q-my-sm">
              <li v-for="d in [...emVigor(aberto), ...encerrados(aberto)]" :key="d.id">
                {{ d.nome }}: de {{ formatarMes(d.inicio) }} {{ d.fim ? `até ${formatarMes(d.fim)}` : 'em diante' }}.
                <span class="texto-secundario">Incluído por {{ d.incluidoPor }} em {{ formatarInstante(d.incluidoEm) }}.</span>
              </li>
            </ul>
          </details>
        </q-card-section>
        <q-card-actions align="right">
          <q-btn outline color="primary" label="Fechar" @click="abertoId = null" />
          <q-btn v-if="podeEditar && disponiveis.length" unelevated color="primary" label="Incluir no contrato" :loading="incluir.isPending.value" @click="salvar" />
        </q-card-actions>
      </q-card>
    </q-dialog>
  </section>
</template>

<style scoped>
.busca { max-width: 420px; }
.dialogo { width: 640px; max-width: 95vw; }
.subtitulo { font-size: 1rem; line-height: 1.5rem; margin: 0.75rem 0 0.25rem; }
.mes { width: 260px; max-width: 100%; }
.documentos { list-style: none; margin: 0; padding: 0; }
.documentos li { border-bottom: 1px solid var(--grp-borda); padding: 0.35rem 0; }
</style>
