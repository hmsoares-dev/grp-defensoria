<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import AbaAnexos from '../contratos/AbaAnexos.vue'
import BotaoExcluirOrigem from '../contratos/BotaoExcluirOrigem.vue'
import AbaExecucao from '../contratos/AbaExecucao.vue'
import { formatarData, formatarMoeda } from '../receita/formato'
import { type Despesa, origemDaDespesa, SITUACOES_DESPESA, useDespesa } from './despesas'
import AbaAtestesDespesa from './AbaAtestesDespesa.vue'
import FormularioDespesa from './FormularioDespesa.vue'

/** Sem id: nova despesa (só a primeira aba). Com id: despesa existente com execução financeira, atestes e anexos. */
const props = defineProps<{ id?: number | null }>()
const router = useRouter()

const despesaId = computed(() => props.id ?? null)
const consulta = useDespesa(despesaId)
const despesa = computed(() => consulta.data.value ?? null)
const origem = computed(() => (despesa.value ? origemDaDespesa(despesa.value) : null))
const aba = ref<'despesa' | 'execucao' | 'atestes' | 'anexos'>('despesa')
const aviso = ref<string | null>(null)

function salvo(d: Despesa) {
  if (!props.id) {
    router.push({ path: `/despesas/${d.id}`, query: { salvo: '1' } })
    return
  }
  aviso.value = `Despesa do processo ${d.processoAdministrativo} salva.`
}

if (router.currentRoute.value.query.salvo === '1') {
  aviso.value = 'Despesa cadastrada. Agora você pode incluir empenhos, notas de lançamento, atestes, pagamentos e anexos.'
}
</script>

<template>
  <section class="q-gutter-y-md">
    <header>
      <q-btn flat dense no-caps color="primary" icon="sym_r_arrow_back" label="Voltar para a pesquisa" to="/despesas" />
      <p class="sobretitulo q-mt-sm">Despesa sem contrato</p>
      <div class="row items-center justify-between">
        <h1 class="titulo-pagina">
          {{ id ? (despesa ? `Processo ${despesa.processoAdministrativo}` : 'Despesa sem contrato') : 'Nova despesa sem contrato' }}
        </h1>
        <BotaoExcluirOrigem v-if="origem" :base="origem.base" rotulo="Excluir despesa" lista="/despesas" />
      </div>
    </header>

    <p v-if="id && consulta.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="id && consulta.error.value" class="texto-alerta">
      Não foi possível carregar: {{ consulta.error.value.message }}
    </p>

    <template v-else>
      <div v-if="despesa" class="cabecalho bg-creme">
        <div><span class="texto-secundario">Estrutura</span> UG {{ despesa.unidadeGestora.codigo }} · {{ despesa.unidadeGestora.nome }}</div>
        <div><span class="texto-secundario">Status</span> {{ SITUACOES_DESPESA[despesa.situacao] }}</div>
        <div><span class="texto-secundario">Classificação</span> {{ despesa.classificacao?.descricao ?? '—' }}</div>
        <div><span class="texto-secundario">Valor total empenhado</span> <strong>{{ formatarMoeda(despesa.empenhado) }}</strong></div>
        <div class="objeto"><span class="texto-secundario">Objeto</span> {{ despesa.objeto }}</div>
      </div>

      <p v-if="aviso" role="status" class="aviso"><q-icon name="sym_r_check_circle" />{{ aviso }}</p>

      <q-tabs v-model="aba" align="left" no-caps active-color="primary" indicator-color="primary" class="abas">
        <q-tab name="despesa" icon="sym_r_description" label="Despesa sem contrato" />
        <q-tab name="execucao" icon="sym_r_payments" label="Execução financeira" :disable="!despesa" />
        <q-tab name="atestes" icon="sym_r_task_alt" label="Ateste de faturas" :disable="!despesa" />
        <q-tab name="anexos" icon="sym_r_attach_file" label="Anexos" :disable="!despesa" />
      </q-tabs>
      <p v-if="!despesa" class="texto-secundario q-mt-sm">Salve a despesa para incluir empenhos e anexos.</p>

      <q-tab-panels v-model="aba" animated keep-alive>
        <q-tab-panel name="despesa" class="q-px-none q-pt-lg">
          <FormularioDespesa
            :key="despesa?.id ?? 'nova'"
            :despesa="despesa"
            @salvo="salvo"
            @cancelar="router.push('/despesas')"
          />
          <p v-if="despesa" class="texto-secundario q-mt-md">
            Cadastrada por {{ despesa.criadoPor }} em {{ formatarData(despesa.criadoEm.slice(0, 10)) }}
            <template v-if="despesa.alteradoEm && despesa.alteradoEm.slice(0, 19) !== despesa.criadoEm.slice(0, 19)">
              · alterada por {{ despesa.alteradoPor }} em {{ formatarData(despesa.alteradoEm.slice(0, 10)) }}
            </template>
          </p>
        </q-tab-panel>
        <q-tab-panel v-if="origem" name="execucao" class="q-px-none q-pt-lg">
          <AbaExecucao :origem="origem" />
        </q-tab-panel>
        <q-tab-panel v-if="origem" name="atestes" class="q-px-none q-pt-lg">
          <AbaAtestesDespesa :base="origem.base" :fornecedores="despesa?.fornecedores" />
        </q-tab-panel>
        <q-tab-panel v-if="origem" name="anexos" class="q-px-none q-pt-lg">
          <AbaAnexos :base="origem.base" />
        </q-tab-panel>
      </q-tab-panels>
    </template>
  </section>
</template>

<style scoped>
.cabecalho {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem 2rem;
  padding: 0.75rem 1rem;
  border-radius: 8px;
  border-left: 4px solid var(--grp-interface);
}
.objeto { flex-basis: 100%; }
.abas { border-bottom: 1px solid var(--grp-interface); }
</style>
