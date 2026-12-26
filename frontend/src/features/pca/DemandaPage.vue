<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ErroApi } from '../../api/cliente'
import { useRegistroAberto } from '../../api/registroAberto'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { useAcesso } from '../inicio/usuario'
import { opcoes, useUnidadesGestoras } from '../receita/arrecadacao'
import { formatarData, formatarMoeda } from '../receita/formato'
import {
  type DadosDemanda,
  dadosDaDemanda,
  type Decisao,
  demandaVazia,
  itemVazio,
  type ItemDemanda,
  MAX_OBJETO,
  opcoesPncp,
  PRIORIDADES,
  rotulos,
  SITUACOES_DEMANDA,
  type TipoItem,
  totalItens,
  useAcaoDemanda,
  useDemanda,
  useDemandas,
  useDominios,
  useSalvarDemanda,
} from '../licitacoes/licitacoes'
import CampoClasse from './CampoClasse.vue'
import CampoPdm from './CampoPdm.vue'

const props = defineProps<{ id?: number | null }>()
const router = useRouter()
const $q = useQuasar()

const demandaId = computed(() => props.id ?? null)
const consulta = useDemanda(demandaId)
const demanda = computed(() => consulta.data.value ?? null)
const unidades = useUnidadesGestoras()
const dominios = useDominios()
const salvar = useSalvarDemanda()
const acao = useAcaoDemanda()
const demandas = useAcesso('pca.demandas')
const pca = useAcesso('pca.aprovacao')

const form = reactive<DadosDemanda>(demandaVazia(new Date().getFullYear() + 1))
const erro = ref<string | null>(null)
const aviso = ref<string | null>(null)

const aberto = useRegistroAberto({
  registro: () => demanda.value,
  chave: (d) => d.id,
  versao: (d) => d.versao,
  dados: dadosDaDemanda,
  preencher: (d) => Object.assign(form, dadosDaDemanda(d)),
  estado: () => form,
})

const editavel = computed(
  () => demandas.editar.value && (!demanda.value || ['RASCUNHO', 'DEVOLVIDA'].includes(demanda.value.situacao)),
)
const total = computed(() => totalItens(form.itens))
const opcoesUg = computed(() => opcoes(unidades.data.value, (u) => u.nome))
const opcoesCategoria = (i: ItemDemanda) => opcoesPncp(dominios.data.value, 'CATEGORIA_ITEM_PCA', i.categoriaPca)

/** Materiais e serviços ficam em listas separadas, cada uma com a sua numeração, como no DFD. */
const secoes: { tipo: TipoItem; titulo: string; botao: string }[] = [
  { tipo: 'MATERIAL', titulo: '3.1 Materiais', botao: 'Adicionar material' },
  { tipo: 'SERVICO', titulo: '3.2 Serviços', botao: 'Adicionar serviço' },
]
const doTipo = (tipo: TipoItem) => form.itens.filter((i) => i.tipo === tipo)
const remover = (item: ItemDemanda) => form.itens.splice(form.itens.indexOf(item), 1)

const outras = useDemandas(null)
const opcoesRelacionadas = computed(() =>
  (outras.data.value ?? [])
    .filter((d) => d.id !== demandaId.value && d.unidadeGestora.id === form.unidadeGestoraId)
    .map((d) => ({ value: d.id, label: `${d.numeroAno} · ${d.objeto}` })),
)

const anotacao = ref('')
async function anotar() {
  await executar('acompanhamentos', { texto: anotacao.value }, 'Acompanhamento incluído.')
  if (!erro.value) anotacao.value = ''
}

async function gravar() {
  erro.value = null
  aviso.value = null
  try {
    const d = await salvar.mutateAsync({ id: demandaId.value, versao: aberto.versao.value, dados: form })
    if (!demandaId.value) {
      router.push(`/pca/demandas/${d.id}`)
      return
    }
    aberto.gravado(d)
    aviso.value = `DFD ${d.numeroAno} salvo.`
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
  }
}

async function executar(tipo: 'envio' | 'analise' | 'acompanhamentos' | 'excluir', corpo?: unknown, sucesso?: string) {
  erro.value = null
  try {
    await acao.mutateAsync({ id: demandaId.value!, acao: tipo, corpo })
    if (tipo === 'excluir') router.push('/pca/demandas')
    else aviso.value = sucesso ?? null
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível concluir.'
  }
}

