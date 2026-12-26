<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { useAcesso } from '../inicio/usuario'
import { formatarData, formatarMoeda, hojeIso } from '../receita/formato'
import {
  type DadosItemPca,
  dadosDoItemPca,
  EXECUCOES,
  type ItemPca,
  opcoesPncp,
  rotulos,
  SITUACOES_PCA,
  SITUACOES_PNCP_ITEM,
  TIPOS_ITEM,
  useAcaoPca,
  useDominios,
  useExcluirItemPca,
  usePca,
  useSalvarItemPca,
} from '../licitacoes/licitacoes'
import CampoClasse from './CampoClasse.vue'
import CampoPdm from './CampoPdm.vue'
import PublicacaoPncp from '../licitacoes/PublicacaoPncp.vue'
import { baixarArquivo } from '../obras/obras'

const props = defineProps<{ id: number }>()
const $q = useQuasar()
const consulta = usePca(() => props.id)
const pca = computed(() => consulta.data.value ?? null)
const dominios = useDominios()
const acao = useAcaoPca(() => props.id)
const salvarItem = useSalvarItemPca(() => props.id)
const excluirItem = useExcluirItemPca(() => props.id)
const pode = useAcesso('pca')
const aprova = useAcesso('pca.aprovacao')
const reabre = useAcesso('pca.reabertura')

const aba = ref<'itens' | 'pncp'>('itens')
const verExcluidos = ref(false)
const erro = ref<string | null>(null)
const publicado = computed(() => !!pca.value?.resumo.pncpSequencial)
/** Só em elaboração dá para incluir, alterar ou excluir itens. */
const aberto = computed(() => pca.value?.resumo.situacao === 'ELABORACAO')
const itens = computed(() => (pca.value?.itens ?? []).filter((i) => verExcluidos.value || !i.excluido))

// ---------- Item (incluir/alterar) ----------
const dialogo = ref(false)
const editando = ref<ItemPca | null>(null)
const form = reactive<DadosItemPca>(dadosDoItemPca(null, new Date().getFullYear()))

function abrirItem(i: ItemPca | null) {
  editando.value = i
  Object.assign(form, dadosDoItemPca(i, pca.value?.resumo.ano ?? new Date().getFullYear()))
  erro.value = null
  dialogo.value = true
}

async function gravarItem() {
  erro.value = null
  try {
    await salvarItem.mutateAsync({ id: editando.value?.id ?? null, versao: editando.value?.versao ?? null, dados: form })
    dialogo.value = false
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
  }
}

