<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ErroApi } from '../../api/cliente'
import { useAcesso } from '../inicio/usuario'
import { formatarData } from '../receita/formato'
import AbaContas from './AbaContas.vue'
import AbaContratos from './AbaContratos.vue'
import AbaCusto from './AbaCusto.vue'
import AbaDocumentos from './AbaDocumentos.vue'
import AbaGastos from './AbaGastos.vue'
import AbaObras from './AbaObras.vue'
import AbaVistorias from './AbaVistorias.vue'
import FormularioImovel from './FormularioImovel.vue'
import { formatarNumero, type Imovel, OCUPACOES, useCusto, useExcluirImovel, useImovel } from './imoveis'

/** Sem id: novo imóvel (só o cadastro). Com id: o imóvel com contratos, obras, contas, vistorias, documentos, gastos e custo. */
const props = defineProps<{ id?: number | null }>()
const router = useRouter()
const $q = useQuasar()
const podeExcluir = useAcesso('imoveis').completo

const imovelId = computed(() => props.id ?? null)
const consulta = useImovel(imovelId)
const imovel = computed(() => consulta.data.value ?? null)
const custo = useCusto(() => props.id ?? 0)
const avisos = computed(() => (props.id ? (custo.data.value?.avisos ?? []) : []))
const excluir = useExcluirImovel()

const ABAS = ['imovel', 'custo', 'contratos', 'obras', 'contas', 'documentos', 'vistorias', 'gastos'] as const
type Aba = (typeof ABAS)[number]
const abaDaRota = () => {
  const a = router.currentRoute.value.query.aba
  return ABAS.includes(a as Aba) ? (a as Aba) : 'imovel'
}
const aba = ref<Aba>(abaDaRota())
watch(() => router.currentRoute.value.query.aba, () => (aba.value = abaDaRota()))
const aviso = ref<string | null>(router.currentRoute.value.query.salvo === '1' ? 'Imóvel cadastrado. Agora ligue os contratos e cadastre as contas, documentos e vistorias.' : null)
const erro = ref<string | null>(null)

function salvo(i: Imovel) {
  if (!props.id) {
    router.push({ path: `/imoveis/${i.id}`, query: { salvo: '1' } })
    return
  }
  aviso.value = `Imóvel “${i.nome}” salvo.`
}

