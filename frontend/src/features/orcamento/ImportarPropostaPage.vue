<script setup lang="ts">
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { useOrdenacao } from '../../componentes/ordenacao'
import { computed, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ErroApi } from '../../api/cliente'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { useTamanhoMaximo } from '../tabelas/regras'
import { opcoes, useFontes, useUnidadesGestoras } from '../receita/arrecadacao'
import { formatarMoeda, lerValor } from '../receita/formato'
import {
  type ClassificacaoLida,
  type EtapaArquivo,
  type PreviaProposta,
  type ResultadoImportacaoProposta,
  URL_MODELO_PLANILHA_POS,
  useGravarImportacaoProposta,
  useGuardarArquivoProposta,
  useLerProposta,
} from './importacao'
import { TIPOS_DESPESA, type TipoClassificacaoDespesa } from './orcamento'

/** Importa a POS (PDF ou planilha do Excel) ou a PLOA (PDF): lê, mostra para conferir e grava os valores da etapa. */
const props = defineProps<{ etapa: EtapaArquivo; exercicioInicial?: number }>()
const sigla = computed(() => props.etapa.toUpperCase())
const aceitaPlanilha = computed(() => props.etapa === 'pos')
const NOMES = { pos: 'Proposta Orçamentária Setorial', ploa: 'Projeto da LOA' }

const router = useRouter()
const ler = useLerProposta()
const gravar = useGravarImportacaoProposta()
const guardarArquivo = useGuardarArquivoProposta()
const unidades = useUnidadesGestoras('orcamento')
const fontesGrp = useFontes()
const opcoesUg = computed(() => opcoes(unidades.data.value, (u) => u.nome))

// ---------- Passo 1: escolher o arquivo ----------
const arquivo = ref<File | null>(null)
const unidadeOrcamentaria = ref('42001')
const erroLeitura = ref<string | null>(null)
const tamanho = useTamanhoMaximo('orcamento')
const ehPdf = computed(() => !arquivo.value || /\.pdf$/i.test(arquivo.value.name))

// ---------- Passo 2: conferir e corrigir ----------
const previa = ref<PreviaProposta | null>(null)
const dados = reactive({ exercicio: '', unidadeGestoraId: null as number | null })
const descricoes = reactive<Record<string, string>>({})
const fontes = reactive<Record<string, { fonteId: number | null | 'NOVA'; descricao: string }>>({})
interface LinhaEditavel {
  chave: number
  linhaPlanilha: number | null
  ugCodigo: string | null
  unidadeGestoraId: number | null
  funcao: string
  subfuncao: string
  programa: string
  acao: string
  natureza: string
  fonteCodigo: string
  valorTexto: string
}
const linhas = ref<LinhaEditavel[]>([])
const guardar = ref(true)
const substituir = ref(false)
const erros = ref<Record<string, string>>({})
const erroGravacao = ref<string | null>(null)
const resultado = ref<ResultadoImportacaoProposta | null>(null)

