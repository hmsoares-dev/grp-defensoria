<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { useOrdenacao } from '../../componentes/ordenacao'
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { useAcesso } from '../inicio/usuario'
import { formatarData } from '../receita/formato'
import { type Aparelho, formatarLinha, semAcento, type SituacaoAparelho, SITUACOES, SITUACOES_TERMO, useAparelhos } from './equipamentos'
import FormularioAparelho from './FormularioAparelho.vue'
import TermoTexto from './TermoTexto.vue'
import { atual, camposDeHoje, emUso, exibirValor, naFrase, rotaEquipamento, useTipos } from './tipos'

/** Equipamentos de um tipo, com quem está cada um. */
const props = defineProps<{ tipoId: number }>()
const router = useRouter()
const podeEditar = useAcesso('equipamentos').editar
const lista = useAparelhos(() => props.tipoId)
const tipos = useTipos()
const tipo = computed(() => tipos.data.value?.tipos.find((t) => t.id === props.tipoId))
const nomes = computed(() => (tipo.value ? atual(tipo.value.periodos) : null))
const campos = computed(() => camposDeHoje(tipo.value))
const temLinha = computed(() => nomes.value?.usaLinha || todos.value.some((a) => a.linha))
/** O que distingue um do outro na lista: o IMEI ou o patrimônio, e os campos que não podem repetir. */
const identificacao = (a: Aparelho) =>
  [a.imei ?? (a.patrimonio && `Patrimônio ${a.patrimonio}`), ...campos.value.filter((c) => c.regra.unico && a.valores[c.campo.id]).map((c) => `${c.regra.nome}: ${exibirValor(c.campo.formato, a.valores[c.campo.id]!)}`)]
    .filter(Boolean).join(' · ')
const valoresDe = (a: Aparelho) => campos.value.filter((c) => a.valores[c.campo.id]).map((c) => exibirValor(c.campo.formato, a.valores[c.campo.id]!))

type Cartao = Exclude<SituacaoAparelho, 'BAIXADO'> | 'FALTA_TERMO'
const texto = ref<string | null>('')
const unidade = ref<string | null>(null)
const situacao = ref<SituacaoAparelho | 'ATIVOS' | 'TODAS'>('ATIVOS')
const cartao = ref<Cartao | null>(null)
const incluindo = ref(false)
// a mesma página serve a todos os tipos do menu
watch(() => props.tipoId, () => {
  texto.value = ''
  unidade.value = null
  situacao.value = 'ATIVOS'
  cartao.value = null
})

