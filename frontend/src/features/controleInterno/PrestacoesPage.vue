<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useOrdenacao } from '../../componentes/ordenacao'
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { useAcesso } from '../inicio/usuario'
import { useUnidadesGestoras } from '../receita/arrecadacao'
import { formatarData, hojeIso } from '../receita/formato'
import { type DetalhePrestacao, useGravar, usePrestacoes } from './controleInterno'
import PrazoTexto from './PrazoTexto.vue'

/** Prestações de contas anuais, por exercício e Unidade Gestora. */
const router = useRouter()
const podeEditar = useAcesso('controle-interno').editar
const lista = usePrestacoes()
const ugs = useUnidadesGestoras()
const { gravar, gravando } = useGravar()
const { linhas, ordenacao } = useOrdenacao(() => lista.data.value, {
  exercicio: (p) => p.exercicio,
  ug: (p) => p.unidadeGestora,
  prazo: (p) => p.prazo,
  documentos: (p) => (p.documentos ? p.resolvidos / p.documentos : 1),
  envio: (p) => p.enviadaEm,
})

const iniciando = ref(false)
const erro = ref<string | null>(null)
/** A prestação do ano que está acabando ou que acabou. */
const anoAtual = Number(hojeIso().slice(0, 4))
const nova = reactive<{ exercicio: number; unidadeGestoraId: number | null }>({ exercicio: anoAtual, unidadeGestoraId: null })
const anos = Array.from({ length: 6 }, (_, i) => anoAtual - i)
const opcoesUg = computed(() => (ugs.data.value ?? []).map((u) => ({ value: u.id, label: `${u.codigo} - ${u.nome}` })))
async function iniciar() {
  if (!nova.unidadeGestoraId) return void (erro.value = 'Escolha a Unidade Gestora.')
  const r = await gravar({ metodo: 'POST', caminho: '/prestacoes', dados: { ...nova } })
  erro.value = r.erro
  if (!r.erro) void router.push(`/controle-interno/prestacao-contas/${(r.resposta as DetalhePrestacao).prestacao.id}`)
}
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between q-gutter-sm">
      <div><p class="sobretitulo">Controle Interno</p><h1 class="titulo-pagina">Prestação de contas anual</h1></div>
      <q-btn v-if="podeEditar" unelevated color="primary" no-caps icon="sym_r_add" label="Iniciar prestação de contas" @click="iniciando = true" />
    </header>
    <p class="texto-secundario">Documentos que cada Unidade Gestora entrega ao TCE-SP todo ano, com responsável, prazo e arquivos.</p>
    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="lista.isError.value" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />Não foi possível carregar as prestações de contas.</p>
    <p v-else-if="!lista.data.value?.length" class="texto-secundario">Nenhuma prestação de contas iniciada.</p>
    <q-markup-table v-else flat bordered dense wrap-cells class="tabela-grp">
      <thead>
        <tr>
          <ThOrdenavel :ordenacao="ordenacao" chave="exercicio">Exercício</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="ug">Unidade Gestora</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="prazo">Prazo de entrega</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="documentos">Documentos resolvidos</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="envio">Envio</ThOrdenavel>
        </tr>
      </thead>
      <tbody>
        <tr v-for="p in linhas" :key="p.id">
          <td><router-link :to="`/controle-interno/prestacao-contas/${p.id}`" class="ano">{{ p.exercicio }}</router-link></td>
          <td>{{ p.unidadeGestora }}</td>
          <td><PrazoTexto :prazo="p.prazo" :situacao="p.situacaoPrazo" /></td>
          <td>{{ p.resolvidos }} de {{ p.documentos }}</td>
          <td>{{ p.enviadaEm ? `Enviada em ${formatarData(p.enviadaEm)}` : 'Em preparação' }}</td>
        </tr>
      </tbody>
    </q-markup-table>
    <q-dialog v-model="iniciando">
      <q-card class="dialogo" role="dialog" aria-labelledby="titulo-iniciar">
        <q-card-section><h2 id="titulo-iniciar" class="titulo-dialogo">Iniciar prestação de contas</h2></q-card-section>
        <q-card-section class="q-pt-none q-gutter-y-md">
          <p class="texto-secundario q-mb-none">O GRP traz a lista de documentos e o prazo definidos em Tabelas.</p>
          <q-select v-model="nova.exercicio" :options="anos" label="Exercício *" outlined dense />
          <q-select v-model="nova.unidadeGestoraId" :options="opcoesUg" label="Unidade Gestora *" emit-value map-options outlined dense />
          <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>
        </q-card-section>
        <q-card-actions align="right">
          <q-btn outline color="primary" no-caps label="Cancelar" @click="iniciando = false" />
          <q-btn unelevated color="primary" no-caps label="Iniciar" :loading="gravando" @click="iniciar" />
        </q-card-actions>
      </q-card>
    </q-dialog>
  </section>
</template>

<style scoped>
.ano { font-weight: 600; }
.dialogo { width: 520px; max-width: 95vw; }
</style>