function removerItem(i: ItemPca) {
  $q.dialog({
    title: `Excluir o item ${i.numeroItem}?`,
    message: i.pncpSituacao === 'NAO_ENVIADO' ? 'Motivo da exclusão:' : 'O item já está no PNCP. Informe a justificativa que será enviada:',
    prompt: { model: '', type: 'textarea', outlined: true },
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(async (justificativa: string) => {
    try {
      await excluirItem.mutateAsync({ id: i.id, justificativa })
    } catch (e) {
      $q.notify({ type: 'negative', message: e instanceof ErroApi ? e.message : 'Não foi possível excluir.' })
    }
  })
}

// ---------- Aprovação ----------
const aprovando = ref(false)
const aprovacao = reactive({ data: hojeIso(), ato: '', autoridade: '' })

async function executar(tipo: 'aprovacao' | 'reabertura' | 'reabertura-publicado', corpo?: unknown) {
  await tentar(() => acao.mutateAsync({ tipo, corpo }))
}

async function tentar(fazer: () => Promise<unknown>) {
  erro.value = null
  try {
    await fazer()
    aprovando.value = false
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível concluir.'
  }
}

function reabrirPublicado() {
  $q.dialog({
    title: 'Reabrir o PCA publicado?',
    message:
      'O PCA volta para elaboração e aceita inclusões e alterações. Depois será preciso aprovar e publicar de novo no PNCP. Informe o motivo da reabertura:',
    prompt: { model: '', type: 'textarea', outlined: true },
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Reabrir', unelevated: true, color: 'primary' },
  }).onOk((motivo: string) => executar('reabertura-publicado', { motivo }))
}

async function baixarPlanilha() {
  try {
    await baixarArquivo(`/pca/planos/${props.id}/planilha`, 'pca.xlsx')
  } catch (e) {
    $q.notify({ type: 'negative', message: e instanceof ErroApi ? e.message : 'Não foi possível gerar a planilha.' })
  }
}

function editarObservacao() {
  const versao = pca.value!.versao
  $q.dialog({
    title: 'Observação do PCA',
    prompt: { model: pca.value?.observacao ?? '', type: 'textarea', outlined: true },
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Salvar', unelevated: true, color: 'primary' },
  }).onOk((observacao: string) => tentar(() => acao.mutateAsync({ tipo: 'observacao', versao, corpo: { observacao } })))
}

const colunas = [
  { name: 'n', label: 'Nº', field: 'numeroItem', align: 'left' as const, sortable: true },
  { name: 'descricao', label: 'Item', field: 'titulo', align: 'left' as const, sortable: true },
  { name: 'categoria', label: 'Categoria', field: 'categoria', align: 'left' as const, sortable: true },
  { name: 'qtde', label: 'Quantidade', field: 'quantidade', align: 'right' as const, sortable: true },
  { name: 'valor', label: 'Valor total / orçamento do exercício', field: 'valorTotal', align: 'right' as const, sortable: true },
  { name: 'data', label: 'Data desejada', field: 'dataDesejada', align: 'left' as const, sortable: true },
  { name: 'execucao', label: 'Execução', field: (i: ItemPca) => EXECUCOES[i.execucao], align: 'left' as const, sortable: true },
  { name: 'pncp', label: 'PNCP', field: (i: ItemPca) => SITUACOES_PNCP_ITEM[i.pncpSituacao], align: 'left' as const, sortable: true },
  { name: 'acoes', label: '', field: 'id', align: 'right' as const },
]
</script>

<template>
  <section class="q-gutter-y-md">
    <header>
      <q-btn flat dense no-caps color="primary" icon="sym_r_arrow_back" label="Voltar para os PCAs" to="/pca" />
      <p class="sobretitulo q-mt-sm">Plano de Contratações Anual</p>
      <h1 class="titulo-pagina">{{ pca ? `PCA ${pca.resumo.ano} · ${pca.resumo.unidadeGestora.sigla ?? pca.resumo.unidadeGestora.codigo}` : 'PCA' }}</h1>
    </header>

    <p v-if="consulta.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="consulta.error.value" class="texto-alerta">Não foi possível carregar: {{ consulta.error.value.message }}</p>
    <template v-else-if="pca">
      <div class="cabecalho bg-creme">
        <div><span class="texto-secundario">UG</span> {{ pca.resumo.unidadeGestora.codigo }} · {{ pca.resumo.unidadeGestora.nome }}</div>
        <div><span class="texto-secundario">Situação</span> <strong>{{ SITUACOES_PCA[pca.resumo.situacao] }}</strong></div>
        <div v-if="pca.resumo.dataAprovacao">
          <span class="texto-secundario">Aprovado em</span> {{ formatarData(pca.resumo.dataAprovacao) }} · {{ pca.resumo.atoAprovacao }}
          · {{ pca.resumo.autoridadeAprovacao }} (registrado por {{ pca.aprovadoPor }})
        </div>
        <div><span class="texto-secundario">Itens</span> {{ pca.resumo.itens }}</div>
        <div><span class="texto-secundario">Valor total</span> {{ formatarMoeda(pca.resumo.valorTotal) }}</div>
        <div><span class="texto-secundario">No exercício</span> {{ formatarMoeda(pca.resumo.valorExercicio) }}</div>
        <div class="linha">
          <span class="texto-secundario">Observação</span> {{ pca.observacao || '—' }}
          <q-btn v-if="pode.editar.value" flat dense round size="sm" color="primary" icon="sym_r_edit" aria-label="Editar observação" @click="editarObservacao" />
        </div>
      </div>

      <div class="row q-col-gutter-md">
        <div class="col-12 col-md-6">
          <div class="quadro">
            <div class="texto-secundario">Por categoria</div>
            <div v-for="c in pca.porCategoria" :key="c.categoria" class="row justify-between">
              <span>{{ c.nome }} ({{ c.itens }})</span><span class="codigo">{{ formatarMoeda(c.valor) }}</span>
            </div>
          </div>
        </div>
        <div class="col-12 col-md-6">
          <div class="quadro">
            <div class="texto-secundario">Execução do plano</div>
            <div v-for="e in rotulos(EXECUCOES)" :key="e.value" class="row justify-between">
              <span>{{ e.label }}</span><span>{{ pca.porExecucao[e.value] ?? 0 }} item(ns)</span>
            </div>
          </div>
        </div>
      </div>

      <p v-if="erro" role="alert" class="texto-alerta">{{ erro }}</p>

      <p v-if="!aberto" class="aviso-fechado">
        <q-icon name="sym_r_lock" size="sm" />
        <template v-if="pca.resumo.situacao === 'APROVADO'">
          PCA aprovado e fechado para inclusões. Publique no PNCP (aba PNCP) ou reabra para ajustes antes da publicação.
        </template>
        <template v-else>
          PCA publicado no PNCP e fechado para inclusões. Só o Administrador ou o perfil Master pode reabri-lo.
        </template>
      </p>
      <div v-if="pca.reabertoPor" class="texto-secundario">
        Reaberto depois de publicado por {{ pca.reabertoPor }} em {{ pca.reabertoEm ? new Date(pca.reabertoEm).toLocaleString('pt-BR') : '' }}: {{ pca.motivoReabertura }}
      </div>

      <div v-if="pca.pendencias.length && pca.resumo.situacao !== 'PUBLICADO'" class="pendencias" role="status">
        <strong>Falta completar para o PNCP aceitar o plano:</strong>
        <ul>
          <li v-for="p in pca.pendencias" :key="p">{{ p }}</li>
        </ul>
        <router-link to="/licitacoes/pncp">Integração com o PNCP</router-link>
      </div>

      <div class="row q-gutter-sm">
        <q-btn
          v-if="aberto && aprova.editar.value"
          unelevated
          color="primary"
          icon="sym_r_verified"
          label="Aprovar o PCA"
          @click="aprovando = true"
        />
        <q-btn
          v-if="pca.resumo.situacao === 'APROVADO' && aprova.editar.value"
          outline
          color="primary"
          icon="sym_r_lock_open"
          label="Reabrir para ajustes"
          @click="executar('reabertura')"
        />
        <q-btn
          v-if="pca.resumo.situacao === 'PUBLICADO' && reabre.editar.value"
          outline
          color="primary"
          icon="sym_r_lock_open"
          label="Reabrir PCA publicado"
          @click="reabrirPublicado"
        />
        <q-btn v-if="aberto && pode.editar.value" outline color="primary" icon="sym_r_add" label="Incluir item" @click="abrirItem(null)" />
        <q-btn outline no-caps color="primary" icon="sym_r_download" label="Baixar PCA completo (Excel)" @click="baixarPlanilha" />
      </div>

      <q-tabs v-model="aba" align="left" no-caps active-color="primary" indicator-color="primary" class="abas">
        <q-tab name="itens" icon="sym_r_list" label="Itens do plano" />
        <q-tab name="pncp" icon="sym_r_cloud_sync" label="PNCP" />
      </q-tabs>

      <q-tab-panels v-model="aba" animated keep-alive>
        <q-tab-panel name="itens" class="q-px-none">
          <q-toggle v-model="verExcluidos" label="Mostrar itens excluídos" />
          <q-table
            class="tabela-grp"
            flat
            bordered
            dense
            :rows="itens"
            :columns="colunas"
            row-key="id"
            :pagination="{ rowsPerPage: 0 }"
            hide-pagination
          >
            <template #body="{ row: i }: { row: ItemPca }">
              <q-tr :class="{ excluido: i.excluido }">
                <q-td>{{ i.numeroItem }}</q-td>
                <q-td class="quebra">
                  {{ i.titulo }}
                  <div class="texto-secundario pequeno">
                    {{ TIPOS_ITEM[i.tipo] }}<template v-if="i.classificacaoSuperiorNome"> · {{ i.tipo === 'MATERIAL' ? 'classe' : 'grupo' }} {{ i.classificacaoSuperiorCodigo }} {{ i.classificacaoSuperiorNome }}</template><template v-if="i.codigoItem"> · cód. {{ i.codigoItem }}</template>
                    <template v-if="i.demanda"> · DFD {{ i.demanda }}</template>
                    <template v-if="i.unidadeRequisitante"> · {{ i.unidadeRequisitante }}</template>
                  </div>
                  <div v-if="i.pendencias.length" class="texto-alerta pequeno">PNCP: {{ i.pendencias.join(' e ') }}</div>
                  <div v-if="i.justificativaAlteracao" class="texto-secundario pequeno">Justificativa: {{ i.justificativaAlteracao }}</div>
                </q-td>
                <q-td>{{ i.categoria }}</q-td>
                <q-td class="text-right">{{ i.quantidade.toLocaleString('pt-BR') }} {{ i.unidadeFornecimento }}</q-td>
                <q-td class="text-right codigo">
                  {{ formatarMoeda(i.valorTotal) }}
                  <div class="texto-secundario">{{ formatarMoeda(i.valorOrcamentoExercicio) }}</div>
                </q-td>
                <q-td>{{ formatarData(i.dataDesejada) }}</q-td>
                <q-td>
                  {{ EXECUCOES[i.execucao] }}
                  <div v-for="p in i.processos" :key="p" class="texto-secundario pequeno">{{ p }}</div>
                </q-td>
                <q-td>{{ SITUACOES_PNCP_ITEM[i.pncpSituacao] }}</q-td>
                <q-td class="text-right">
                  <template v-if="aberto && pode.editar.value && !i.excluido">
                    <q-btn flat dense round color="primary" icon="sym_r_edit" :aria-label="`Alterar item ${i.numeroItem}`" @click="abrirItem(i)" />
                    <q-btn flat dense round color="primary" icon="sym_r_delete" :aria-label="`Excluir item ${i.numeroItem}`" @click="removerItem(i)" />
                  </template>
                </q-td>
              </q-tr>
            </template>
          </q-table>
        </q-tab-panel>
        <q-tab-panel name="pncp" class="q-px-none">
          <p v-if="pca.resumo.situacao === 'ELABORACAO'" class="texto-secundario">O PCA só vai ao PNCP depois de aprovado.</p>
          <p v-else-if="pca.resumo.situacao === 'PUBLICADO'" class="texto-secundario">Publicado e em dia. Para mudar, é preciso reabrir o PCA.</p>
          <PublicacaoPncp
            :base="`/pca/planos/${pca.resumo.id}`"
            :pendente="pca.resumo.situacao === 'APROVADO'"
            :publicado="publicado"
            :bloqueado="pca.resumo.situacao !== 'APROVADO'"
            area="pca.aprovacao"
            o="o PCA"
          />
        </q-tab-panel>
      </q-tab-panels>
    </template>

    <q-dialog v-model="aprovando">
      <q-card style="min-width: 420px">
        <q-card-section><div class="text-h6">Aprovação da autoridade competente</div></q-card-section>
        <q-card-section class="q-gutter-y-md">
          <p class="q-mb-none">Aprovado, o PCA {{ pca?.resumo.ano }} fica fechado e liberado para envio ao PNCP.</p>
          <q-input v-model="aprovacao.autoridade" label="Autoridade competente (nome e cargo) *" outlined dense />
          <q-input v-model="aprovacao.data" type="date" stack-label label="Data da aprovação *" outlined dense />
          <q-input v-model="aprovacao.ato" label="Ato de aprovação (ex.: Ato DPG nº 12/2026) *" outlined dense />
        </q-card-section>
        <q-card-section v-if="erro" class="q-py-none"><p role="alert" class="texto-alerta">{{ erro }}</p></q-card-section>
        <q-card-actions align="right">
          <q-btn v-close-popup outline color="primary" label="Cancelar" />
          <q-btn unelevated color="primary" label="Aprovar" @click="executar('aprovacao', aprovacao)" />
        </q-card-actions>
      </q-card>
    </q-dialog>

    <q-dialog v-model="dialogo">
      <q-card style="min-width: min(860px, 95vw)">
        <q-card-section><div class="text-h6">{{ editando ? `Item ${editando.numeroItem}` : 'Novo item do PCA' }}</div></q-card-section>
        <q-card-section>
          <div class="row q-col-gutter-sm">
            <q-select
              v-model="form.categoriaPca"
              class="col-12 col-md-4"
              :options="opcoesPncp(dominios.data.value, 'CATEGORIA_ITEM_PCA', form.categoriaPca)"
              label="Categoria do item *"
              emit-value
              map-options
              outlined
              dense
            />
            <q-select
              v-model="form.catalogo"
              class="col-6 col-md-4"
              :options="opcoesPncp(dominios.data.value, 'CATALOGO', form.catalogo)"
              label="Catálogo *"
              emit-value
              map-options
              outlined
              dense
            />
            <q-select v-model="form.tipo" class="col-6 col-md-4" :options="rotulos(TIPOS_ITEM)" label="Material ou serviço *" emit-value map-options outlined dense />
            <CampoClasse
              v-model:codigo="form.classificacaoSuperiorCodigo"
              v-model:nome="form.classificacaoSuperiorNome"
              :tipo="form.tipo"
              class="col-12 col-md-8"
              @trocar="form.pdmCodigo = form.pdmDescricao = null"
            />
            <q-input v-model="form.codigoItem" class="col-12 col-md-4" label="Código do item (CATMAT/CATSER)" outlined dense />
            <CampoPdm
              v-if="form.tipo === 'MATERIAL'"
              v-model:codigo="form.pdmCodigo"
              v-model:nome="form.pdmDescricao"
              v-model:classe-codigo="form.classificacaoSuperiorCodigo"
              v-model:classe-nome="form.classificacaoSuperiorNome"
              class="col-12"
            />
            <q-input v-model="form.descricao" class="col-12" label="Descrição" outlined dense />
            <q-input v-model="form.unidadeFornecimento" class="col-4 col-md-2" label="Unid. fornecimento" outlined dense />
            <q-input v-model.number="form.quantidade" class="col-4 col-md-2" type="number" step="any" label="Quantidade *" outlined dense />
            <q-input v-model.number="form.valorUnitario" class="col-4 col-md-2" type="number" step="0.01" label="Valor unitário *" outlined dense />
            <q-input
              v-model.number="form.valorOrcamentoExercicio"
              class="col-6 col-md-3"
              type="number"
              step="0.01"
              label="Orçamento do exercício"
              hint="Vazio = valor total"
              outlined
              dense
            />
            <q-input v-model="form.dataDesejada" class="col-6 col-md-3" type="date" stack-label label="Data desejada para a contratação *" outlined dense />
            <q-input v-model="form.unidadeRequisitante" class="col-12 col-md-6" label="Área requisitante" outlined dense />
            <q-input v-model="form.grupoContratacaoCodigo" class="col-4 col-md-2" label="Contratação futura (código)" outlined dense />
            <q-input v-model="form.grupoContratacaoNome" class="col-8 col-md-4" label="Contratação futura (nome)" outlined dense />
            <q-input
              v-if="editando && editando.pncpSituacao !== 'NAO_ENVIADO'"
              v-model="form.justificativa"
              class="col-12"
              type="textarea"
              autogrow
              label="Justificativa da alteração (vai ao PNCP) *"
              outlined
            />
          </div>
          <p v-if="erro" role="alert" class="texto-alerta q-mt-sm">{{ erro }}</p>
        </q-card-section>
        <q-card-actions align="right">
          <q-btn v-close-popup outline color="primary" label="Cancelar" />
          <q-btn unelevated color="primary" label="Salvar" :loading="salvarItem.isPending.value" @click="gravarItem" />
        </q-card-actions>
      </q-card>
    </q-dialog>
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
.quadro { border: 1px solid var(--grp-interface); border-radius: 8px; padding: 0.75rem 1rem; }
.abas { border-bottom: 1px solid var(--grp-interface); }
.quebra { white-space: normal; min-width: 260px; }
.pequeno { font-size: 0.75rem; }
.aviso-fechado { display: flex; gap: 0.5rem; align-items: center; margin: 0; padding: 0.5rem 0.75rem; border-left: 4px solid var(--grp-interface); }
.pendencias { padding: 0.5rem 0.75rem; border-left: 4px solid var(--q-negative); }
.pendencias ul { margin: 0.25rem 0; padding-left: 1.2rem; max-height: 180px; overflow: auto; }
.excluido { opacity: 0.55; text-decoration: line-through; }
</style>
