<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useOrdenacao } from '../../componentes/ordenacao'
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { useAcesso } from '../inicio/usuario'
import { formatarData } from '../receita/formato'
import { semAcento, useProcessos } from './controleInterno'
import FormularioProcesso from './FormularioProcesso.vue'

/** Processos do TCE-SP em que a Defensoria é parte. */
const router = useRouter()
const podeEditar = useAcesso('controle-interno').editar
const lista = useProcessos()
const texto = ref<string | null>('')
const incluindo = ref(false)
const filtrados = computed(() => {
  const t = semAcento((texto.value ?? '').trim())
  return (lista.data.value ?? []).filter((p) => !t || semAcento([p.numero, p.tipoNome, p.exercicio, p.assunto, p.relator, p.resultadoNome].join(' ')).includes(t))
})
const { linhas, ordenacao } = useOrdenacao(() => filtrados.value, {
  numero: (p) => p.numero,
  exercicio: (p) => p.exercicio,
  assunto: (p) => p.assunto,
  resultado: (p) => p.resultadoNome,
  aberto: (p) => p.emAberto,
})
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between q-gutter-sm">
      <div><p class="sobretitulo">Controle Interno</p><h1 class="titulo-pagina">Processos do Tribunal</h1></div>
      <q-btn v-if="podeEditar" unelevated color="primary" no-caps icon="sym_r_add" label="Novo processo" @click="incluindo = true" />
    </header>
    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="lista.isError.value" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />Não foi possível carregar os processos.</p>
    <template v-else>
      <q-input v-model="texto" class="pesquisa" label="Pesquisar" outlined dense clearable clear-icon="sym_r_close">
        <template #prepend><q-icon name="sym_r_search" /></template>
      </q-input>
      <p v-if="!filtrados.length" class="texto-secundario">{{ lista.data.value?.length ? 'Nada encontrado com esse texto.' : 'Nenhum processo cadastrado.' }}</p>
      <q-markup-table v-else flat bordered dense wrap-cells class="tabela-grp">
        <thead>
          <tr>
            <ThOrdenavel :ordenacao="ordenacao" chave="numero">Processo</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="exercicio">Exercício</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="assunto">Assunto</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="resultado">Resultado</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="aberto" alinhar="right">Em aberto</ThOrdenavel>
          </tr>
        </thead>
        <tbody>
          <tr v-for="p in linhas" :key="p.id">
            <td class="text-no-wrap"><router-link :to="`/controle-interno/processos/${p.id}`" class="numero">{{ p.numero }}</router-link></td>
            <td>{{ p.exercicio }}</td>
            <td>{{ p.assunto }}<div class="texto-secundario detalhe">{{ p.tipoNome }}</div></td>
            <td>{{ p.resultadoNome ?? 'Em andamento' }}<div v-if="p.dataDecisao" class="texto-secundario detalhe">{{ formatarData(p.dataDecisao) }}</div></td>
            <td class="text-right">{{ p.emAberto }} de {{ p.registros }}</td>
          </tr>
        </tbody>
      </q-markup-table>
    </template>
    <q-dialog v-model="incluindo">
      <FormularioProcesso @fechar="incluindo = false" @salvo="(id) => router.push(`/controle-interno/processos/${id}`)" />
    </q-dialog>
  </section>
</template>

<style scoped>
.pesquisa { max-width: 420px; }
.numero { font-weight: 600; }
.detalhe { font-size: 0.85em; }
</style>
