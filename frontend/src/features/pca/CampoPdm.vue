<script setup lang="ts">
import { computed, ref } from 'vue'
import { type Pdm, pesquisarPdm, useSituacaoPdm } from '../licitacoes/licitacoes'

/**
 * PDM (Padrão Descritivo de Material): pesquisa pelo nome ou pelo código na cópia da base do Compras.gov.br e grava
 * código e nome juntos, com a classe do PDM. Sem a base carregada, digita os dois.
 */
const codigo = defineModel<string | null>('codigo', { default: null })
const nome = defineModel<string | null>('nome', { default: null })
const classeCodigo = defineModel<string | null>('classeCodigo', { default: null })
const classeNome = defineModel<string | null>('classeNome', { default: null })

const situacao = useSituacaoPdm()
const digitar = computed(() => situacao.isError.value || (!!situacao.data.value && !situacao.data.value.total))

interface Opcao extends Pdm {
  label: string
}
const opcao = (p: Pdm): Opcao => ({ ...p, label: `${p.nome} (${p.codigo})` })
const opcoes = ref<Opcao[]>([])
const semResposta = ref(false)
const curto = ref(false)
const escolhido = computed(() =>
  nome.value || codigo.value
    ? opcao({ codigo: codigo.value ?? 'sem código', nome: nome.value ?? 'Sem nome', classeCodigo: '', classeNome: '' })
    : null,
)

let pedido = 0
async function filtrar(valor: string, atualizar: (fn: () => void) => void) {
  const atual = ++pedido
  // Ao abrir, o campo traz o PDM já escolhido: mostra os da classe, em vez de procurar por ele
  const busca = valor === escolhido.value?.label ? '' : valor.trim()
  const falta = busca.length < 2 && !classeCodigo.value
  let achados: Pdm[] = []
  let falhou = false
  if (!falta) {
    try {
      achados = await pesquisarPdm(busca, classeCodigo.value)
    } catch {
      falhou = true
    }
  }
  if (atual !== pedido) return
  atualizar(() => {
    curto.value = falta
    semResposta.value = falhou
    opcoes.value = achados.map(opcao)
  })
}

function escolher(o: Opcao | null) {
  codigo.value = o?.codigo ?? null
  nome.value = o?.nome ?? null
  if (o) {
    classeCodigo.value = o.classeCodigo
    classeNome.value = o.classeNome
  }
}
</script>

<template>
  <div v-if="digitar" class="row q-col-gutter-sm">
    <q-input v-model="nome" class="col-8" label="PDM (padrão descritivo do material)" outlined dense />
    <q-input v-model="codigo" class="col-4" label="Código do PDM" outlined dense />
  </div>
  <q-select
    v-else
    :model-value="escolhido"
    :options="opcoes"
    option-value="codigo"
    label="PDM (pesquise pelo nome ou código)"
    use-input
    fill-input
    hide-selected
    input-debounce="300"
    outlined
    dense
    clearable
    clear-icon="sym_r_close"
    @filter="filtrar"
    @update:model-value="escolher"
  >
    <template #option="{ itemProps, opt }">
      <q-item v-bind="itemProps">
        <q-item-section>
          <q-item-label>{{ opt.label }}</q-item-label>
          <q-item-label caption>Classe {{ opt.classeCodigo }} · {{ opt.classeNome }}</q-item-label>
        </q-item-section>
      </q-item>
    </template>
    <template #no-option>
      <q-item>
        <q-item-section class="texto-secundario">
          {{ semResposta ? 'Não foi possível pesquisar. Tente de novo.' : curto ? 'Digite parte do nome ou o código do PDM' : 'Nenhum PDM encontrado' }}
        </q-item-section>
      </q-item>
    </template>
  </q-select>
</template>
