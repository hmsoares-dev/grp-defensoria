<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ErroApi } from '../../api/cliente'
import { useAcesso, useAdministradorGeral } from '../inicio/usuario'
import { formatarData, formatarMoeda } from '../receita/formato'
import AbaAndamento from './AbaAndamento.vue'
import AbaArquivosProcesso from './AbaArquivosProcesso.vue'
import AbaDocumento from './AbaDocumento.vue'
import AbaInstrumentos from './AbaInstrumentos.vue'
import AbaItensProcesso from './AbaItensProcesso.vue'
import AbaResultado from './AbaResultado.vue'
import FormularioProcesso from './FormularioProcesso.vue'
import { encerrado, FORMAS, type Processo, SITUACOES_PROCESSO, useExcluirProcesso, useProcesso } from './licitacoes'
import PublicacaoPncp from './PublicacaoPncp.vue'

type Aba = 'dados' | 'itens' | 'etp' | 'tr' | 'andamento' | 'resultado' | 'arquivos' | 'contratos' | 'pncp'

const props = defineProps<{ id?: number | null }>()
const router = useRouter()
const $q = useQuasar()
const processoId = computed(() => props.id ?? null)
const consulta = useProcesso(processoId)
const processo = computed(() => consulta.data.value ?? null)
const excluir = useExcluirProcesso()
const pode = useAcesso('licitacoes')
const geral = useAdministradorGeral()
const aba = ref<Aba>(props.id ? 'andamento' : 'dados')
const abaPedida = router.currentRoute.value.query.aba
const aviso = ref<string | null>(null)

const bloqueios = computed(() => processo.value?.pendencias.filter((p) => p.bloqueia).length ?? 0)

/** Pendências apontam para a aba onde se resolvem. */
function irPara(destino: string) {
  const mapa: Record<string, Aba> = { pesquisa: 'itens', preparatoria: 'andamento', fases: 'andamento' }
  aba.value = (mapa[destino] ?? destino) as Aba
}
if (props.id && typeof abaPedida === 'string') irPara(abaPedida)

function salvo(p: Processo) {
  if (!props.id) {
    router.push(`/licitacoes/processos/${p.resumo.id}`)
    return
  }
  aviso.value = `Processo ${p.resumo.numeroAno} salvo.`
}