function confirmarExclusao() {
  const i = imovel.value
  if (!i) return
  erro.value = null
  $q.dialog({
    title: 'Excluir este imóvel?',
    message: `“${i.nome}” só pode ser excluído se não tiver contratos, obras, contas, documentos, vistorias ou gastos. Com histórico, desative-o.`,
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(async () => {
    try {
      await excluir.mutateAsync(i.id)
      router.push('/imoveis/pesquisa')
    } catch (e) {
      erro.value = e instanceof ErroApi ? e.message : 'Não foi possível excluir o imóvel.'
    }
  })
}
</script>

<template>
  <section class="q-gutter-y-md">
    <header>
      <q-btn flat dense no-caps color="primary" icon="sym_r_arrow_back" label="Voltar para a pesquisa" to="/imoveis/pesquisa" />
      <p class="sobretitulo q-mt-sm">Imóveis</p>
      <div class="row items-center justify-between">
        <h1 class="titulo-pagina">{{ id ? (imovel?.nome ?? 'Imóvel') : 'Novo imóvel' }}</h1>
        <q-btn v-if="imovel && podeExcluir" flat no-caps color="negative" icon="sym_r_delete" label="Excluir imóvel" @click="confirmarExclusao" />
      </div>
    </header>

    <p v-if="id && consulta.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="id && consulta.error.value" class="texto-alerta">Não foi possível carregar: {{ consulta.error.value.message }}</p>

    <template v-else>
      <div v-if="imovel" class="cabecalho bg-creme">
        <div>
          <q-icon :name="OCUPACOES[imovel.ocupacao].icone" color="primary" class="q-mr-xs" />
          <strong>{{ imovel.tipoImovel }}</strong>
          <q-badge v-if="!imovel.ativo" color="grey-7" label="Fora de uso" class="q-ml-xs" />
        </div>
        <div><q-icon name="sym_r_map" color="primary" class="q-mr-xs" />{{ imovel.regional ?? 'Sem regional' }}</div>
        <div v-if="imovel.unidades.length">
          <span class="texto-secundario">{{ imovel.unidades.length > 1 ? 'Unidades' : 'Unidade' }}</span>
          <template v-for="(un, n) in imovel.unidades" :key="un.id">{{ n ? ', ' : ' ' }}<router-link :to="`/unidades/${un.id}`">{{ un.nome }}</router-link></template>
        </div>
        <div><span class="texto-secundario">Município</span> {{ imovel.municipio }}/{{ imovel.uf }}</div>
        <div><span class="texto-secundario">Área construída</span> {{ formatarNumero(imovel.areaConstruida, ' m²') }}</div>
        <div v-if="imovel.dataOcupacao"><span class="texto-secundario">Desde</span> {{ formatarData(imovel.dataOcupacao) }}</div>
      </div>

      <div v-if="avisos.length" class="avisos">
        <p
          v-for="(a, i) in avisos"
          :key="i"
          class="aviso q-my-xs"
          :class="{ 'aviso--alerta': a.gravidade === 'VENCIDO' }"
          role="status"
        >
          <q-icon :name="a.gravidade === 'VENCIDO' ? 'sym_r_error' : 'sym_r_warning'" />
          {{ a.mensagem }}
          <q-btn flat dense no-caps size="sm" color="primary" label="Ver" class="q-ml-sm" @click="aba = a.aba as typeof aba" />
        </p>
      </div>

      <p v-if="aviso" role="status" class="aviso"><q-icon name="sym_r_check_circle" />{{ aviso }}</p>
      <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>

      <q-tabs v-model="aba" align="left" no-caps active-color="primary" indicator-color="primary" class="abas" outside-arrows mobile-arrows>
        <q-tab name="imovel" icon="sym_r_apartment" label="Dados do imóvel" />
        <q-tab name="custo" icon="sym_r_payments" label="Quanto custa" :disable="!imovel" />
        <q-tab name="contratos" icon="sym_r_description" label="Contratos" :disable="!imovel" />
        <q-tab name="obras" icon="sym_r_construction" label="Obras" :disable="!imovel" />
        <q-tab name="contas" icon="sym_r_bolt" label="Contas e faturas" :disable="!imovel" />
        <q-tab name="documentos" icon="sym_r_verified" label="AVCB e alvarás" :disable="!imovel" />
        <q-tab name="vistorias" icon="sym_r_fact_check" label="Vistorias" :disable="!imovel" />
        <q-tab name="gastos" icon="sym_r_chair" label="Implantação e adaptação" :disable="!imovel" />
      </q-tabs>
      <p v-if="!imovel" class="texto-secundario q-mt-sm">Salve o imóvel para ligar contratos e obras e lançar contas, documentos e gastos.</p>

      <q-tab-panels v-model="aba" animated keep-alive>
        <q-tab-panel name="imovel" class="q-px-none q-pt-lg">
          <FormularioImovel :key="imovel?.id ?? 'novo'" :imovel="imovel" @salvo="salvo" @cancelar="router.push('/imoveis/pesquisa')" />
          <p v-if="imovel" class="texto-secundario q-mt-md">
            Cadastrado por {{ imovel.criadoPor }} em {{ formatarData(imovel.criadoEm.slice(0, 10)) }}
            <template v-if="imovel.alteradoEm && imovel.alteradoEm.slice(0, 19) !== imovel.criadoEm.slice(0, 19)">
              · alterado por {{ imovel.alteradoPor }} em {{ formatarData(imovel.alteradoEm.slice(0, 10)) }}
            </template>
          </p>
        </q-tab-panel>
        <q-tab-panel v-if="imovel" name="custo" class="q-px-none q-pt-lg"><AbaCusto :imovel="imovel" /></q-tab-panel>
        <q-tab-panel v-if="imovel" name="contratos" class="q-px-none q-pt-lg"><AbaContratos :imovel="imovel" /></q-tab-panel>
        <q-tab-panel v-if="imovel" name="obras" class="q-px-none q-pt-lg"><AbaObras :imovel="imovel" /></q-tab-panel>
        <q-tab-panel v-if="imovel" name="contas" class="q-px-none q-pt-lg"><AbaContas :imovel="imovel" /></q-tab-panel>
        <q-tab-panel v-if="imovel" name="documentos" class="q-px-none q-pt-lg"><AbaDocumentos :imovel="imovel" /></q-tab-panel>
        <q-tab-panel v-if="imovel" name="vistorias" class="q-px-none q-pt-lg"><AbaVistorias :imovel="imovel" /></q-tab-panel>
        <q-tab-panel v-if="imovel" name="gastos" class="q-px-none q-pt-lg"><AbaGastos :imovel="imovel" /></q-tab-panel>
      </q-tab-panels>
    </template>
  </section>
</template>

<style scoped>
.cabecalho { display: flex; flex-wrap: wrap; gap: 0.5rem 2rem; padding: 0.75rem 1rem; border-radius: 8px; align-items: center; }
.abas { border-bottom: 1px solid var(--grp-interface); }
</style>