const chaveDe = (tipo: TipoClassificacaoDespesa, codigo: string) => `${tipo}:${codigo}`
const moeda = (v: number) => v.toLocaleString('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
const daPlanilha = computed(() => previa.value?.origem === 'PLANILHA')

async function lerArquivo() {
  erroLeitura.value = null
  if (!arquivo.value) {
    erroLeitura.value = aceitaPlanilha.value ? 'Escolha o PDF ou a planilha da POS.' : `Escolha o arquivo PDF da ${sigla.value}.`
    return
  }
  erroLeitura.value = tamanho.erro(arquivo.value)
  if (erroLeitura.value) return
  try {
    const p = await ler.mutateAsync({
      etapa: props.etapa,
      arquivo: arquivo.value,
      unidadeOrcamentaria: unidadeOrcamentaria.value.trim(),
    })
    previa.value = p
    // Sem exercício no arquivo: tenta o ano no nome (ex.: "POS 2028.xlsx") e depois o exercício da tela de origem
    const anoNoNome = arquivo.value.name.match(/\b(20\d{2})\b/)?.[1]
    dados.exercicio = String(p.exercicio ?? anoNoNome ?? props.exercicioInicial ?? '')
    dados.unidadeGestoraId = p.unidadeGestoraSugeridaId
    for (const c of p.classificacoes) descricoes[chaveDe(c.tipo, c.codigo)] = c.descricaoAtual ?? c.descricaoLei
    for (const f of p.fontes) fontes[f.codigoLoa] = { fonteId: f.fonteSugeridaId ?? 'NOVA', descricao: f.descricaoLoa }
    linhas.value = p.linhas.map((l, i) => ({ chave: i, ...l, valorTexto: moeda(l.valor) }))
    resultado.value = null
    erroGravacao.value = null
    erros.value = {}
  } catch (e) {
    erroLeitura.value = e instanceof ErroApi ? e.message : 'Não foi possível ler o arquivo. Tente novamente.'
  }
}

const opcoesFonte = computed(() => [
  ...opcoes(fontesGrp.data.value, (f) => f.descricao),
  { value: 'NOVA', label: 'Criar fonte nova com este código' },
])

const totalEditado = computed(() =>
  linhas.value.reduce((s, l) => s + (Number.isNaN(lerValor(l.valorTexto)) ? 0 : lerValor(l.valorTexto)), 0),
)
const diferenca = computed(() =>
  previa.value?.totalUnidade == null ? 0 : Math.round((totalEditado.value - previa.value.totalUnidade) * 100) / 100,
)
/** Linhas da planilha sem UG própria usam a UG padrão escolhida acima. */
const faltaUgPadrao = computed(() => linhas.value.some((l) => !l.unidadeGestoraId))

function descricaoDe(tipo: TipoClassificacaoDespesa, codigo: string) {
  return descricoes[chaveDe(tipo, codigo)] ?? ''
}

function nomeUg(l: LinhaEditavel) {
  if (!l.unidadeGestoraId) return 'UG padrão'
  return unidades.data.value?.find((u) => u.id === l.unidadeGestoraId)?.codigo ?? l.ugCodigo ?? ''
}

function remover(l: LinhaEditavel) {
  linhas.value = linhas.value.filter((x) => x.chave !== l.chave)
}

function usadas() {
  const chaves = new Set<string>()
  const fontesUsadas = new Set<string>()
  for (const l of linhas.value) {
    chaves.add(chaveDe('FUNCAO', l.funcao))
    chaves.add(chaveDe('SUBFUNCAO', l.subfuncao))
    chaves.add(chaveDe('PROGRAMA', l.programa))
    chaves.add(chaveDe('ACAO', l.acao))
    chaves.add(chaveDe('NATUREZA', l.natureza))
    fontesUsadas.add(l.fonteCodigo)
  }
  return { chaves, fontesUsadas }
}

async function gravarEtapa() {
  if (!previa.value) return
  erroGravacao.value = null
  const e: Record<string, string> = {}
  const exercicio = Number(dados.exercicio)
  if (!Number.isInteger(exercicio) || exercicio < 2000 || exercicio > 2100) e.exercicio = 'Informe o exercício'
  if (faltaUgPadrao.value && !dados.unidadeGestoraId) e.unidadeGestoraId = 'Escolha a Unidade Gestora'
  if (linhas.value.length === 0) e.linhas = 'Não há dotações para gravar'
  for (const l of linhas.value) {
    const v = lerValor(l.valorTexto)
    if (Number.isNaN(v) || v < 0) e[`valor-${l.chave}`] = 'Valor inválido'
  }
  const { chaves, fontesUsadas } = usadas()
  for (const c of previa.value.classificacoes) {
    if (chaves.has(chaveDe(c.tipo, c.codigo)) && !descricaoDe(c.tipo, c.codigo).trim()) {
      e[`desc-${chaveDe(c.tipo, c.codigo)}`] = 'Informe a descrição'
    }
  }
  for (const codigo of fontesUsadas) {
    const f = fontes[codigo]
    if (!f || f.fonteId === null) e[`fonte-${codigo}`] = 'Escolha a fonte'
    else if (f.fonteId === 'NOVA' && !f.descricao.trim()) e[`fonte-${codigo}`] = 'Informe a descrição da fonte nova'
  }
  erros.value = e
  if (Object.keys(e).length) {
    erroGravacao.value = e.linhas ?? 'Há campos a corrigir antes de gravar (marcados em vermelho).'
    return
  }
  try {
    const r = await gravar.mutateAsync({
      etapa: props.etapa,
      importacao: {
        exercicio,
        unidadeGestoraId: dados.unidadeGestoraId ?? linhas.value[0].unidadeGestoraId!,
        substituir: substituir.value,
        classificacoes: previa.value.classificacoes
          .filter((c) => chaves.has(chaveDe(c.tipo, c.codigo)))
          .map((c) => ({ tipo: c.tipo, codigo: c.codigo, descricao: descricaoDe(c.tipo, c.codigo).trim() })),
        fontes: [...fontesUsadas].map((codigo) => {
          const f = fontes[codigo]
          return f.fonteId === 'NOVA'
            ? { codigoLoa: codigo, fonteId: null, descricao: f.descricao.trim() }
            : { codigoLoa: codigo, fonteId: f.fonteId as number, descricao: null }
        }),
        linhas: linhas.value.map((l) => ({
          unidadeGestoraId: l.unidadeGestoraId,
          funcao: l.funcao,
          subfuncao: l.subfuncao,
          programa: l.programa,
          acao: l.acao,
          natureza: l.natureza,
          fonteCodigo: l.fonteCodigo,
          valor: lerValor(l.valorTexto),
        })),
      },
    })
    if (guardar.value && arquivo.value) {
      try {
        await guardarArquivo.mutateAsync({
          exercicio: r.exercicio,
          etapa: props.etapa,
          titulo: `${sigla.value} ${r.exercicio} - ${arquivo.value.name}`,
          arquivo: arquivo.value,
        })
      } catch {
        erroGravacao.value = `Os valores foram gravados, mas o arquivo não foi guardado. Guarde-o na aba Arquivos da ${sigla.value}.`
      }
    }
    resultado.value = r
  } catch (err) {
    erroGravacao.value = err instanceof ErroApi ? err.message : 'Não foi possível gravar. Tente novamente.'
  }
}

function recomecar() {
  previa.value = null
  resultado.value = null
  arquivo.value = null
}

const tiposOrdem: TipoClassificacaoDespesa[] = ['FUNCAO', 'SUBFUNCAO', 'PROGRAMA', 'ACAO', 'NATUREZA']
const classificacoesOrdenadas = computed<ClassificacaoLida[]>(() =>
  [...(previa.value?.classificacoes ?? [])].sort(
    (a, b) => tiposOrdem.indexOf(a.tipo) - tiposOrdem.indexOf(b.tipo) || a.codigo.localeCompare(b.codigo),
  ),
)
const nomeTipo = (t: TipoClassificacaoDespesa) => {
  const s = TIPOS_DESPESA[t].singular
  return s.charAt(0).toUpperCase() + s.slice(1)
}

const { linhas: classificacoesConferencia, ordenacao: ordenacaoClassificacoes } = useOrdenacao(() => classificacoesOrdenadas.value, {
  tipo: (c) => nomeTipo(c.tipo),
  codigo: (c) => c.codigo,
  descricao: (c) => c.descricaoAtual ?? c.descricaoLei,
  situacao: (c) => (c.existente ? 'Já cadastrada' : 'Nova'),
})
const { linhas: fontesConferencia, ordenacao: ordenacaoFontes } = useOrdenacao(() => previa.value?.fontes, {
  fonte: (f) => f.codigoLoa,
})
const { linhas: linhasConferencia, ordenacao: ordenacaoLinhas } = useOrdenacao(() => linhas.value, {
  linha: (l) => l.linhaPlanilha,
  ug: (l) => nomeUg(l),
  pt: (l) => `${l.funcao}.${l.subfuncao}.${l.programa}.${l.acao}`,
  natureza: (l) => l.natureza,
  fonte: (l) => l.fonteCodigo,
  valor: (l) => lerValor(l.valorTexto),
})
</script>

<template>
  <section class="q-gutter-y-md">
    <header>
      <p class="sobretitulo">
        <router-link :to="`/orcamento/${etapa}`">Orçamento · Lei Orçamentária · {{ sigla }}</router-link>
      </p>
      <h1 class="titulo-pagina">Importar {{ sigla }} {{ aceitaPlanilha ? 'do PDF ou do Excel' : 'do PDF' }}</h1>
    </header>

    <!-- Resultado -->
    <template v-if="resultado">
      <div class="aviso aviso--grande" role="status">
        <q-icon name="sym_r_check_circle" class="icone-interface" size="md" />
        <div>
          <p class="q-mb-xs text-weight-bold">{{ sigla }} {{ resultado.exercicio }} gravada.</p>
          <p class="q-mb-none">
            {{ resultado.dotacoesGravadas }} dotação(ões) com valor gravado,
            <template v-if="resultado.valoresApagados">{{ resultado.valoresApagados }} valor(es) antigo(s) apagado(s), </template>
            {{ resultado.classificacoesCriadas }} classificação(ões) nova(s), {{ resultado.classificacoesAtualizadas }} descrição(ões)
            corrigida(s), {{ resultado.fontesCriadas }} fonte(s) nova(s). Total:
            <strong class="codigo">{{ formatarMoeda(resultado.total) }}</strong>.
          </p>
        </div>
      </div>
      <p v-if="erroGravacao" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erroGravacao }}</p>
      <div class="row q-gutter-sm">
        <q-btn
          unelevated
          color="primary"
          icon="sym_r_open_in_new"
          :label="`Abrir ${sigla} ${resultado.exercicio}`"
          @click="router.push(`/orcamento/${etapa}?exercicio=${resultado.exercicio}`)"
        />
        <q-btn outline color="primary" icon="sym_r_restart_alt" label="Importar outro arquivo" @click="recomecar" />
      </div>
    </template>

    <!-- Passo 1 -->
    <template v-else-if="!previa">
      <p class="texto-secundario">
        <template v-if="aceitaPlanilha">
          Envie o PDF da {{ NOMES[etapa] }} ou uma planilha do Excel (.xlsx ou .xls) com uma linha por dotação.
          <a :href="URL_MODELO_PLANILHA_POS" download="modelo-pos.xlsx">Baixar planilha modelo</a>.
        </template>
        <template v-else>Envie o PDF do {{ NOMES[etapa] }} enviado pelo Governo à ALESP.</template>
        No PDF, o sistema procura a programação da unidade orçamentária (Defensoria: 42001). Você confere e corrige tudo antes
        de gravar; nada é gravado sem a sua confirmação.
      </p>
      <q-form class="caixa bg-creme q-pa-md" novalidate @submit.prevent="lerArquivo">
        <div class="row q-col-gutter-md items-start">
          <q-file
            v-model="arquivo"
            class="col-12 col-md-6"
            :label="aceitaPlanilha ? 'PDF ou planilha da POS *' : `PDF da ${sigla} *`"
            :accept="aceitaPlanilha ? '.pdf,.xlsx,.xls,application/pdf' : '.pdf,application/pdf'"
            outlined
            dense
            clearable
            bg-color="white"
          >
            <template #prepend><q-icon name="sym_r_upload_file" class="icone-interface" /></template>
          </q-file>
          <q-input
            v-if="ehPdf"
            v-model="unidadeOrcamentaria"
            class="col-6 col-md-3"
            label="Unidade orçamentária"
            hint="Defensoria Pública: 42001"
            outlined
            dense
            bg-color="white"
            maxlength="5"
            input-class="codigo"
          />
          <div class="col-6 col-md-3">
            <q-btn type="submit" unelevated color="primary" icon="sym_r_document_scanner" label="Ler arquivo" :loading="ler.isPending.value" />
          </div>
        </div>
        <p v-if="ler.isPending.value" class="texto-secundario q-mt-sm q-mb-none">Lendo o arquivo… um PDF grande pode levar até um minuto.</p>
        <p v-if="erroLeitura" role="alert" class="aviso aviso--alerta q-mt-sm"><q-icon name="sym_r_error" />{{ erroLeitura }}</p>
      </q-form>
    </template>

    <!-- Passo 2 -->
    <template v-else>
      <p class="aviso">
        <q-icon name="sym_r_fact_check" class="icone-interface" />
        <template v-if="daPlanilha">Encontrei {{ previa.linhas.length }} dotação(ões) na planilha.</template>
        <template v-else>
          Encontrei {{ previa.linhas.length }} dotação(ões) da unidade {{ previa.unidadeCodigo }}
          {{ previa.unidadeNome ? `- ${previa.unidadeNome}` : '' }}.
        </template>
        Confira e corrija valores e descrições antes de gravar.
      </p>
      <p v-for="a in previa.avisos" :key="a" class="aviso aviso--alerta"><q-icon name="sym_r_warning" />{{ a }}</p>

      <div class="caixa q-pa-md">
        <h2 class="subtitulo">Dados da {{ sigla }}</h2>
        <div class="row q-col-gutter-md">
          <q-input
            v-model="dados.exercicio"
            class="col-6 col-md-2"
            label="Exercício *"
            outlined
            dense
            input-class="codigo"
            :error="!!erros.exercicio"
            :error-message="erros.exercicio"
          />
          <SelectPesquisavel
            v-model="dados.unidadeGestoraId"
            class="col-12 col-md-6"
            :rotulo="daPlanilha ? 'Unidade Gestora para linhas sem UG' : 'Unidade Gestora que recebe a despesa *'"
            :opcoes="opcoesUg"
            :error="!!erros.unidadeGestoraId"
            :error-message="erros.unidadeGestoraId"
          />
        </div>
        <div class="row q-col-gutter-md q-mt-xs">
          <div v-if="previa.totalUnidade != null" class="col-12 col-md-4">
            <p class="rotulo">Total da unidade no arquivo</p>
            <p class="dado codigo">{{ formatarMoeda(previa.totalUnidade) }}</p>
          </div>
          <div class="col-12 col-md-4">
            <p class="rotulo">Total a gravar</p>
            <p class="dado codigo">{{ formatarMoeda(totalEditado) }}</p>
          </div>
          <div v-if="previa.totalUnidade != null" class="col-12 col-md-4">
            <p class="rotulo">Diferença</p>
            <p class="dado codigo" :class="{ 'texto-alerta': diferenca !== 0 }">{{ formatarMoeda(diferenca) }}</p>
          </div>
        </div>
      </div>

      <div v-if="classificacoesOrdenadas.length">
        <h2 class="subtitulo">Classificações</h2>
        <p class="texto-secundario text-caption">“Nova” será cadastrada em Tabelas. Nas que já existem, mudar a descrição corrige o cadastro.</p>
        <q-markup-table flat bordered dense class="tabela-grp">
          <thead>
            <tr>
              <ThOrdenavel :ordenacao="ordenacaoClassificacoes" chave="tipo">Tipo</ThOrdenavel>
              <ThOrdenavel :ordenacao="ordenacaoClassificacoes" chave="codigo">Código</ThOrdenavel>
              <ThOrdenavel style="width: 60%" :ordenacao="ordenacaoClassificacoes" chave="descricao">Descrição</ThOrdenavel>
              <ThOrdenavel :ordenacao="ordenacaoClassificacoes" chave="situacao">Situação</ThOrdenavel>
            </tr>
          </thead>
          <tbody>
            <tr v-for="c in classificacoesConferencia" :key="chaveDe(c.tipo, c.codigo)">
              <td>{{ nomeTipo(c.tipo) }}</td>
              <td class="codigo">{{ c.codigo }}</td>
              <td>
                <q-input
                  v-model="descricoes[chaveDe(c.tipo, c.codigo)]"
                  dense
                  outlined
                  :aria-label="`Descrição de ${nomeTipo(c.tipo)} ${c.codigo}`"
                  :error="!!erros[`desc-${chaveDe(c.tipo, c.codigo)}`]"
                  :error-message="erros[`desc-${chaveDe(c.tipo, c.codigo)}`]"
                  hide-bottom-space
                />
                <div v-if="c.existente && c.descricaoLei && c.descricaoLei !== c.descricaoAtual" class="detalhe">
                  No arquivo: {{ c.descricaoLei }}
                  <a href="#" @click.prevent="descricoes[chaveDe(c.tipo, c.codigo)] = c.descricaoLei">usar esta</a>
                </div>
              </td>
              <td>
                <span class="situacao" :class="{ 'situacao--publicada': c.existente }">{{ c.existente ? 'Já cadastrada' : 'Nova' }}</span>
              </td>
            </tr>
          </tbody>
        </q-markup-table>
      </div>

      <div v-if="previa.fontes.length">
        <h2 class="subtitulo">Fontes de recurso</h2>
        <p class="texto-secundario text-caption">Escolha a fonte equivalente já cadastrada ou crie uma nova.</p>
        <q-markup-table flat bordered dense class="tabela-grp">
          <thead>
            <tr>
              <ThOrdenavel :ordenacao="ordenacaoFontes" chave="fonte">Fonte no arquivo</ThOrdenavel>
              <th class="text-left" style="width: 55%">Fonte no GRP</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="f in fontesConferencia" :key="f.codigoLoa">
              <td>
                <span class="codigo">{{ f.codigoLoa }}</span>
                <div class="detalhe">{{ f.descricaoLoa }}</div>
              </td>
              <td>
                <SelectPesquisavel
                  v-model="fontes[f.codigoLoa].fonteId"
                  :rotulo="`Fonte para ${f.codigoLoa}`"
                  :opcoes="opcoesFonte"
                  :error="!!erros[`fonte-${f.codigoLoa}`]"
                  :error-message="erros[`fonte-${f.codigoLoa}`]"
                />
                <q-input
                  v-if="fontes[f.codigoLoa].fonteId === 'NOVA'"
                  v-model="fontes[f.codigoLoa].descricao"
                  class="q-mt-xs"
                  dense
                  outlined
                  :label="`Descrição da fonte nova ${f.codigoLoa}`"
                />
              </td>
            </tr>
          </tbody>
        </q-markup-table>
      </div>

      <div>
        <h2 class="subtitulo">Dotações</h2>
        <q-markup-table flat bordered dense class="tabela-grp">
          <thead>
            <tr>
              <ThOrdenavel v-if="daPlanilha" :ordenacao="ordenacaoLinhas" chave="linha">Linha</ThOrdenavel>
              <ThOrdenavel v-if="daPlanilha" :ordenacao="ordenacaoLinhas" chave="ug">UG</ThOrdenavel>
              <ThOrdenavel :ordenacao="ordenacaoLinhas" chave="pt">Programa de trabalho</ThOrdenavel>
              <ThOrdenavel :ordenacao="ordenacaoLinhas" chave="natureza">Natureza</ThOrdenavel>
              <ThOrdenavel :ordenacao="ordenacaoLinhas" chave="fonte">Fonte</ThOrdenavel>
              <ThOrdenavel style="width: 200px" :ordenacao="ordenacaoLinhas" chave="valor" alinhar="right">Valor (R$)</ThOrdenavel>
              <th><span class="sr-only">Ações</span></th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="l in linhasConferencia" :key="l.chave">
              <td v-if="daPlanilha" class="codigo texto-secundario">{{ l.linhaPlanilha }}</td>
              <td v-if="daPlanilha" class="codigo">{{ nomeUg(l) }}</td>
              <td>
                <span class="codigo">{{ l.funcao }}.{{ l.subfuncao }}.{{ l.programa }}.{{ l.acao }}</span>
                <div class="detalhe">{{ descricaoDe('ACAO', l.acao) }}</div>
              </td>
              <td>
                <span class="codigo">{{ l.natureza }}</span>
                <div class="detalhe">{{ descricaoDe('NATUREZA', l.natureza) }}</div>
              </td>
              <td class="codigo">{{ l.fonteCodigo }}</td>
              <td>
                <q-input
                  v-model="l.valorTexto"
                  dense
                  outlined
                  input-class="codigo text-right"
                  inputmode="decimal"
                  :aria-label="`Valor de ${l.funcao}.${l.subfuncao}.${l.programa}.${l.acao} ${l.natureza} ${l.fonteCodigo}`"
                  :error="!!erros[`valor-${l.chave}`]"
                  :error-message="erros[`valor-${l.chave}`]"
                  hide-bottom-space
                />
              </td>
              <td class="text-right">
                <q-btn flat dense round color="primary" icon="sym_r_delete" aria-label="Tirar esta linha" @click="remover(l)">
                  <q-tooltip>Tirar da importação</q-tooltip>
                </q-btn>
              </td>
            </tr>
          </tbody>
        </q-markup-table>
      </div>

      <div class="column">
        <q-checkbox v-model="guardar" :label="`Guardar também este arquivo nos arquivos da ${sigla}`" />
        <q-checkbox
          v-model="substituir"
          :label="`Apagar os valores de ${sigla} já lançados em dotações que não estão neste arquivo`"
        />
      </div>
      <p v-if="erroGravacao" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erroGravacao }}</p>
      <div class="row q-gutter-sm">
        <q-btn
          unelevated
          color="primary"
          icon="sym_r_save"
          :label="`Gravar na ${sigla} ${dados.exercicio}`"
          :loading="gravar.isPending.value || guardarArquivo.isPending.value"
          @click="gravarEtapa"
        />
        <q-btn outline color="primary" icon="sym_r_close" label="Cancelar" @click="recomecar" />
      </div>
    </template>
  </section>
</template>

<style scoped>
.caixa { border: 1px solid var(--grp-borda); border-radius: 8px; }
.subtitulo { font-size: 1.05rem; margin: 0 0 0.5rem; }
.rotulo { font-size: 0.8rem; color: var(--grp-texto-secundario); margin: 0; }
.dado { margin: 0; font-weight: 700; font-size: 1.1rem; }
.detalhe { font-size: 0.78rem; color: var(--grp-texto-secundario); white-space: normal; }
.aviso--grande { align-items: flex-start; padding: 1rem; }
</style>