function confirmarExclusao() {
  if (!processo.value) return
  $q.dialog({
    title: 'Excluir processo?',
    message: `O processo ${processo.value.resumo.numeroAno} será apagado. ${geral.value ? 'Se ele já foi publicado no PNCP, exclua primeiro a publicação, na aba PNCP.' : 'Só é possível na fase preparatória e antes de publicar no PNCP.'}`,
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(async () => {
    try {
      await excluir.mutateAsync(processo.value!.resumo.id)
      router.push('/licitacoes/processos')
    } catch (e) {
      $q.notify({ type: 'negative', message: e instanceof ErroApi ? e.message : 'Não foi possível excluir.' })
    }
  })
}
</script>

<template>
  <section class="q-gutter-y-md">
    <header>
      <q-btn flat dense no-caps color="primary" icon="sym_r_arrow_back" label="Voltar para os processos" to="/licitacoes/processos" />
      <p class="sobretitulo q-mt-sm">Planejamento e Licitações · Processo de contratação</p>
      <div class="row items-center justify-between">
        <h1 class="titulo-pagina">{{ processo ? `Processo ${processo.resumo.numeroAno}` : id ? 'Processo' : 'Novo processo de contratação' }}</h1>
        <q-btn
          v-if="processo && pode.completo.value && (geral || processo.resumo.fase === 'PREPARATORIA')"
          flat
          no-caps
          color="primary"
          icon="sym_r_delete"
          label="Excluir processo"
          @click="confirmarExclusao"
        />
      </div>
    </header>

    <p v-if="id && consulta.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="id && consulta.error.value" class="texto-alerta">Não foi possível carregar: {{ consulta.error.value.message }}</p>
    <template v-else>
      <div v-if="processo" class="cabecalho bg-creme">
        <div><span class="texto-secundario">Processo adm.</span> <span class="codigo">{{ processo.resumo.processoAdministrativo }}</span></div>
        <div>
          <span class="texto-secundario">Forma</span> {{ FORMAS[processo.resumo.forma] }} · {{ processo.resumo.modalidade }}
          <template v-if="processo.resumo.numeroCompra"> nº {{ processo.resumo.numeroCompra }}</template>
          <template v-if="processo.srp"> (SRP)</template>
        </div>
        <div><span class="texto-secundario">Fase</span> <strong>{{ processo.resumo.faseNome }}</strong></div>
        <div><span class="texto-secundario">Situação</span> {{ SITUACOES_PROCESSO[processo.resumo.situacao] }}</div>
        <div><span class="texto-secundario">Estimado</span> {{ formatarMoeda(processo.resumo.valorEstimado) }}</div>
        <div v-if="processo.resumo.valorHomologado">
          <span class="texto-secundario">Homologado</span> {{ formatarMoeda(processo.resumo.valorHomologado) }}
          <template v-if="processo.resumo.dataHomologacao"> em {{ formatarData(processo.resumo.dataHomologacao) }}</template>
        </div>
        <div>
          <span class="texto-secundario">PNCP</span>
          {{ processo.resumo.publicadoPncp ? `publicado (${processo.pncpAno}/${processo.pncpSequencial})` : 'não publicado' }}
        </div>
        <div class="linha"><span class="texto-secundario">Objeto</span> {{ processo.resumo.objeto }}</div>
      </div>

      <p v-if="processo && geral && encerrado(processo)" class="texto-secundario">
        Processo encerrado. Como Administrador Geral, você pode corrigir os dados ou reabrir o processo na aba Fases. O GRP pede a
        justificativa ao gravar.
      </p>
      <p v-if="aviso" role="status" class="aviso"><q-icon name="sym_r_check_circle" />{{ aviso }}</p>

      <q-tabs v-model="aba" align="left" no-caps active-color="primary" indicator-color="primary" class="abas" outside-arrows mobile-arrows>
        <q-tab name="dados" icon="sym_r_description" label="Dados" />
        <q-tab name="itens" icon="sym_r_price_check" label="Itens e pesquisa de preços" :disable="!processo" />
        <q-tab name="etp" icon="sym_r_lightbulb" label="ETP" :disable="!processo" />
        <q-tab name="tr" icon="sym_r_assignment" label="TR" :disable="!processo" />
        <q-tab name="andamento" icon="sym_r_timeline" label="Fases" :disable="!processo">
          <q-badge v-if="bloqueios && processo?.resumo.fase === 'PREPARATORIA'" color="negative" floating>{{ bloqueios }}</q-badge>
        </q-tab>
        <q-tab name="resultado" icon="sym_r_emoji_events" label="Resultado" :disable="!processo" />
        <q-tab name="arquivos" icon="sym_r_attach_file" label="Arquivos" :disable="!processo" />
        <q-tab name="contratos" icon="sym_r_contract" label="Contratos e atas" :disable="!processo" />
        <q-tab name="pncp" icon="sym_r_cloud_sync" label="PNCP" :disable="!processo" />
      </q-tabs>
      <p v-if="!processo" class="texto-secundario q-mt-sm">Salve os dados para incluir itens, ETP, TR e acompanhar as fases.</p>

      <q-tab-panels v-model="aba" animated keep-alive>
        <q-tab-panel name="dados" class="q-px-none q-pt-lg">
          <FormularioProcesso :key="processo?.resumo.id ?? 'novo'" :processo="processo" @salvo="salvo" @cancelar="router.push('/licitacoes/processos')" />
        </q-tab-panel>
        <template v-if="processo">
          <q-tab-panel name="itens" class="q-px-none q-pt-lg"><AbaItensProcesso :processo="processo" /></q-tab-panel>
          <q-tab-panel name="etp" class="q-px-none q-pt-lg"><AbaDocumento :processo="processo" tipo="ETP" /></q-tab-panel>
          <q-tab-panel name="tr" class="q-px-none q-pt-lg"><AbaDocumento :processo="processo" tipo="TR" /></q-tab-panel>
          <q-tab-panel name="andamento" class="q-px-none q-pt-lg">
            <AbaAndamento :key="`${processo.resumo.fase}-${processo.resumo.situacao}`" :processo="processo" @ir-para="irPara" />
          </q-tab-panel>
          <q-tab-panel name="resultado" class="q-px-none q-pt-lg"><AbaResultado :processo="processo" /></q-tab-panel>
          <q-tab-panel name="arquivos" class="q-px-none q-pt-lg"><AbaArquivosProcesso :processo="processo" /></q-tab-panel>
          <q-tab-panel name="contratos" class="q-px-none q-pt-lg"><AbaInstrumentos :processo="processo" /></q-tab-panel>
          <q-tab-panel name="pncp" class="q-px-none q-pt-lg">
            <p v-if="processo.resumo.fase === 'PREPARATORIA'" class="texto-secundario">
              A publicação no PNCP acontece a partir da fase de divulgação.
            </p>
            <PublicacaoPncp
              :base="`/licitacoes/processos/${processo.resumo.id}`"
              :pendente="processo.resumo.pncpPendente"
              :publicado="processo.resumo.publicadoPncp"
              o="a contratação"
            />
          </q-tab-panel>
        </template>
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
.linha { flex-basis: 100%; }
.abas { border-bottom: 1px solid var(--grp-interface); }
</style>