function enviar() {
  $q.dialog({
    title: 'Enviar para análise?',
    message: 'Depois de enviado, o DFD não pode ser alterado, a não ser que seja devolvido para ajuste.',
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Enviar', unelevated: true, color: 'primary' },
  }).onOk(async () => {
    // Vai para análise o que está na tela, não a última versão salva
    if (aberto.alterado()) await gravar()
    if (!erro.value) await executar('envio', undefined, 'DFD enviado para análise do setor de planejamento.')
  })
}

const textos: Record<Decisao, { titulo: string; ok: string; sucesso: string }> = {
  INCLUIR_NO_PCA: { titulo: 'Incluir no PCA', ok: 'Incluir', sucesso: 'DFD incluído no PCA do ano.' },
  DEVOLVER: { titulo: 'Devolver para ajuste', ok: 'Devolver', sucesso: 'DFD devolvido à área requisitante.' },
  REJEITAR: { titulo: 'Rejeitar o DFD', ok: 'Rejeitar', sucesso: 'DFD rejeitado.' },
}

function analisar(decisao: Decisao) {
  const t = textos[decisao]
  $q.dialog({
    title: t.titulo,
    message: decisao === 'INCLUIR_NO_PCA' ? 'Parecer (opcional):' : 'Explique o motivo para a área requisitante:',
    prompt: { model: '', type: 'textarea', outlined: true },
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: t.ok, unelevated: true, color: decisao === 'REJEITAR' ? 'negative' : 'primary' },
  }).onOk((parecer: string) => executar('analise', { decisao, parecer: parecer || null }, t.sucesso))
}

