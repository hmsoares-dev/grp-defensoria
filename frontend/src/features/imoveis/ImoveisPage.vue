<script setup lang="ts">
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { useOrdenacao } from '../../componentes/ordenacao'
import { computed, ref } from 'vue'
import { useAcesso } from '../inicio/usuario'
import { opcoesRegional, useUnidades } from '../unidades/unidades'
import { formatarNumero, OCUPACOES, opcoesApoio, useApoioImoveis, useImoveis } from './imoveis'

/** Imóveis › Pesquisa: todas as Unidades, com filtros por regional, tipo do imóvel e situação. */
const podeIncluir = useAcesso('imoveis').editar
const lista = useImoveis()
const regionais = useUnidades()
const tipos = useApoioImoveis('TIPO_IMOVEL')

const texto = ref('')
const regionalId = ref<number | null>(null)
const tipoImovelId = ref<number | null>(null)
const situacao = ref<'ATIVOS' | 'INATIVOS' | 'TODOS'>('ATIVOS')
const opcoesTipo = computed(() => opcoesApoio(tipos.data.value))

const filtrados = computed(() => {
  const t = texto.value.trim().toLowerCase()
  return (lista.data.value ?? []).filter(
    (i) =>
      (!t || `${i.nome} ${i.sigla ?? ''} ${i.endereco} ${i.unidades.map((u) => u.nome).join(' ')}`.toLowerCase().includes(t)) &&
      (regionalId.value == null || i.regionalId === regionalId.value) &&
      (tipoImovelId.value == null || i.tipoImovelId === tipoImovelId.value) &&
      (situacao.value === 'TODOS' || i.ativo === (situacao.value === 'ATIVOS')),
  )
})
const area = computed(() => filtrados.value.reduce((s, i) => s + (i.areaConstruida ?? 0), 0))
/** Quantos imóveis de cada tipo (só os tipos que aparecem). */
const contagem = computed(() => {
  const m = new Map<string, number>()
  for (const i of filtrados.value) m.set(i.tipoImovel, (m.get(i.tipoImovel) ?? 0) + 1)
  return [...m.entries()].sort((a, b) => a[0].localeCompare(b[0])).map(([tipo, n]) => ({ tipo, n }))
})

const { linhas: imoveisOrdenados, ordenacao } = useOrdenacao(() => filtrados.value, {
  unidade: (i) => i.nome,
  regional: (i) => i.regional,
  tipo: (i) => i.tipoImovel,
  endereco: (i) => i.endereco,
  area: (i) => i.areaConstruida,
})
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between">
      <div>
        <p class="sobretitulo">Imóveis</p>
        <h1 class="titulo-pagina">Pesquisa de imóveis</h1>
      </div>
      <q-btn v-if="podeIncluir" unelevated color="primary" no-caps icon="sym_r_add" label="Novo imóvel" to="/imoveis/novo" />
    </header>

    <div class="row q-col-gutter-md">
      <q-input v-model="texto" class="col-12 col-md-4" label="Nome, sigla ou endereço" outlined dense clearable clear-icon="sym_r_close">
        <template #prepend><q-icon name="sym_r_search" /></template>
      </q-input>
      <q-select v-model="regionalId" class="col-6 col-md-3" :options="opcoesRegional(regionais.data.value)" emit-value map-options clearable clear-icon="sym_r_close" label="Regional" outlined dense />
      <q-select v-model="tipoImovelId" class="col-6 col-md-2" :options="opcoesTipo" emit-value map-options clearable clear-icon="sym_r_close" label="Tipo do imóvel" outlined dense />
      <q-select
        v-model="situacao"
        class="col-6 col-md-3"
        :options="[
          { value: 'ATIVOS', label: 'Em uso' },
          { value: 'INATIVOS', label: 'Fora de uso' },
          { value: 'TODOS', label: 'Todos' },
        ]"
        emit-value
        map-options
        label="Situação"
        outlined
        dense
      />
    </div>

    <p class="texto-secundario q-my-none">
      {{ filtrados.length }} {{ filtrados.length === 1 ? 'imóvel' : 'imóveis' }}
      <template v-for="c in contagem" :key="c.tipo"> · {{ c.tipo }}: {{ c.n }}</template>
      · {{ formatarNumero(area, ' m²') }} construídos
    </p>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="!filtrados.length" class="vazio">
      {{ lista.data.value?.length ? 'Nenhum imóvel com esses filtros.' : 'Nenhum imóvel cadastrado. Use “Novo imóvel”.' }}
    </p>
    <q-markup-table v-else flat bordered dense class="tabela-grp">
      <thead>
        <tr>
          <ThOrdenavel :ordenacao="ordenacao" chave="unidade">Unidade</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="regional">Regional</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="tipo">Tipo</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="endereco">Endereço</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="area" alinhar="right">Área construída</ThOrdenavel>
        </tr>
      </thead>
      <tbody>
        <tr v-for="i in imoveisOrdenados" :key="i.id" :class="{ 'linha-estornada': !i.ativo }">
          <td>
            <router-link :to="`/imoveis/${i.id}`"><strong>{{ i.nome }}</strong></router-link>
            <span v-if="i.sigla" class="texto-secundario"> ({{ i.sigla }})</span>
          </td>
          <td>{{ i.regional ?? '—' }}</td>
          <td><q-icon :name="OCUPACOES[i.ocupacao].icone" color="primary" class="q-mr-xs" />{{ i.tipoImovel }}</td>
          <td>{{ i.endereco }}</td>
          <td class="text-right">{{ formatarNumero(i.areaConstruida, ' m²') }}</td>
        </tr>
      </tbody>
    </q-markup-table>
  </section>
</template>

<style scoped>
.vazio { border: 1px dashed var(--grp-interface); border-radius: 8px; padding: 2rem; text-align: center; color: var(--grp-texto-secundario); }
</style>
