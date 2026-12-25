<script setup lang="ts">
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { useOrdenacao } from '../../componentes/ordenacao'
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { computed, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { opcoes, useUnidadesGestoras } from '../receita/arrecadacao'
import { formatarData, formatarMoeda, lerValor } from '../receita/formato'
import { useAcesso, useAdministradorGeral } from '../inicio/usuario'
import AbaArquivosLoa from './AbaArquivosLoa.vue'
import DialogoDadosLei from './DialogoDadosLei.vue'
import DialogoDotacao from './DialogoDotacao.vue'
import {
  type Dotacao,
  SITUACOES_LOA,
  useAlterarValorDotacao,
  useDotacoes,
  useExcluirDotacao,
  useLoa,
  usePublicarLoa,
  useResumoLoa,
} from './orcamento'

const props = defineProps<{ exercicio: number }>()
const $q = useQuasar()

const loa = useLoa(() => props.exercicio)
const resumo = useResumoLoa(() => props.exercicio)
const ugFiltro = ref<number | null>(null)
const dotacoes = useDotacoes(() => props.exercicio, ugFiltro)
const unidades = useUnidadesGestoras()
const opcoesUg = computed(() => opcoes(unidades.data.value, (u) => u.nome))

const emElaboracao = computed(() => loa.data.value?.situacao === 'EM_ELABORACAO')
/** Publicada, a LOA só muda pelo Administrador Geral, com justificativa. */
const geral = useAdministradorGeral()
const alteravel = computed(() => emElaboracao.value || geral.value)
const aba = ref<'despesa' | 'receita' | 'resumo' | 'arquivos'>('despesa')
const podeImportar = useAcesso('orcamento.importacao').editar
const podePublicar = useAcesso('orcamento.publicacao').editar
const editandoLei = ref(false)
const incluindo = ref(false)
const aviso = ref<string | null>(null)
const erro = ref<string | null>(null)

const publicar = usePublicarLoa()
const alterarValor = useAlterarValorDotacao()
const excluir = useExcluirDotacao()

function mostrarErro(e: unknown) {
  erro.value = e instanceof ErroApi ? e.message : 'Não foi possível concluir. Tente novamente.'
  aviso.value = null
}

function avisar(m: string) {
  aviso.value = m
  erro.value = null
}

function confirmarPublicacao() {
  $q.dialog({
    title: `Publicar a LOA ${props.exercicio}?`,
    message:
      'Depois de publicada, a LOA fica travada: dados da lei e dotações não poderão mais ser alterados. ' +
      'Mudanças posteriores serão feitas por créditos adicionais.',
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Publicar', unelevated: true, color: 'primary' },
    persistent: true,
  }).onOk(async () => {
    try {
      await publicar.mutateAsync(props.exercicio)
      avisar(`LOA ${props.exercicio} publicada.`)
    } catch (e) {
      mostrarErro(e)
    }
  })
}

function editarValor(d: Dotacao) {
  $q.dialog({
    title: 'Alterar valor da dotação',
    message: `${d.unidadeGestora.codigo} · ${d.programaTrabalho} · ${d.natureza.codigo} · fonte ${d.fonte.codigo}`,
    prompt: { model: d.valor.toLocaleString('pt-BR', { minimumFractionDigits: 2 }), type: 'text', outlined: true, dense: true },
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Salvar', unelevated: true, color: 'primary' },
  }).onOk(async (texto: string) => {
    const valor = lerValor(texto)
    if (Number.isNaN(valor) || valor <= 0) {
      mostrarErro(new ErroApi(400, 'Valor inválido. Informe um valor maior que zero (ex.: 1.234,56).'))
      return
    }
    try {
      await alterarValor.mutateAsync({ id: d.id, versao: d.versao, valor })
      avisar(`Valor alterado para ${formatarMoeda(valor)}.`)
    } catch (e) {
      mostrarErro(e)
    }
  })
}

function confirmarExclusao(d: Dotacao) {
  $q.dialog({
    title: 'Excluir dotação?',
    message: `${d.unidadeGestora.codigo} · ${d.programaTrabalho} · ${d.natureza.codigo} · ${formatarMoeda(d.valor)}`,
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(async () => {
    try {
      await excluir.mutateAsync(d.id)
      avisar('Dotação excluída.')
    } catch (e) {
      mostrarErro(e)
    }
  })
}

const colunasDespesa = colunasOrdenaveis([
  { name: 'ug', label: 'UG', field: (d: Dotacao) => d.unidadeGestora.codigo, align: 'left' as const },
  { name: 'pt', label: 'Programa de trabalho', field: 'programaTrabalho', align: 'left' as const },
  { name: 'natureza', label: 'Natureza', field: (d: Dotacao) => d.natureza.codigo, align: 'left' as const },
  { name: 'fonte', label: 'Fonte', field: (d: Dotacao) => d.fonte.codigo, align: 'left' as const },
  { name: 'valor', label: 'Valor fixado', field: 'valor', align: 'right' as const },
  { name: 'acoes', label: 'Ações', field: 'id', align: 'right' as const, headerClasses: 'sr-only' },
])

const colunasResumo = (titulo: string) => colunasOrdenaveis([
  { name: 'codigo', label: titulo, field: 'codigo', align: 'left' as const, classes: 'codigo' },
  { name: 'descricao', label: 'Descrição', field: 'descricao', align: 'left' as const, style: 'white-space: normal; min-width: 220px' },
  { name: 'receita', label: 'Receita estimada', field: 'receitaEstimada', align: 'right' as const, format: formatarMoeda, classes: 'codigo' },
  { name: 'despesa', label: 'Despesa fixada', field: 'despesaFixada', align: 'right' as const, format: formatarMoeda, classes: 'codigo' },
  { name: 'diferenca', label: 'Diferença', field: 'diferenca', align: 'right' as const, format: formatarMoeda, classes: 'codigo' },
])

const { linhas: receitasEstimadas, ordenacao: ordenacaoReceitas } = useOrdenacao(() => resumo.data.value?.receitas, {
  ug: (r) => r.unidadeGestora.codigo,
  natureza: (r) => r.naturezaCodigo,
  descricao: (r) => r.naturezaDescricao,
  fonte: (r) => r.fonte.codigo,
  valor: (r) => r.valor,
})
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between">
      <div>
        <p class="sobretitulo"><router-link to="/orcamento/loa">Orçamento · LOA</router-link></p>
        <h1 class="titulo-pagina row items-center q-gutter-x-sm">
          <span>LOA {{ exercicio }}</span>
          <span v-if="loa.data.value" class="situacao" :class="`situacao--${loa.data.value.situacao.toLowerCase()}`">
            <q-icon v-if="!emElaboracao" name="sym_r_lock" />{{ SITUACOES_LOA[loa.data.value.situacao] }}
          </span>
        </h1>
      </div>
      <div v-if="loa.data.value" class="row q-gutter-sm">
        <q-btn outline color="primary" icon="sym_r_compare" label="Comparar com POS e PLOA" :to="`/orcamento/propostas?exercicio=${exercicio}`" />
        <q-btn
          v-if="emElaboracao && podeImportar"
          outline
          color="primary"
          icon="sym_r_upload_file"
          label="Importar do PDF"
          to="/orcamento/loa/importar"
        />
        <q-btn
          v-if="alteravel"
          outline
          color="primary"
          icon="sym_r_edit"
          label="Dados da lei"
          @click="editandoLei = true"
        />
        <q-btn
          v-if="emElaboracao && podePublicar"
          unelevated
          color="primary"
          icon="sym_r_verified"
          label="Publicar LOA"
          :loading="publicar.isPending.value"
          @click="confirmarPublicacao"
        />
      </div>
    </header>

    <p v-if="loa.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="loa.error.value" class="texto-alerta">{{ loa.error.value.message }}</p>

    <template v-if="loa.data.value">
      <div class="lei bg-creme q-pa-md">
        <div class="row q-col-gutter-md">
        <div class="col-6 col-md-3">
          <p class="rotulo">Lei</p>
          <p class="dado">{{ loa.data.value.numeroLei ? `Lei nº ${loa.data.value.numeroLei}` : 'Não informada' }}</p>
        </div>
        <div class="col-6 col-md-3">
          <p class="rotulo">Data da lei</p>
          <p class="dado">{{ loa.data.value.dataLei ? formatarData(loa.data.value.dataLei) : '—' }}</p>
        </div>
        <div class="col-6 col-md-3">
          <p class="rotulo">Publicação no DOE</p>
          <p class="dado">{{ loa.data.value.dataPublicacao ? formatarData(loa.data.value.dataPublicacao) : '—' }}</p>
        </div>
        <div class="col-6 col-md-3">
          <p class="rotulo">{{ emElaboracao ? 'Criada por' : 'Publicada por' }}</p>
          <p class="dado">{{ emElaboracao ? loa.data.value.criadoPor : loa.data.value.publicadaPor }}</p>
        </div>
        <div v-if="loa.data.value.observacao" class="col-12">
          <p class="rotulo">Observação</p>
          <p class="dado">{{ loa.data.value.observacao }}</p>
        </div>
        </div>
      </div>

      <div v-if="resumo.data.value">
      <div class="row q-col-gutter-md">
        <div class="col-12 col-md-4">
          <div class="total">
            <p class="rotulo">Receita estimada</p>
            <p class="valor codigo">{{ formatarMoeda(resumo.data.value.receitaEstimada) }}</p>
          </div>
        </div>
        <div class="col-12 col-md-4">
          <div class="total">
            <p class="rotulo">Despesa fixada</p>
            <p class="valor codigo">{{ formatarMoeda(resumo.data.value.despesaFixada) }}</p>
          </div>
        </div>
        <div class="col-12 col-md-4">
          <div class="total">
            <p class="rotulo">Diferença (receita − despesa)</p>
            <p class="valor codigo" :class="{ 'texto-alerta': resumo.data.value.diferenca < 0 }">
              {{ formatarMoeda(resumo.data.value.diferenca) }}
            </p>
          </div>
        </div>
      </div>
      </div>

      <p v-if="aviso" role="status" class="aviso"><q-icon name="sym_r_check_circle" class="icone-interface" />{{ aviso }}</p>
      <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>

      <q-tabs v-model="aba" align="left" no-caps active-color="primary" indicator-color="primary" class="abas">
        <q-tab name="despesa" icon="sym_r_shopping_cart" label="Despesa fixada" />
        <q-tab name="receita" icon="sym_r_savings" label="Receita estimada" />
        <q-tab name="resumo" icon="sym_r_balance" label="Resumo" />
        <q-tab name="arquivos" icon="sym_r_folder_open" label="Arquivos da LOA" />
      </q-tabs>

      <q-tab-panels v-model="aba" animated class="bg-transparent">
        <q-tab-panel name="despesa" class="q-px-none q-gutter-y-md">
          <div class="row items-center justify-between q-col-gutter-md">
            <SelectPesquisavel v-model="ugFiltro" class="col-12 col-md-6" rotulo="Filtrar por Unidade Gestora" :opcoes="opcoesUg" />
            <div class="col-auto">
              <q-btn
                v-if="alteravel"
                unelevated
                color="primary"
                icon="sym_r_add"
                label="Adicionar dotação"
                @click="incluindo = true"
              />
            </div>
          </div>

          <p v-if="dotacoes.isPending.value" class="texto-secundario">Carregando…</p>
          <template v-else-if="dotacoes.data.value">
            <p v-if="dotacoes.data.value.itens.length === 0" class="vazio">
              Nenhuma dotação{{ ugFiltro ? ' para esta UG' : '' }}.
              <template v-if="emElaboracao">Use “Adicionar dotação” para lançar a despesa fixada.</template>
            </p>
            <template v-else>
              <q-table
                class="tabela-grp"
                flat
                bordered
                dense
                :rows="dotacoes.data.value.itens"
                :columns="colunasDespesa"
                row-key="id"
                :pagination="{ rowsPerPage: 0 }"
                hide-bottom
              >
                <template #body="{ row: d }: { row: Dotacao }">
                  <q-tr>
                    <q-td class="codigo" :title="d.unidadeGestora.descricao">{{ d.unidadeGestora.codigo }}</q-td>
                    <q-td>
                      <span class="codigo" :title="`${d.funcao.descricao} / ${d.subfuncao.descricao}`">{{ d.programaTrabalho }}</span>
                      <div class="detalhe">{{ d.acao.descricao }}</div>
                    </q-td>
                    <q-td>
                      <span class="codigo">{{ d.natureza.codigo }}</span>
                      <div class="detalhe">{{ d.natureza.descricao }}</div>
                    </q-td>
                    <q-td class="codigo" :title="d.fonte.descricao">{{ d.fonte.codigo }}</q-td>
                    <q-td class="text-right codigo">{{ formatarMoeda(d.valor) }}</q-td>
                    <q-td class="text-right">
                      <template v-if="alteravel">
                        <q-btn flat dense round color="primary" icon="sym_r_edit" :aria-label="`Alterar valor de ${d.programaTrabalho}`" @click="editarValor(d)">
                          <q-tooltip>Alterar valor</q-tooltip>
                        </q-btn>
                        <q-btn flat dense round color="primary" icon="sym_r_delete" :aria-label="`Excluir ${d.programaTrabalho}`" @click="confirmarExclusao(d)">
                          <q-tooltip>Excluir</q-tooltip>
                        </q-btn>
                      </template>
                    </q-td>
                  </q-tr>
                </template>
              </q-table>
              <p class="text-right q-mb-none">
                {{ dotacoes.data.value.itens.length }} dotação(ões) · Total:
                <strong class="codigo">{{ formatarMoeda(dotacoes.data.value.total) }}</strong>
              </p>
            </template>
          </template>
        </q-tab-panel>

        <q-tab-panel name="receita" class="q-px-none q-gutter-y-md">
          <div class="row items-center justify-between">
            <p class="texto-secundario q-mb-none">
              A receita estimada é o valor da LOA lançado em Receita &gt; Previsão de Receita (as revisões não entram aqui).
            </p>
            <q-btn outline color="primary" icon="sym_r_edit_calendar" label="Previsão de Receita" to="/previsoes/cadastro" />
          </div>
          <template v-if="resumo.data.value">
            <p v-if="resumo.data.value.receitas.length === 0" class="vazio">
              Nenhuma receita prevista para {{ exercicio }}. Cadastre em Receita &gt; Previsão de Receita.
            </p>
            <q-markup-table v-else flat bordered dense class="tabela-grp">
              <thead>
                <tr>
                  <ThOrdenavel :ordenacao="ordenacaoReceitas" chave="ug">UG</ThOrdenavel>
                  <ThOrdenavel :ordenacao="ordenacaoReceitas" chave="natureza">Natureza</ThOrdenavel>
                  <ThOrdenavel :ordenacao="ordenacaoReceitas" chave="descricao">Descrição</ThOrdenavel>
                  <ThOrdenavel :ordenacao="ordenacaoReceitas" chave="fonte">Fonte</ThOrdenavel>
                  <ThOrdenavel :ordenacao="ordenacaoReceitas" chave="valor" alinhar="right">Valor estimado</ThOrdenavel>
                </tr>
              </thead>
              <tbody>
                <tr v-for="(r, i) in receitasEstimadas" :key="i">
                  <td class="codigo" :title="r.unidadeGestora.nome">{{ r.unidadeGestora.codigo }}</td>
                  <td class="codigo">{{ r.naturezaCodigo }}</td>
                  <td class="descricao">{{ r.naturezaDescricao }}</td>
                  <td class="codigo" :title="r.fonte.descricao">{{ r.fonte.codigo }}</td>
                  <td class="text-right codigo">{{ formatarMoeda(r.valor) }}</td>
                </tr>
              </tbody>
            </q-markup-table>
          </template>
        </q-tab-panel>

        <q-tab-panel name="arquivos" class="q-px-none">
          <AbaArquivosLoa :exercicio="exercicio" :em-elaboracao="emElaboracao" />
        </q-tab-panel>

        <q-tab-panel name="resumo" class="q-px-none q-gutter-y-lg">
          <template v-if="resumo.data.value">
            <p class="texto-secundario q-mb-none">
              Diferença negativa indica despesa sem receita própria correspondente (por exemplo, a coberta por
              transferências do Tesouro).
            </p>
            <div>
              <h2 class="subtitulo">Por Unidade Gestora</h2>
              <q-table
                class="tabela-grp"
                flat
                bordered
                dense
                :rows="resumo.data.value.porUnidade"
                :columns="colunasResumo('UG')"
                row-key="codigo"
                :pagination="{ rowsPerPage: 0 }"
                hide-bottom
                no-data-label="Sem receita nem despesa cadastradas"
              />
            </div>
            <div>
              <h2 class="subtitulo">Por fonte de recurso</h2>
              <q-table
                class="tabela-grp"
                flat
                bordered
                dense
                :rows="resumo.data.value.porFonte"
                :columns="colunasResumo('Fonte')"
                row-key="codigo"
                :pagination="{ rowsPerPage: 0 }"
                hide-bottom
                no-data-label="Sem receita nem despesa cadastradas"
              />
            </div>
          </template>
        </q-tab-panel>
      </q-tab-panels>

      <DialogoDadosLei v-model="editandoLei" :loa="loa.data.value" @salvo="avisar('Dados da lei salvos.')" />
      <DialogoDotacao v-model="incluindo" :exercicio="exercicio" @salvo="avisar" />
    </template>
  </section>
</template>

<style scoped>
.lei { border: 1px solid var(--grp-borda); border-radius: 8px; }
.rotulo { font-size: 0.8rem; color: var(--grp-texto-secundario); margin: 0; }
.dado { margin: 0; font-weight: 600; }
.total {
  border: 1px solid var(--grp-borda);
  border-left: 4px solid var(--grp-interface);
  border-radius: 8px;
  padding: 0.75rem 1rem;
  background: var(--grp-fundo);
}
.total .valor { font-size: 1.35rem; font-weight: 700; margin: 0; color: var(--grp-primario); }
.total .valor.texto-alerta { color: var(--grp-alerta); }
.abas { border-bottom: 1px solid var(--grp-borda); }
.detalhe { font-family: inherit; font-size: 0.78rem; color: var(--grp-texto-secundario); white-space: normal; max-width: 340px; }
.descricao { white-space: normal; min-width: 220px; }
.subtitulo { font-size: 1.05rem; margin: 0 0 0.5rem; }
.vazio {
  border: 1px dashed var(--grp-interface);
  border-radius: 8px;
  padding: 2rem;
  text-align: center;
  color: var(--grp-texto-secundario);
}
</style>
