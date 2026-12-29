<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useAcesso } from '../inicio/usuario'
import { formatarData } from '../receita/formato'
import { type Especie, useGravar, useProcesso } from './controleInterno'
import FormularioProcesso from './FormularioProcesso.vue'
import FormularioRegistro from './FormularioRegistro.vue'
import ListaArquivos from './ListaArquivos.vue'
import TabelaRegistros from './TabelaRegistros.vue'

const props = defineProps<{ id: number }>()
const router = useRouter()
const $q = useQuasar()
const { editar: podeEditar, completo: podeExcluir } = useAcesso('controle-interno')
const consulta = useProcesso(() => props.id)
const { gravar } = useGravar()
const p = computed(() => consulta.data.value?.processo)
const da = (especie: Especie) => (consulta.data.value?.registros ?? []).filter((r) => r.especie === especie)
const apontamentos = computed(() => da('APONTAMENTO'))
const pedidos = computed(() => da('PEDIDO'))
const alterando = ref(false)
const incluindo = ref(false)

function excluir() {
  $q.dialog({
    title: `Excluir ${p.value?.numero}?`,
    message: 'Os arquivos guardados no processo também são excluídos.',
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(async () => {
    const { erro } = await gravar({ metodo: 'DELETE', caminho: `/processos/${props.id}` }, true)
    if (erro) $q.notify({ message: erro, color: 'negative' })
    else void router.push('/controle-interno/processos')
  })
}
</script>

<template>
  <section class="q-gutter-y-md">
    <header>
      <q-btn flat dense no-caps color="primary" icon="sym_r_arrow_back" label="Processos do Tribunal" to="/controle-interno/processos" />
      <p class="sobretitulo q-mt-sm">Processo do Tribunal</p>
      <div class="cabecalho">
        <h1 class="titulo-pagina">{{ p?.numero ?? 'Processo' }}</h1>
        <div v-if="p" class="botoes">
          <q-btn v-if="podeExcluir" flat no-caps color="negative" icon="sym_r_delete" label="Excluir" @click="excluir" />
          <template v-if="podeEditar">
            <q-btn outline no-caps color="primary" icon="sym_r_edit" label="Alterar" @click="alterando = true" />
            <q-btn unelevated no-caps color="primary" icon="sym_r_add" label="Novo apontamento" @click="incluindo = true" />
          </template>
        </div>
      </div>
    </header>
    <p v-if="consulta.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="consulta.error.value" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />Não foi possível carregar: {{ consulta.error.value.message }}</p>
    <template v-else-if="p">
      <dl class="dados bg-creme">
        <div class="largo"><dt>Assunto</dt><dd>{{ p.assunto }}</dd></div>
        <div><dt>Tipo</dt><dd>{{ p.tipoNome }}</dd></div>
        <div v-if="p.exercicio"><dt>Exercício</dt><dd>{{ p.exercicio }}</dd></div>
        <div><dt>Resultado</dt><dd>{{ p.resultadoNome ?? 'Em andamento' }}<template v-if="p.dataDecisao">, em {{ formatarData(p.dataDecisao) }}</template></dd></div>
        <div v-if="p.relator"><dt>Relator</dt><dd>{{ p.relator }}</dd></div>
        <div v-if="p.fiscalizacao"><dt>Fiscalização</dt><dd>{{ p.fiscalizacao }}</dd></div>
        <div v-if="p.link"><dt>No site do Tribunal</dt><dd><a :href="p.link" target="_blank" rel="noopener noreferrer">Abrir o processo</a></dd></div>
        <div v-if="p.observacao" class="largo"><dt>Observação</dt><dd class="texto-livre">{{ p.observacao }}</dd></div>
      </dl>
      <section>
        <h2 class="titulo-secao">Apontamentos ({{ apontamentos.length }})</h2>
        <p v-if="!apontamentos.length" class="texto-secundario">Nenhum.</p>
        <TabelaRegistros v-else :registros="apontamentos" sem-processo />
      </section>
      <section v-if="pedidos.length">
        <h2 class="titulo-secao">Pedidos extraordinários ({{ pedidos.length }})</h2>
        <TabelaRegistros :registros="pedidos" pedidos />
      </section>
      <section>
        <h2 class="titulo-secao">Arquivos ({{ consulta.data.value!.arquivos.length }})</h2>
        <ListaArquivos :arquivos="consulta.data.value!.arquivos" dono="PROCESSO" :dono-id="id" :incluir="podeEditar" :excluir="podeExcluir" />
      </section>
    </template>
    <q-dialog v-model="alterando"><FormularioProcesso v-if="consulta.data.value" :detalhe="consulta.data.value" @fechar="alterando = false" @salvo="alterando = false" /></q-dialog>
    <q-dialog v-model="incluindo">
      <FormularioRegistro especie="APONTAMENTO" :processo-id="id" @fechar="incluindo = false" @salvo="(novo) => router.push(`/controle-interno/registros/${novo}`)" />
    </q-dialog>
  </section>
</template>

<style scoped>
.botoes { display: flex; flex-wrap: wrap; gap: 8px; }
.cabecalho { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 8px; }
.titulo-secao { font-size: 1.05rem; line-height: 1.5rem; font-weight: 600; margin: 8px 0; }
.dados { display: grid; grid-template-columns: repeat(auto-fit, minmax(200px, 1fr)); gap: 16px; margin: 12px 0 0; padding: 16px; border-radius: 8px; }
.dados .largo { grid-column: 1 / -1; }
.dados dt { color: var(--grp-texto-secundario); font-size: 0.85em; }
.dados dd { margin: 0; }
.texto-livre { white-space: pre-line; }
</style>
