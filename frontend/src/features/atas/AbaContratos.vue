<script setup lang="ts">
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { chaveNumeroAno, useOrdenacao } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { computed, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { filtrosVazios, SITUACOES_CONTRATO, useContratos } from '../contratos/contratos'
import { formatarData, formatarMoeda } from '../receita/formato'
import { type Ata, type ContratoDaAta, useContratosDaAta, useDesvincularContrato, useVincularContrato } from './atas'

const props = defineProps<{ ata: Ata }>()
const $q = useQuasar()

const lista = useContratosDaAta(() => props.ata.id)
const vincular = useVincularContrato(() => props.ata.id)
const desvincular = useDesvincularContrato(() => props.ata.id)

/** Contratos que podem ser vinculados: os que têm um dos fornecedores da ARP (qualquer status). */
const todos = useContratos({ ...filtrosVazios(), situacao: [] })
const fornecedoresAta = computed(() => new Set(props.ata.fornecedores.map((f) => f.id)))
const opcoes = computed(() =>
  (todos.data.value ?? [])
    .filter((c) => c.fornecedores.some((f) => fornecedoresAta.value.has(f.id)))
    .filter((c) => !(lista.data.value ?? []).some((v) => v.id === c.id))
    .map((c) => ({ value: c.id, label: `${c.numeroFormatado} · ${c.fornecedores[0]?.nome ?? ''}` })),
)
const escolhido = ref<number | null>(null)
const erro = ref<string | null>(null)

async function vincularEscolhido() {
  if (!escolhido.value) return
  erro.value = null
  try {
    await vincular.mutateAsync(escolhido.value)
    escolhido.value = null
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível vincular. Tente novamente.'
  }
}

function confirmarDesvinculo(c: ContratoDaAta) {
  $q.dialog({
    title: 'Desvincular contrato?',
    message: `O contrato ${c.numeroFormatado} continua cadastrado; só deixa de aparecer nesta ARP.`,
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Desvincular', unelevated: true, color: 'primary' },
  }).onOk(() => desvincular.mutate(c.id))
}

const { linhas: contratos, ordenacao } = useOrdenacao(() => lista.data.value, {
  contrato: (c) => chaveNumeroAno(c.numeroFormatado),
  fornecedor: (c) => c.fornecedores.map((f) => f.nome).join(', '),
  status: (c) => SITUACOES_CONTRATO[c.situacao],
  vigencia: (c) => c.dataFinalAtual,
  valor: (c) => c.valorAtual,
})
</script>

<template>
  <div class="q-gutter-y-md">
    <div class="vincular bg-creme">
      <h2 class="titulo-dialogo q-mb-sm">Contratos assinados a partir desta ARP</h2>
      <div class="row q-col-gutter-md items-start">
        <SelectPesquisavel
          v-model="escolhido"
          class="col-12 col-md-6"
          :opcoes="opcoes"
          rotulo="Contrato já cadastrado"
          vazio="Nenhum contrato dos fornecedores desta ARP"
        />
        <div class="col-12 col-md-6 row q-gutter-sm">
          <q-btn
            outline
            color="primary"
            icon="sym_r_link"
            label="Vincular"
            :disable="!escolhido"
            :loading="vincular.isPending.value"
            @click="vincularEscolhido"
          />
          <q-btn unelevated color="primary" icon="sym_r_add" label="Cadastrar contrato desta ARP" :to="`/contratos/novo?ata=${ata.id}`" />
        </div>
      </div>
      <p v-if="erro" role="alert" class="aviso aviso--alerta q-mt-sm"><q-icon name="sym_r_error" />{{ erro }}</p>
    </div>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="(lista.data.value ?? []).length === 0" class="texto-secundario">Nenhum contrato vinculado.</p>
    <table v-else class="tabela-simples">
      <thead>
        <tr><ThOrdenavel :ordenacao="ordenacao" chave="contrato">Contrato</ThOrdenavel><ThOrdenavel :ordenacao="ordenacao" chave="fornecedor">Fornecedor</ThOrdenavel><ThOrdenavel :ordenacao="ordenacao" chave="status">Status</ThOrdenavel><ThOrdenavel :ordenacao="ordenacao" chave="vigencia">Vigência</ThOrdenavel><ThOrdenavel :ordenacao="ordenacao" chave="valor" alinhar="right">Valor atualizado</ThOrdenavel><th></th></tr>
      </thead>
      <tbody>
        <tr v-for="c in contratos" :key="c.id">
          <td>
            <router-link :to="`/contratos/${c.id}`" class="codigo">{{ c.numeroFormatado }}</router-link>
            <div class="texto-secundario pequeno">Proc. {{ c.processoAdministrativo }}</div>
          </td>
          <td>{{ c.fornecedores.map((f) => f.nome).join(', ') }}</td>
          <td>{{ SITUACOES_CONTRATO[c.situacao] }}</td>
          <td>{{ formatarData(c.dataInicioVigencia) }} a {{ formatarData(c.dataFinalAtual) }}</td>
          <td class="text-right codigo">{{ formatarMoeda(c.valorAtual) }}</td>
          <td class="text-right">
            <q-btn flat dense no-caps color="primary" icon="sym_r_link_off" label="Desvincular" @click="confirmarDesvinculo(c)" />
          </td>
        </tr>
      </tbody>
    </table>
  </div>
</template>

<style scoped>
.vincular { padding: 1rem; border-radius: 8px; border: 1px solid var(--grp-interface); }
.pequeno { font-size: 0.75rem; }
.tabela-simples { width: 100%; border-collapse: collapse; font-size: 0.9rem; }
.tabela-simples th { text-align: left; color: var(--grp-primario); border-bottom: 1px solid var(--grp-interface); padding: 0.4rem; }
.tabela-simples td { border-bottom: 1px solid var(--grp-divisoria); padding: 0.4rem; vertical-align: top; }
</style>
