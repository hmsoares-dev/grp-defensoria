<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ErroApi } from '../../api/cliente'
import { useUsuarioAtual } from '../inicio/usuario'
import { formatarData, formatarMoeda } from '../receita/formato'
import AbaAudesp from './AbaAudesp.vue'
import AbaCronograma from './AbaCronograma.vue'
import AbaDiario from './AbaDiario.vue'
import AbaMedicoes from './AbaMedicoes.vue'
import AbaPlanilha from './AbaPlanilha.vue'
import AbaRecebimento from './AbaRecebimento.vue'
import AbaSituacoes from './AbaSituacoes.vue'
import FormularioObra from './FormularioObra.vue'
import { type Obra, useExcluirObra, useObra } from './obras'
import SeloSituacao from './SeloSituacao.vue'

/** Sem id: nova obra (só a aba de cadastro). Com id: obra com situações e envio ao TCE-SP. */
const props = defineProps<{ id?: number | null }>()
const router = useRouter()
const $q = useQuasar()
const usuario = useUsuarioAtual()
const podeExcluir = computed(() =>
  (usuario.data.value?.perfis ?? []).some((p) => p === 'GESTOR' || p === 'ADMINISTRADOR'),
)

const obraId = computed(() => props.id ?? null)
const consulta = useObra(obraId)
const obra = computed(() => consulta.data.value ?? null)
const excluir = useExcluirObra()

const ABAS = ['obra', 'situacoes', 'planilha', 'cronograma', 'medicoes', 'diario', 'recebimento', 'audesp'] as const
type Aba = (typeof ABAS)[number]
const abaInicial = router.currentRoute.value.query.aba
const aba = ref<Aba>(ABAS.includes(abaInicial as Aba) ? (abaInicial as Aba) : 'obra')
const aviso = ref<string | null>(null)
const erro = ref<string | null>(null)

function salvo(o: Obra) {
  if (!props.id) {
    router.push({ path: `/obras/${o.id}`, query: { salvo: '1' } })
    return
  }
  aviso.value = `Obra “${o.nome}” salva.`
}

if (router.currentRoute.value.query.salvo === '1') {
  aviso.value = 'Obra cadastrada. Agora registre a situação e confira o envio ao TCE-SP.'
}

