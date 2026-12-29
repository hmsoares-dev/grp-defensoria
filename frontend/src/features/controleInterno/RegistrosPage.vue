<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { useAcesso } from '../inicio/usuario'
import { encerrada, type Especie, type Registro, semAcento, SITUACOES, type SituacaoRegistro, useRegistros } from './controleInterno'
import FormularioRegistro from './FormularioRegistro.vue'
import TabelaRegistros from './TabelaRegistros.vue'

/** Lista dos apontamentos do TCE-SP ou dos pedidos extraordinários. */
const props = defineProps<{ especie: Especie }>()
const router = useRouter()
const podeEditar = useAcesso('controle-interno').editar
const lista = useRegistros(() => props.especie)
const pedidos = computed(() => props.especie === 'PEDIDO')

type Cartao = 'VENCIDOS' | 'VENCENDO' | 'A_PROVIDENCIAR' | 'EM_ANDAMENTO' | 'REPETIDOS'
const texto = ref<string | null>('')
const assunto = ref<string | null>(null)
const exercicio = ref<number | null>(null)
const situacao = ref<SituacaoRegistro | 'ABERTOS' | 'TODAS'>('ABERTOS')
const cartao = ref<Cartao | null>(null)
const incluindo = ref(false)
// a mesma página serve às duas telas do menu
watch(() => props.especie, () => {
  texto.value = ''
  assunto.value = null
  exercicio.value = null
  situacao.value = 'ABERTOS'
  cartao.value = null
})

const todos = computed(() => lista.data.value ?? [])
const REGRAS: Record<Cartao, (r: Registro) => boolean> = {
  VENCIDOS: (r) => r.situacaoPrazo === 'VENCIDO',
  VENCENDO: (r) => r.situacaoPrazo === 'VENCENDO',
  A_PROVIDENCIAR: (r) => r.situacao === 'A_PROVIDENCIAR',
  EM_ANDAMENTO: (r) => r.situacao === 'EM_ANDAMENTO',
  REPETIDOS: (r) => r.anteriorId != null && !encerrada(r.situacao),
}
const NOMES: Record<Cartao, string> = {
  VENCIDOS: 'Prazo vencido',
  VENCENDO: 'Prazo vencendo',
  A_PROVIDENCIAR: 'A providenciar',
  EM_ANDAMENTO: 'Em andamento',
  REPETIDOS: 'Repetem apontamento anterior',
}
const cartoes = computed(() =>
  (Object.keys(REGRAS) as Cartao[])
    .filter((c) => c !== 'REPETIDOS' || !pedidos.value)
    .map((c) => ({ c, nome: NOMES[c], total: todos.value.filter(REGRAS[c]).length })),
)
function escolher(c: Cartao) {
  cartao.value = cartao.value === c ? null : c
  if (cartao.value) situacao.value = 'ABERTOS'
}
const assuntos = computed(() =>
  [...new Map(todos.value.map((r) => [r.assunto!, r.assuntoNome])).entries()]
    .map(([value, label]) => ({ value, label }))
    .sort((a, b) => a.label.localeCompare(b.label)),
)
const exercicios = computed(() => [...new Set(todos.value.map((r) => r.exercicio).filter((e): e is number => e != null))].sort((a, b) => b - a))
const situacoes = [
  { value: 'ABERTOS', label: 'Em aberto' },
  ...Object.entries(SITUACOES).map(([value, label]) => ({ value, label })),
  { value: 'TODAS', label: 'Todas' },
]
const filtrados = computed(() => {
  const t = semAcento((texto.value ?? '').trim())
  return todos.value.filter(
    (r) =>
      (!t || semAcento([r.titulo, r.descricao, r.processoNumero, r.numeroDocumento, r.responsavel, r.unidadeNome, r.processoInterno].join(' ')).includes(t)) &&
      (!assunto.value || r.assunto === assunto.value) &&
      (exercicio.value == null || r.exercicio === exercicio.value) &&
      (situacao.value === 'TODAS' || (situacao.value === 'ABERTOS' ? !encerrada(r.situacao) : r.situacao === situacao.value)) &&
      (!cartao.value || REGRAS[cartao.value](r)),
  )
})
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between q-gutter-sm">
      <div>
        <p class="sobretitulo">Controle Interno</p>
        <h1 class="titulo-pagina">{{ pedidos ? 'Pedidos extraordinários' : 'Apontamentos do TCE-SP' }}</h1>
      </div>
      <q-btn v-if="podeEditar" unelevated color="primary" no-caps icon="sym_r_add" :label="pedidos ? 'Novo pedido' : 'Novo apontamento'" @click="incluindo = true" />
    </header>
    <p class="texto-secundario">
      {{
        pedidos
          ? 'Requisições de documentos e de informações feitas à Defensoria fora da prestação de contas anual.'
          : 'Falhas, recomendações, ressalvas e determinações do Tribunal, com o que a Defensoria fez em cada uma.'
      }}
    </p>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="lista.isError.value" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />Não foi possível carregar a lista.</p>
    <template v-else>
      <div class="cartoes">
        <button v-for="c in cartoes" :key="c.c" type="button" class="cartao" :class="{ marcado: cartao === c.c }" :aria-pressed="cartao === c.c" @click="escolher(c.c)">
          <strong :class="{ alerta: c.c === 'VENCIDOS' && c.total }">{{ c.total }}</strong>
          <span>{{ c.nome }}</span>
        </button>
      </div>
      <div class="row q-col-gutter-sm">
        <q-input v-model="texto" class="col-12 col-md-4" label="Pesquisar" outlined dense clearable clear-icon="sym_r_close">
          <template #prepend><q-icon name="sym_r_search" /></template>
        </q-input>
        <q-select v-model="assunto" class="col-12 col-sm-4 col-md-3" :options="assuntos" label="Assunto" emit-value map-options outlined dense clearable clear-icon="sym_r_close" />
        <q-select v-if="!pedidos" v-model="exercicio" class="col-6 col-sm-4 col-md-2" :options="exercicios" label="Exercício" outlined dense clearable clear-icon="sym_r_close" />
        <q-select v-model="situacao" class="col-6 col-sm-4 col-md-3" :options="situacoes" label="Situação" emit-value map-options outlined dense />
      </div>
      <span class="texto-secundario">Mostrando {{ filtrados.length }} de {{ todos.length }}.</span>
      <p v-if="!filtrados.length" class="vazio">
        {{ todos.length ? 'Nada encontrado com esses filtros.' : pedidos ? 'Nenhum pedido cadastrado.' : 'Nenhum apontamento cadastrado.' }}
      </p>
      <TabelaRegistros v-else :registros="filtrados" :pedidos="pedidos" />
    </template>

    <q-dialog v-model="incluindo">
      <FormularioRegistro :especie="especie" @fechar="incluindo = false" @salvo="(id) => router.push(`/controle-interno/registros/${id}`)" />
    </q-dialog>
  </section>
</template>

<style scoped>
.cartoes { display: grid; grid-template-columns: repeat(auto-fit, minmax(150px, 1fr)); gap: 12px; }
.cartao {
  display: flex; flex-direction: column; gap: 2px; padding: 12px 16px; text-align: left; font: inherit; color: inherit;
  background: transparent; border: 1px solid var(--grp-interface); border-radius: 8px; cursor: pointer;
}
.cartao strong { font-size: 1.5rem; line-height: 2rem; }
.cartao.marcado { outline: 2px solid var(--q-primary); }
.alerta { color: var(--q-negative); }
.vazio { border: 1px dashed var(--grp-interface); border-radius: 8px; padding: 2rem; text-align: center; color: var(--grp-texto-secundario); }
</style>
