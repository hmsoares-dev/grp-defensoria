<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useOrdenacao } from '../../componentes/ordenacao'
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { useAcesso } from '../inicio/usuario'
import { type Licenca, semAcento, useLicencas } from './equipamentos'
import FormularioLicenca from './FormularioLicenca.vue'
import ValidadeTexto from './ValidadeTexto.vue'

/** Licenças de software: quantas há, quantas estão distribuídas e quando vencem. */
const router = useRouter()
const podeEditar = useAcesso('equipamentos').editar
const lista = useLicencas()

type Cartao = 'VENCIDAS' | 'VENCENDO' | 'SEM_SALDO'
const REGRAS: Record<Cartao, { nome: string; regra: (l: Licenca) => boolean }> = {
  VENCIDAS: { nome: 'Vencidas', regra: (l) => l.validade === 'VENCIDA' },
  VENCENDO: { nome: 'Vencendo', regra: (l) => l.validade === 'VENCENDO' },
  SEM_SALDO: { nome: 'Sem licença disponível', regra: (l) => l.saldo <= 0 },
}
const texto = ref<string | null>('')
const tipo = ref<string | null>(null)
const cartao = ref<Cartao | null>(null)
const incluindo = ref(false)

const todas = computed(() => lista.data.value ?? [])
const cartoes = computed(() => (Object.keys(REGRAS) as Cartao[]).map((c) => ({ c, nome: REGRAS[c].nome, total: todas.value.filter(REGRAS[c].regra).length })))
const tipos = computed(() => [...new Set(todas.value.map((l) => l.tipoNome))].sort((a, b) => a.localeCompare(b)))
const filtradas = computed(() => {
  const t = semAcento((texto.value ?? '').trim())
  return todas.value.filter(
    (l) =>
      (!t || semAcento([l.produto, l.fabricante, l.contrato, l.sei, ...l.com].join(' ')).includes(t)) &&
      (!tipo.value || l.tipoNome === tipo.value) &&
      (!cartao.value || REGRAS[cartao.value].regra(l)),
  )
})
const { linhas, ordenacao } = useOrdenacao(() => filtradas.value, {
  produto: (l) => l.produto,
  tipo: (l) => l.tipoNome,
  quantidade: (l) => l.quantidade,
  distribuidas: (l) => l.distribuidas,
  saldo: (l) => l.saldo,
  fim: (l) => l.fim,
  contrato: (l) => l.contrato,
})
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between q-gutter-sm">
      <div>
        <p class="sobretitulo">Licenças e equipamentos</p>
        <h1 class="titulo-pagina">Licenças de software</h1>
      </div>
      <q-btn v-if="podeEditar" unelevated color="primary" no-caps icon="sym_r_add" label="Nova licença" @click="incluindo = true" />
    </header>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="lista.isError.value" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />Não foi possível carregar a lista.</p>
    <template v-else>
      <div class="cartoes">
        <button v-for="c in cartoes" :key="c.c" type="button" class="cartao" :class="{ marcado: cartao === c.c }" :aria-pressed="cartao === c.c" @click="cartao = cartao === c.c ? null : c.c">
          <strong :class="{ alerta: c.c === 'VENCIDAS' && c.total }">{{ c.total }}</strong>
          <span>{{ c.nome }}</span>
        </button>
      </div>
      <div class="row q-col-gutter-sm">
        <q-input v-model="texto" class="col-12 col-md-7" label="Pesquisar" placeholder="Produto, responsável, Unidade ou conta" outlined dense clearable clear-icon="sym_r_close">
          <template #prepend><q-icon name="sym_r_search" /></template>
        </q-input>
        <q-select v-model="tipo" class="col-12 col-md-5" :options="tipos" label="Tipo" outlined dense clearable clear-icon="sym_r_close" />
      </div>
      <span class="texto-secundario">Mostrando {{ filtradas.length }} de {{ todas.length }}.</span>
      <p v-if="!filtradas.length" class="vazio">{{ todas.length ? 'Nada encontrado com esses filtros.' : 'Nenhuma licença cadastrada.' }}</p>
      <q-markup-table v-else flat bordered dense wrap-cells class="tabela-grp">
        <thead>
          <tr>
            <ThOrdenavel :ordenacao="ordenacao" chave="produto">Produto</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="tipo">Tipo</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="quantidade" class="text-right">Contratadas</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="distribuidas" class="text-right">Distribuídas</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="saldo" class="text-right">Disponíveis</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="fim">Fim da validade</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="contrato">Contrato</ThOrdenavel>
          </tr>
        </thead>
        <tbody>
          <tr v-for="l in linhas" :key="l.id">
            <td>
              <router-link :to="`/equipamentos/licencas/${l.id}`" class="nome">{{ l.produto }}</router-link>
              <div class="texto-secundario detalhe">{{ l.fabricante }}</div>
            </td>
            <td>{{ l.tipoNome }}</td>
            <td class="text-right">{{ l.quantidade }}</td>
            <td class="text-right">{{ l.distribuidas }}</td>
            <td class="text-right" :class="{ alerta: l.saldo < 0 }">{{ l.saldo }}</td>
            <td><ValidadeTexto :fim="l.fim" :validade="l.validade" /></td>
            <td>{{ l.contrato }}</td>
          </tr>
        </tbody>
      </q-markup-table>
    </template>

    <q-dialog v-model="incluindo">
      <FormularioLicenca @fechar="incluindo = false" @salvo="(id) => router.push(`/equipamentos/licencas/${id}`)" />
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