function confirmarExclusao() {
  const o = obra.value
  if (!o) return
  erro.value = null
  $q.dialog({
    title: 'Excluir esta obra?',
    message: `“${o.nome}”, o histórico de situações, a planilha, o cronograma, as medições, o diário e o recebimento serão apagados. O contrato continua no módulo Contratos.`,
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(async () => {
    try {
      await excluir.mutateAsync(o.id)
      router.push('/obras')
    } catch (e) {
      erro.value = e instanceof ErroApi ? e.message : 'Não foi possível excluir a obra.'
    }
  })
}
</script>

<template>
  <section class="q-gutter-y-md">
    <header>
      <q-btn flat dense no-caps color="primary" icon="sym_r_arrow_back" label="Voltar para a pesquisa" to="/obras" />
      <p class="sobretitulo q-mt-sm">Obras</p>
      <div class="row items-center justify-between">
        <h1 class="titulo-pagina">{{ id ? (obra?.nome ?? 'Obra') : 'Nova obra' }}</h1>
        <q-btn
          v-if="obra && podeExcluir"
          flat
          no-caps
          color="negative"
          icon="sym_r_delete"
          label="Excluir obra"
          @click="confirmarExclusao"
        />
      </div>
    </header>

    <p v-if="id && consulta.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="id && consulta.error.value" class="texto-alerta">
      Não foi possível carregar: {{ consulta.error.value.message }}
    </p>

    <template v-else>
      <div v-if="obra" class="cabecalho bg-creme">
        <div><span class="texto-secundario">Contrato</span> {{ obra.contrato.numeroAno }}</div>
        <div><span class="texto-secundario">UG</span> {{ obra.contrato.unidadeGestoraCodigo }}</div>
        <div><span class="texto-secundario">Valor atualizado</span> <strong>{{ formatarMoeda(obra.contrato.valorAtual) }}</strong></div>
        <div>
          <span class="texto-secundario">Situação</span>
          <SeloSituacao :grupo="obra.grupo" :descricao="obra.situacaoAtual?.descricao" class="q-mx-sm" />
          <span v-if="obra.situacaoAtual" class="texto-secundario">
            {{ obra.situacaoAtual.codigo }} - {{ obra.situacaoAtual.descricao }} ({{ formatarData(obra.situacaoAtual.dataSituacao) }})
          </span>
        </div>
        <div v-if="obra.dataPrevistaTermino">
          <span class="texto-secundario">Término previsto</span> {{ formatarData(obra.dataPrevistaTermino) }}
        </div>
      </div>

      <p v-if="aviso" role="status" class="aviso"><q-icon name="sym_r_check_circle" />{{ aviso }}</p>
      <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>

      <q-tabs v-model="aba" align="left" no-caps active-color="primary" indicator-color="primary" class="abas">
        <q-tab name="obra" icon="sym_r_construction" label="Dados da obra" />
        <q-tab name="situacoes" icon="sym_r_timeline" label="Situação" :disable="!obra" />
        <q-tab name="planilha" icon="sym_r_table_view" label="Planilha orçamentária" :disable="!obra" />
        <q-tab name="cronograma" icon="sym_r_calendar_month" label="Cronograma" :disable="!obra" />
        <q-tab name="medicoes" icon="sym_r_straighten" label="Medições" :disable="!obra" />
        <q-tab name="diario" icon="sym_r_menu_book" label="Diário de obra" :disable="!obra" />
        <q-tab name="recebimento" icon="sym_r_handshake" label="Recebimento" :disable="!obra" />
        <q-tab name="audesp" icon="sym_r_cloud_upload" label="Envio ao TCE-SP" :disable="!obra" />
      </q-tabs>
      <p v-if="!obra" class="texto-secundario q-mt-sm">Salve a obra para registrar a situação e gerar os arquivos do TCE-SP.</p>

      <q-tab-panels v-model="aba" animated keep-alive>
        <q-tab-panel name="obra" class="q-px-none q-pt-lg">
          <FormularioObra :key="obra?.id ?? 'nova'" :obra="obra" @salvo="salvo" @cancelar="router.push('/obras')" />
          <p v-if="obra" class="texto-secundario q-mt-md">
            Cadastrada por {{ obra.criadoPor }} em {{ formatarData(obra.criadoEm.slice(0, 10)) }}
            <template v-if="obra.alteradoEm.slice(0, 19) !== obra.criadoEm.slice(0, 19)">
              · alterada por {{ obra.alteradoPor }} em {{ formatarData(obra.alteradoEm.slice(0, 10)) }}
            </template>
          </p>
        </q-tab-panel>
        <q-tab-panel v-if="obra" name="situacoes" class="q-px-none q-pt-lg">
          <AbaSituacoes :obra="obra" />
        </q-tab-panel>
        <q-tab-panel v-if="obra" name="planilha" class="q-px-none q-pt-lg">
          <AbaPlanilha :obra="obra" />
        </q-tab-panel>
        <q-tab-panel v-if="obra" name="cronograma" class="q-px-none q-pt-lg">
          <AbaCronograma :obra="obra" />
        </q-tab-panel>
        <q-tab-panel v-if="obra" name="medicoes" class="q-px-none q-pt-lg">
          <AbaMedicoes :obra="obra" />
        </q-tab-panel>
        <q-tab-panel v-if="obra" name="diario" class="q-px-none q-pt-lg">
          <AbaDiario :obra="obra" />
        </q-tab-panel>
        <q-tab-panel v-if="obra" name="recebimento" class="q-px-none q-pt-lg">
          <AbaRecebimento :obra="obra" />
        </q-tab-panel>
        <q-tab-panel v-if="obra" name="audesp" class="q-px-none q-pt-lg">
          <AbaAudesp :obra="obra" />
        </q-tab-panel>
      </q-tab-panels>
    </template>
  </section>
</template>

<style scoped>
.cabecalho {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.5rem 2rem;
  padding: 0.75rem 1rem;
  border-radius: 8px;
  border-left: 4px solid var(--grp-interface);
}
.abas { border-bottom: 1px solid var(--grp-interface); }
</style>
