<script setup lang="ts">
import { computed, ref } from 'vue'
import { type TipoItem, useCatalogo } from '../licitacoes/licitacoes'

/**
 * Classe do material (CATMAT) ou grupo do serviço (CATSER). Com o catálogo carregado, escolhe na lista e grava
 * código e nome juntos; sem ele, digita os dois.
 */
const props = defineProps<{ tipo: TipoItem }>()
const codigo = defineModel<string | null>('codigo', { default: null })
const nome = defineModel<string | null>('nome', { default: null })

const emit = defineEmits<{ trocar: [] }>()

const catalogo = useCatalogo()
const rotulo = computed(() => (props.tipo === 'MATERIAL' ? 'Classe' : 'Grupo'))
const doTipo = computed(() => (catalogo.data.value ?? []).filter((c) => c.tipo === props.tipo))
const termo = ref('')

const simples = (s: string) => s.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase()
const opcoes = computed(() => {
  const t = simples(termo.value.trim())
  return doTipo.value
    .map((c) => ({ value: c.codigo, label: `${c.nome} (${c.codigo})`, nome: c.nome }))
    .filter((o) => !t || simples(o.label).includes(t))
})
const escolhida = computed(() =>
  nome.value || codigo.value
    ? { value: codigo.value ?? '', label: `${nome.value ?? 'Sem nome'} (${codigo.value ?? 'sem código'})`, nome: nome.value ?? '' }
    : null,
)

function filtrar(valor: string, atualizar: (fn: () => void) => void) {
  atualizar(() => {
    termo.value = valor
  })
}

function escolher(o: { value: string; nome: string } | null) {
  if ((o?.value ?? null) !== codigo.value) emit('trocar')
  codigo.value = o?.value ?? null
  nome.value = o?.nome ?? null
}
</script>

<template>
  <q-select
    v-if="doTipo.length"
    :model-value="escolhida"
    :options="opcoes"
    :label="`${rotulo} *`"
    use-input
    fill-input
    hide-selected
    input-debounce="0"
    outlined
    dense
    clearable
    clear-icon="sym_r_close"
    @filter="filtrar"
    @update:model-value="escolher"
  >
    <template #no-option>
      <q-item><q-item-section class="texto-secundario">Nada encontrado no catálogo do Compras.gov.br</q-item-section></q-item>
    </template>
  </q-select>
  <div v-else class="row q-col-gutter-sm">
    <q-input v-model="nome" class="col-8" :label="`${rotulo} (nome) *`" outlined dense />
    <q-input v-model="codigo" class="col-4" label="Código" outlined dense />
  </div>
</template>
