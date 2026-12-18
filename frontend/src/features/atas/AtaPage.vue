<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ErroApi } from '../../api/cliente'
import AbaAnexos from '../contratos/AbaAnexos.vue'
import { FORMAS_CONTRATACAO } from '../contratos/contratos'
import SeloVencimento from '../contratos/SeloVencimento.vue'
import { useUsuarioAtual } from '../inicio/usuario'
import { formatarData, formatarMoeda } from '../receita/formato'
import AbaContratos from './AbaContratos.vue'
import AbaItens from './AbaItens.vue'
import AbaPedidos from './AbaPedidos.vue'
import { type Ata, SITUACOES_ATA, TIPOS_ATA, useAta, useExcluirAta } from './atas'
import FormularioAta from './FormularioAta.vue'

/** Sem id: nova ARP (só a primeira aba). Com id: ARP existente com todas as abas do sistema atual. */
const props = defineProps<{ id?: number | null }>()
const router = useRouter()
const $q = useQuasar()

const ataId = computed(() => props.id ?? null)
const consulta = useAta(ataId)
const ata = computed(() => consulta.data.value ?? null)
const aba = ref<'ata' | 'itens' | 'consumo' | 'contratos' | 'anexos'>('ata')
const aviso = ref<string | null>(null)
const excluir = useExcluirAta()
const usuario = useUsuarioAtual()
const podeExcluir = computed(() =>
  (usuario.data.value?.perfis ?? []).some((p) => p === 'GESTOR' || p === 'ADMINISTRADOR'),
)

function salvo(a: Ata) {
  if (!props.id) {
    router.push({ path: `/atas/${a.id}`, query: { salvo: '1' } })
    return
  }
  aviso.value = `ARP ${a.numeroFormatado} salva.`
}

if (router.currentRoute.value.query.salvo === '1') {
  aviso.value = 'ARP cadastrada. Agora inclua os itens registrados na aba “Itens”.'
}

function confirmarExclusao() {
  if (!ata.value) return
  $q.dialog({
    title: 'Excluir ARP?',
    message: `A ARP ${ata.value.numeroFormatado} será apagada. Só é possível enquanto não tiver itens, contratos nem anexos.`,
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(async () => {
    try {
      await excluir.mutateAsync(ata.value!.id)
      router.push('/atas')
    } catch (e) {
      $q.notify({ type: 'negative', message: e instanceof ErroApi ? e.message : 'Não foi possível excluir.' })
    }
  })
}
</script>

<template>
  <section class="q-gutter-y-md">
    <header>
      <q-btn flat dense no-caps color="primary" icon="sym_r_arrow_back" label="Voltar para a pesquisa" to="/atas" />
      <p class="sobretitulo q-mt-sm">Atas de Registro de Preço</p>
      <div class="row items-center justify-between">
        <h1 class="titulo-pagina">{{ id ? (ata ? `ARP ${ata.numeroFormatado}` : 'ARP') : 'Nova ARP' }}</h1>
        <q-btn v-if="ata && podeExcluir" flat no-caps color="primary" icon="sym_r_delete" label="Excluir ARP" @click="confirmarExclusao" />
      </div>
    </header>

    <p v-if="id && consulta.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="id && consulta.error.value" class="texto-alerta">Não foi possível carregar: {{ consulta.error.value.message }}</p>

    <template v-else>
      <div v-if="ata" class="cabecalho bg-creme">
        <div><span class="texto-secundario">Processo</span> <span class="codigo">{{ ata.processoAdministrativo }}</span></div>
        <div><span class="texto-secundario">Tipo</span> {{ TIPOS_ATA[ata.tipo] }}</div>
        <div><span class="texto-secundario">Status</span> {{ SITUACOES_ATA[ata.situacao] }}</div>
        <div>
          <span class="texto-secundario">Vigência</span> {{ formatarData(ata.dataInicioVigencia) }} a {{ formatarData(ata.dataFinal) }}
          <SeloVencimento :alerta="ata.alerta" :dias="ata.diasParaVencimento" />
        </div>
        <div><span class="texto-secundario">Contratação</span> {{ FORMAS_CONTRATACAO[ata.formaContratacao] }}<template v-if="ata.modalidade"> · {{ ata.modalidade.descricao }}</template></div>
        <div><span class="texto-secundario">Registrado</span> {{ formatarMoeda(ata.valorRegistrado) }}</div>
        <div><span class="texto-secundario">Pedido</span> {{ formatarMoeda(ata.valorPedido) }}</div>
        <div class="linha"><span class="texto-secundario">Fornecedor(es)</span> {{ ata.fornecedores.map((f) => f.nome).join('; ') }}</div>
        <div class="linha"><span class="texto-secundario">Objeto</span> {{ ata.objeto }}</div>
      </div>

      <p v-if="aviso" role="status" class="aviso"><q-icon name="sym_r_check_circle" />{{ aviso }}</p>

      <q-tabs v-model="aba" align="left" no-caps active-color="primary" indicator-color="primary" class="abas">
        <q-tab name="ata" icon="sym_r_description" label="Registro de preço" />
        <q-tab name="itens" icon="sym_r_inventory_2" label="Itens" :disable="!ata" />
        <q-tab name="consumo" icon="sym_r_shopping_cart" label="Consumo (pedidos)" :disable="!ata" />
        <q-tab name="contratos" icon="sym_r_contract" label="Contratos" :disable="!ata" />
        <q-tab name="anexos" icon="sym_r_attach_file" label="Anexos" :disable="!ata" />
      </q-tabs>
      <p v-if="!ata" class="texto-secundario q-mt-sm">Salve a ARP para incluir itens, pedidos, contratos e anexos.</p>

      <q-tab-panels v-model="aba" animated keep-alive>
        <q-tab-panel name="ata" class="q-px-none q-pt-lg">
          <FormularioAta :key="ata?.id ?? 'nova'" :ata="ata" @salvo="salvo" @cancelar="router.push('/atas')" />
          <p v-if="ata" class="texto-secundario q-mt-md">
            Cadastrada por {{ ata.criadoPor }} em {{ formatarData(ata.criadoEm.slice(0, 10)) }}
            <template v-if="ata.alteradoEm && ata.alteradoEm.slice(0, 19) !== ata.criadoEm.slice(0, 19)">
              · alterada por {{ ata.alteradoPor }} em {{ formatarData(ata.alteradoEm.slice(0, 10)) }}
            </template>
          </p>
        </q-tab-panel>
        <q-tab-panel v-if="ata" name="itens" class="q-px-none q-pt-lg">
          <AbaItens :ata="ata" />
        </q-tab-panel>
        <q-tab-panel v-if="ata" name="consumo" class="q-px-none q-pt-lg">
          <AbaPedidos :ata="ata" />
        </q-tab-panel>
        <q-tab-panel v-if="ata" name="contratos" class="q-px-none q-pt-lg">
          <AbaContratos :ata="ata" />
        </q-tab-panel>
        <q-tab-panel v-if="ata" name="anexos" class="q-px-none q-pt-lg">
          <AbaAnexos :base="`/atas/${ata.id}`" />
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
.linha { flex-basis: 100%; }
.abas { border-bottom: 1px solid var(--grp-interface); }
</style>