const todos = computed(() => lista.data.value ?? [])
const passa = (c: Cartao, a: Aparelho) => (c === 'FALTA_TERMO' ? a.faltaTermo !== null : a.situacao === c)
const cartoes = computed(() =>
  ([['EM_USO', 'Em uso'], ['DISPONIVEL', 'Disponíveis'], ['MANUTENCAO', 'Em manutenção'], ['EXTRAVIADO', 'Extraviados'], ['FALTA_TERMO', 'Termo a assinar']] as [Cartao, string][]).map(
    ([c, nome]) => ({ c, nome, total: todos.value.filter((a) => passa(c, a)).length }),
  ),
)
const atrasados = computed(() => todos.value.some((a) => a.faltaTermo === 'ATRASADO'))
function escolher(c: Cartao) {
  cartao.value = cartao.value === c ? null : c
  // o termo que falta pode ser de um equipamento já baixado
  if (cartao.value) situacao.value = 'TODAS'
}
const unidades = computed(() => [...new Set(todos.value.map((a) => a.atual?.unidadeNome).filter((u): u is string => !!u))].sort((a, b) => a.localeCompare(b)))
const situacoes = [
  { value: 'ATIVOS', label: 'Todas, menos baixados' },
  ...Object.entries(SITUACOES).map(([value, label]) => ({ value, label })),
  { value: 'TODAS', label: 'Todas' },
]
const filtrados = computed(() => {
  const t = semAcento((texto.value ?? '').trim())
  const n = t.replace(/[\s().\-/]/g, '')
  return todos.value.filter(
    (a) =>
      (!t ||
        semAcento([a.modelo, a.patrimonio, a.contrato, a.operadoraNome, a.atual?.responsavel, a.atual?.matricula, a.atual?.unidadeNome, a.atual?.sei, ...valoresDe(a)].join(' ')).includes(t) ||
        (/^\d+$/.test(n) && [a.imei, a.imei2, a.linha].some((x) => x?.includes(n)))) &&
      (!unidade.value || a.atual?.unidadeNome === unidade.value) &&
      (situacao.value === 'TODAS' || (situacao.value === 'ATIVOS' ? a.situacao !== 'BAIXADO' : a.situacao === situacao.value)) &&
      (!cartao.value || passa(cartao.value, a)),
  )
})
const { linhas, ordenacao } = useOrdenacao(() => filtrados.value, {
  modelo: (a) => a.modelo,
  linha: (a) => a.linha,
  responsavel: (a) => a.atual?.responsavel,
  unidade: (a) => a.atual?.unidadeNome,
  entrega: (a) => a.atual?.dataEntrega,
  termo: (a) => (a.atual ? SITUACOES_TERMO[a.atual.termoRecebimentoEstado.situacao] : null),
  situacao: (a) => SITUACOES[a.situacao],
})
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between q-gutter-sm">
      <div>
        <p class="sobretitulo">Licenças e equipamentos</p>
        <h1 class="titulo-pagina">{{ nomes?.plural ?? 'Equipamentos' }}</h1>
      </div>
      <q-btn v-if="podeEditar && tipo && nomes && emUso(tipo)" unelevated color="primary" no-caps icon="sym_r_add" :label="`Incluir ${naFrase(nomes.nome)}`" @click="incluindo = true" />
    </header>

    <p v-if="lista.isPending.value || tipos.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="!tipo || !nomes" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />Tipo de equipamento não encontrado.</p>
    <p v-else-if="lista.isError.value" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />Não foi possível carregar a lista.</p>
    <template v-else>
      <div class="cartoes">
        <button v-for="c in cartoes" :key="c.c" type="button" class="cartao" :class="{ marcado: cartao === c.c }" :aria-pressed="cartao === c.c" @click="escolher(c.c)">
          <strong :class="{ alerta: c.c === 'FALTA_TERMO' && atrasados }">{{ c.total }}</strong>
          <span>{{ c.nome }}</span>
        </button>
      </div>
      <div class="row q-col-gutter-sm">
        <q-input v-model="texto" class="col-12 col-md-5" label="Pesquisar" placeholder="Responsável, modelo, número, SEI ou outro dado" outlined dense clearable clear-icon="sym_r_close">
          <template #prepend><q-icon name="sym_r_search" /></template>
        </q-input>
        <q-select v-model="unidade" class="col-12 col-sm-6 col-md-4" :options="unidades" label="Unidade" outlined dense clearable clear-icon="sym_r_close" />
        <q-select v-model="situacao" class="col-12 col-sm-6 col-md-3" :options="situacoes" label="Situação" emit-value map-options outlined dense />
      </div>
      <span class="texto-secundario">Mostrando {{ filtrados.length }} de {{ todos.length }}.</span>
      <p v-if="!filtrados.length" class="vazio">{{ todos.length ? 'Nada encontrado com esses filtros.' : 'Nada cadastrado ainda.' }}</p>
      <q-markup-table v-else flat bordered dense wrap-cells class="tabela-grp">
        <thead>
          <tr>
            <ThOrdenavel :ordenacao="ordenacao" chave="modelo">Modelo</ThOrdenavel>
            <ThOrdenavel v-if="temLinha" :ordenacao="ordenacao" chave="linha">Linha</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="responsavel">Responsável</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="unidade">Unidade</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="entrega">Entregue em</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="termo">Termo de recebimento</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="situacao">Situação</ThOrdenavel>
          </tr>
        </thead>
        <tbody>
          <tr v-for="a in linhas" :key="a.id">
            <td>
              <router-link :to="rotaEquipamento(a.id)" class="nome">{{ a.modelo }}</router-link>
              <div class="texto-secundario detalhe">{{ identificacao(a) }}</div>
            </td>
            <td v-if="temLinha" class="text-no-wrap">
              {{ formatarLinha(a.linha) }}<span v-if="!a.linha" class="texto-secundario">Sem linha</span>
              <div class="texto-secundario detalhe">{{ a.operadoraNome }}</div>
            </td>
            <td>{{ a.atual?.responsavel }}</td>
            <td>{{ a.atual?.unidadeNome }}</td>
            <td>{{ a.atual ? formatarData(a.atual.dataEntrega) : '' }}</td>
            <td>
              <TermoTexto v-if="a.atual" :estado="a.atual.termoRecebimentoEstado" :sei="a.atual.sei" />
              <div v-if="a.faltaTermo && !a.atual?.termoRecebimentoEstado.falta" class="detalhe">Falta em entrega anterior</div>
            </td>
            <td>{{ SITUACOES[a.situacao] }}</td>
          </tr>
        </tbody>
      </q-markup-table>
    </template>

    <q-dialog v-model="incluindo">
      <FormularioAparelho v-if="tipo" :tipo="tipo" @fechar="incluindo = false" @salvo="(id) => router.push(rotaEquipamento(id))" />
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
.nome { font-weight: 600; }
.detalhe { font-size: 0.85em; }
.vazio { border: 1px dashed var(--grp-interface); border-radius: 8px; padding: 2rem; text-align: center; color: var(--grp-texto-secundario); }
</style>