function excluir() {
  $q.dialog({
    title: 'Excluir o DFD?',
    message: 'Só é possível enquanto ele for rascunho.',
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(() => executar('excluir'))
}
</script>

<template>
  <section class="q-gutter-y-md">
    <header>
      <q-btn flat dense no-caps color="primary" icon="sym_r_arrow_back" label="Voltar para os DFDs" to="/pca/demandas" />
      <p class="sobretitulo q-mt-sm">Plano de Contratações Anual</p>
      <div class="row items-center justify-between">
        <h1 class="titulo-pagina">{{ demanda ? `Documento de Formalização da Demanda ${demanda.numeroAno}` : 'Novo Documento de Formalização da Demanda' }}</h1>
        <q-chip v-if="demanda" color="primary" text-color="white">{{ SITUACOES_DEMANDA[demanda.situacao] }}</q-chip>
      </div>
    </header>

    <p v-if="id && consulta.isPending.value" class="texto-secundario">Carregando…</p>
    <template v-else>
      <div v-if="demanda?.parecerAnalise" class="cabecalho bg-creme">
        <span class="texto-secundario">Análise de {{ demanda.analisadaPor }}:</span> {{ demanda.parecerAnalise }}
      </div>
      <p v-if="aviso" role="status" class="aviso"><q-icon name="sym_r_check_circle" />{{ aviso }}</p>
      <p v-if="erro" role="alert" class="texto-alerta">{{ erro }}</p>

      <q-form class="q-gutter-y-md" @submit.prevent="gravar">
        <fieldset :disabled="!editavel" class="campos">
          <h2 class="subtitulo">1. Informações gerais</h2>
          <div class="row q-col-gutter-md">
            <SelectPesquisavel v-model="form.unidadeGestoraId" class="col-12 col-md-5" :opcoes="opcoesUg" rotulo="Unidade Gestora *" />
            <q-input v-if="demanda" :model-value="demanda.uasg ?? 'não cadastrada'" class="col-6 col-md-2" label="UASG" readonly outlined dense />
            <q-input
              v-model="form.numeroDfd"
              class="col-6 col-md-3"
              label="Número do DFD"
              :readonly="!!demanda"
              :hint="demanda ? undefined : 'Só se já existe no Compras.gov.br (ex.: 40/2026)'"
              outlined
              dense
            />
            <q-input v-model.number="form.ano" class="col-6 col-md-2" type="number" label="Ano do PCA *" :readonly="!!demanda" outlined dense />
            <q-input v-model="form.unidadeRequisitante" class="col-12 col-md-5" label="Área requisitante *" outlined dense />
            <q-input
              v-model="form.dataDesejada"
              class="col-6 col-md-3"
              type="date"
              stack-label
              label="Data da conclusão da contratação *"
              :hint="`Contrato assinado ou empenho emitido, em ${form.ano ?? ''}`"
              outlined
              dense
            />
            <q-select
              v-model="form.prioridade"
              class="col-6 col-md-2"
              :options="rotulos(PRIORIDADES)"
              label="Grau de prioridade"
              emit-value
              map-options
              outlined
              dense
            />
            <q-input v-if="demanda" :model-value="demanda.editadoPor" class="col-12 col-md-2" label="Editado por" readonly outlined dense />
            <q-input
              v-model="form.objeto"
              class="col-12"
              type="textarea"
              autogrow
              label="Descrição sucinta do objeto *"
              outlined
              counter
              :maxlength="MAX_OBJETO"
            />
            <q-input
              v-model="form.contratacaoVigente"
              class="col-12"
              label="Contrato ou ARP vigente para o mesmo objeto (se houver)"
              outlined
              dense
            />
          </div>

          <h2 class="subtitulo q-mt-lg">2. Justificativa de necessidade</h2>
          <q-input v-model="form.justificativa" type="textarea" autogrow label="Justificativa de necessidade *" outlined />

          <h2 class="subtitulo q-mt-lg">3. Materiais/Serviços</h2>
          <template v-for="s in secoes" :key="s.tipo">
            <h3 class="subsecao">{{ s.titulo }}</h3>
            <p v-if="!doTipo(s.tipo).length" class="texto-secundario">Nenhum item.</p>
            <div v-for="(item, i) in doTipo(s.tipo)" :key="i" class="item row q-col-gutter-sm items-start">
              <div class="col-12 row items-center justify-between">
                <strong>Item {{ i + 1 }}</strong>
                <span>
                  Val. total: <strong>{{ formatarMoeda(totalItens([item])) }}</strong>
                  <q-btn
                    v-if="editavel"
                    flat
                    round
                    dense
                    color="primary"
                    icon="sym_r_delete"
                    :aria-label="`Remover ${s.tipo === 'MATERIAL' ? 'material' : 'serviço'} ${i + 1}`"
                    @click="remover(item)"
                  />
                </span>
              </div>
              <CampoClasse
                v-model:codigo="item.classificacaoSuperiorCodigo"
                v-model:nome="item.classificacaoSuperiorNome"
                :tipo="s.tipo"
                class="col-12 col-md-6"
                @trocar="item.pdmCodigo = item.pdmDescricao = null"
              />
              <CampoPdm
                v-if="s.tipo === 'MATERIAL'"
                v-model:codigo="item.pdmCodigo"
                v-model:nome="item.pdmDescricao"
                v-model:classe-codigo="item.classificacaoSuperiorCodigo"
                v-model:classe-nome="item.classificacaoSuperiorNome"
                class="col-12 col-md-6"
              />
              <q-input v-model="item.descricao" class="col-8 col-md-6" label="Descrição" outlined dense />
              <q-input v-model="item.codigoCatalogo" class="col-4" :class="s.tipo === 'MATERIAL' ? 'col-md-3' : 'col-md-2'" :label="s.tipo === 'MATERIAL' ? 'Código CATMAT' : 'Código CATSER'" outlined dense />
              <q-select
                v-model="item.categoriaPca"
                class="col-12 col-md-3"
                :options="opcoesCategoria(item)"
                label="Categoria no PNCP *"
                emit-value
                map-options
                outlined
                dense
              />
              <q-input v-model="item.unidadeFornecimento" class="col-4 col-md-3" label="Unidade de fornecimento" outlined dense />
              <q-input v-model.number="item.quantidade" class="col-4 col-md-2" type="number" step="any" label="Qtd *" outlined dense />
              <q-input v-model.number="item.valorUnitario" class="col-4 col-md-2" type="number" step="0.01" label="Val. unit. (R$) *" outlined dense />
            </div>
            <q-btn v-if="editavel" flat no-caps color="primary" icon="sym_r_add" :label="s.botao" @click="form.itens.push(itemVazio(s.tipo))" />
          </template>
          <p class="text-right text-weight-bold q-mt-sm">Valor total do DFD: {{ formatarMoeda(total) }}</p>

          <h2 class="subtitulo q-mt-lg">4. Responsáveis</h2>
          <p v-if="!form.responsaveis.length" class="texto-secundario">Nenhum responsável informado.</p>
          <div v-for="(r, i) in form.responsaveis" :key="i" class="row q-col-gutter-sm q-mb-sm">
            <q-input v-model="r.nome" class="col-12 col-md-4" label="Nome *" outlined dense />
            <q-input v-model="r.cargo" class="col-12 col-md-3" label="Cargo ou função" outlined dense />
            <q-input v-model="r.email" class="col-10 col-md-4" type="email" label="E-mail institucional" outlined dense />
            <div class="col-2 col-md-1">
              <q-btn v-if="editavel" flat round dense color="primary" icon="sym_r_delete" :aria-label="`Remover responsável ${i + 1}`" @click="form.responsaveis.splice(i, 1)" />
            </div>
          </div>
          <q-btn v-if="editavel" flat no-caps color="primary" icon="sym_r_add" label="Adicionar responsável" @click="form.responsaveis.push({ nome: '', cargo: null, email: null })" />
        </fieldset>

        <div v-if="demanda">
          <h2 class="subtitulo q-mt-lg">5. Acompanhamento</h2>
          <p v-if="!demanda.acompanhamentos.length" class="texto-secundario">Nenhum acompanhamento incluído.</p>
          <div v-for="(a, i) in demanda.acompanhamentos" :key="i" class="q-mb-xs">
            <span class="texto-secundario">{{ new Date(a.em).toLocaleString('pt-BR') }} · {{ a.por }}:</span> {{ a.texto }}
          </div>
          <div v-if="demandas.editar.value" class="row q-col-gutter-sm q-mt-xs">
            <q-input v-model="anotacao" class="col-12 col-md-9" label="Novo acompanhamento" maxlength="1000" outlined dense @keydown.enter.prevent="anotar" />
            <div class="col-12 col-md-3">
              <q-btn outline color="primary" icon="sym_r_add_comment" label="Incluir" :disable="!anotacao.trim()" @click="anotar" />
            </div>
          </div>
        </div>

        <h2 class="subtitulo q-mt-lg">6. Relacionamentos</h2>
        <q-select
          v-if="editavel"
          v-model="form.relacionadas"
          :options="opcoesRelacionadas"
          label="DFDs vinculados ou dos quais este depende"
          multiple
          use-chips
          emit-value
          map-options
          outlined
          dense
        />
        <template v-else>
          <p v-if="!demanda?.relacionadas.length && !demanda?.relacionadaPor.length" class="texto-secundario">Nenhum relacionamento encontrado.</p>
          <div v-for="r in demanda?.relacionadas" :key="r.id">
            <router-link :to="`/pca/demandas/${r.id}`">DFD {{ r.numeroAno }}</router-link> · {{ r.objeto }}
          </div>
        </template>
        <div v-for="r in demanda?.relacionadaPor" :key="r.id" class="texto-secundario q-mt-sm">
          Citado pelo <router-link :to="`/pca/demandas/${r.id}`">DFD {{ r.numeroAno }}</router-link> · {{ r.objeto }}
        </div>

        <div class="row justify-end q-gutter-sm">
          <q-btn v-if="demanda && demanda.situacao === 'RASCUNHO' && demandas.completo.value" flat no-caps color="primary" icon="sym_r_delete" label="Excluir" @click="excluir" />
          <q-btn v-if="editavel" type="submit" outline color="primary" icon="sym_r_save" label="Salvar" :loading="salvar.isPending.value" />
          <q-btn
            v-if="editavel && demanda"
            unelevated
            color="primary"
            icon="sym_r_send"
            label="Enviar para análise"
            :loading="acao.isPending.value"
            @click="enviar"
          />
        </div>
      </q-form>

      <div v-if="demanda && demanda.situacao === 'ENVIADA' && pca.editar.value" class="analise bg-creme">
        <h2 class="subtitulo">Análise do setor de planejamento</h2>
        <p class="texto-secundario">
          Enviada em {{ formatarData(demanda.enviadaEm!.slice(0, 10)) }}. Ao incluir, cada material e serviço vira um item do PCA {{ demanda.ano }} da UG.
        </p>
        <div class="row q-gutter-sm">
          <q-btn unelevated color="primary" icon="sym_r_playlist_add_check" label="Incluir no PCA" @click="analisar('INCLUIR_NO_PCA')" />
          <q-btn outline color="primary" icon="sym_r_undo" label="Devolver para ajuste" @click="analisar('DEVOLVER')" />
          <q-btn flat color="negative" icon="sym_r_block" label="Rejeitar" @click="analisar('REJEITAR')" />
        </div>
      </div>
    </template>
  </section>
</template>

<style scoped>
.cabecalho { padding: 0.75rem 1rem; border-radius: 8px; border-left: 4px solid var(--grp-interface); }
.campos { border: 0; padding: 0; margin: 0; }
.item { border-bottom: 1px dashed var(--grp-interface); padding-bottom: 0.5rem; margin-bottom: 0.5rem; }
.subsecao { font-size: 1rem; font-weight: 600; margin: 0.75rem 0 0.5rem; }
.analise { padding: 1rem; border-radius: 8px; border: 1px solid var(--grp-interface); }
.subtitulo { font-size: 1.1rem; font-weight: 600; margin: 0 0 0.5rem; color: var(--q-primary); }
</style>
