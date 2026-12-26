<script setup lang="ts">
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { useOrdenacao } from '../../componentes/ordenacao'
import { computed, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ErroApi } from '../../api/cliente'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { useTamanhoMaximo } from '../tabelas/regras'
import { opcoes, useFontes, useUnidadesGestoras } from '../receita/arrecadacao'
import { formatarData, formatarMoeda, lerValor } from '../receita/formato'
import {
  type ClassificacaoLida,
  type PreviaImportacao,
  type ResultadoImportacao,
  useGravarImportacao,
  useGuardarArquivoLoa,
  useLerLoa,
} from './importacao'
import { TIPOS_DESPESA, type TipoClassificacaoDespesa } from './orcamento'

const router = useRouter()
const ler = useLerLoa()
const gravar = useGravarImportacao()
const guardarArquivo = useGuardarArquivoLoa()
const unidades = useUnidadesGestoras('orcamento')
const fontesGrp = useFontes()
const opcoesUg = computed(() => opcoes(unidades.data.value, (u) => u.nome))

// ---------- Passo 1: escolher o arquivo ----------
const arquivo = ref<File | null>(null)
const unidadeOrcamentaria = ref('42001')
const erroLeitura = ref<string | null>(null)
const tamanho = useTamanhoMaximo('orcamento')

// ---------- Passo 2: conferir e corrigir ----------
const previa = ref<PreviaImportacao | null>(null)
const lei = reactive({ exercicio: '', numeroLei: '', dataLei: '', unidadeGestoraId: null as number | null })
const descricoes = reactive<Record<string, string>>({})
const fontes = reactive<Record<string, { fonteId: number | null | 'NOVA'; descricao: string }>>({})
interface LinhaEditavel {
  chave: number
  funcao: string
  subfuncao: string
  programa: string
  acao: string
  natureza: string
  fonteCodigoLoa: string
  valorTexto: string
}
const linhas = ref<LinhaEditavel[]>([])
const guardarPdf = ref(true)
const erros = ref<Record<string, string>>({})
const erroGravacao = ref<string | null>(null)
const resultado = ref<ResultadoImportacao | null>(null)

const chaveDe = (tipo: TipoClassificacaoDespesa, codigo: string) => `${tipo}:${codigo}`
const moeda = (v: number) => v.toLocaleString('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 })

async function lerArquivo() {
  erroLeitura.value = null
  if (!arquivo.value) {
    erroLeitura.value = 'Escolha o arquivo PDF da LOA.'
    return
  }
  erroLeitura.value = tamanho.erro(arquivo.value)
  if (erroLeitura.value) return
  try {
    const p = await ler.mutateAsync({ arquivo: arquivo.value, unidadeOrcamentaria: unidadeOrcamentaria.value.trim() })
    previa.value = p
    Object.assign(lei, {
      exercicio: p.exercicio ? String(p.exercicio) : '',
      numeroLei: p.numeroLei ?? '',
      dataLei: p.dataLei ?? '',
      unidadeGestoraId: p.unidadeGestoraSugeridaId,
    })
    for (const c of p.classificacoes) descricoes[chaveDe(c.tipo, c.codigo)] = c.descricaoAtual ?? c.descricaoLei
    for (const f of p.fontes) fontes[f.codigoLoa] = { fonteId: f.fonteSugeridaId ?? 'NOVA', descricao: f.descricaoLoa }
    linhas.value = p.linhas.map((l, i) => ({ chave: i, ...l, valorTexto: moeda(l.valor) }))
    resultado.value = null
    erroGravacao.value = null
  } catch (e) {
    erroLeitura.value = e instanceof ErroApi ? e.message : 'Não foi possível ler o arquivo. Tente novamente.'
  }
}

const opcoesFonte = computed(() => [
  ...opcoes(fontesGrp.data.value, (f) => f.descricao),
  { value: 'NOVA', label: 'Criar fonte nova com o código da LOA' },
])

const totalEditado = computed(() =>
  linhas.value.reduce((s, l) => s + (Number.isNaN(lerValor(l.valorTexto)) ? 0 : lerValor(l.valorTexto)), 0),
)
const diferencaLei = computed(() =>
  previa.value?.totalUnidade == null ? 0 : Math.round((totalEditado.value - previa.value.totalUnidade) * 100) / 100,
)
const loaPublicada = computed(() => previa.value?.loaExistente?.situacao === 'PUBLICADA')

function descricaoDe(tipo: TipoClassificacaoDespesa, codigo: string) {
  return descricoes[chaveDe(tipo, codigo)] ?? ''
}

function remover(l: LinhaEditavel) {
  linhas.value = linhas.value.filter((x) => x.chave !== l.chave)
}

/** Só as classificações e fontes que ainda aparecem em alguma linha vão para a gravação. */
function usadas() {
  const chaves = new Set<string>()
  const fontesUsadas = new Set<string>()
  for (const l of linhas.value) {
    chaves.add(chaveDe('FUNCAO', l.funcao))
    chaves.add(chaveDe('SUBFUNCAO', l.subfuncao))
    chaves.add(chaveDe('PROGRAMA', l.programa))
    chaves.add(chaveDe('ACAO', l.acao))
    chaves.add(chaveDe('NATUREZA', l.natureza))
    fontesUsadas.add(l.fonteCodigoLoa)
  }
  return { chaves, fontesUsadas }
}

async function gravarNaLoa() {
  if (!previa.value) return
  erroGravacao.value = null
  const e: Record<string, string> = {}
  const exercicio = Number(lei.exercicio)
  if (!Number.isInteger(exercicio) || exercicio < 2000 || exercicio > 2100) e.exercicio = 'Informe o exercício'
  if (!lei.unidadeGestoraId) e.unidadeGestoraId = 'Escolha a Unidade Gestora'
  if (linhas.value.length === 0) e.linhas = 'Não há dotações para gravar'
  for (const l of linhas.value) {
    const v = lerValor(l.valorTexto)
    if (Number.isNaN(v) || v <= 0) e[`valor-${l.chave}`] = 'Valor inválido'
  }
  const { chaves, fontesUsadas } = usadas()
  for (const c of previa.value.classificacoes) {
    if (chaves.has(chaveDe(c.tipo, c.codigo)) && !descricaoDe(c.tipo, c.codigo).trim()) {
      e[`desc-${chaveDe(c.tipo, c.codigo)}`] = 'Informe a descrição'
    }
  }
  for (const codigo of fontesUsadas) {
    const f = fontes[codigo]
    if (f.fonteId === null) e[`fonte-${codigo}`] = 'Escolha a fonte'
    else if (f.fonteId === 'NOVA' && !f.descricao.trim()) e[`fonte-${codigo}`] = 'Informe a descrição da fonte nova'
  }
  erros.value = e
  if (Object.keys(e).length) {
    erroGravacao.value = 'Há campos a corrigir antes de gravar (marcados em vermelho).'
    return
  }
  try {
    const r = await gravar.mutateAsync({
      exercicio,
      numeroLei: lei.numeroLei.trim() || null,
      dataLei: lei.dataLei || null,
      unidadeGestoraId: lei.unidadeGestoraId!,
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
        funcao: l.funcao,
        subfuncao: l.subfuncao,
        programa: l.programa,
        acao: l.acao,
        natureza: l.natureza,
        fonteCodigoLoa: l.fonteCodigoLoa,
        valor: lerValor(l.valorTexto),
      })),
    })
    if (guardarPdf.value && arquivo.value) {
      try {
        await guardarArquivo.mutateAsync({
          exercicio: r.exercicio,
          titulo: lei.numeroLei ? `LOA ${r.exercicio} - Lei nº ${lei.numeroLei}` : `LOA ${r.exercicio}`,
          arquivo: arquivo.value,
        })
      } catch {
        erroGravacao.value = 'As dotações foram gravadas, mas o PDF não foi guardado. Guarde-o na aba Arquivos da LOA.'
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
  pt: (l) => `${l.funcao}.${l.subfuncao}.${l.programa}.${l.acao}`,
  natureza: (l) => l.natureza,
  fonte: (l) => l.fonteCodigoLoa,
  valor: (l) => lerValor(l.valorTexto),
})
</script>

<template>
  <section class="q-gutter-y-md">
    <header>
      <p class="sobretitulo"><router-link to="/orcamento/loa">Orçamento · LOA</router-link></p>
      <h1 class="titulo-pagina">Importar LOA do PDF</h1>
    </header>

    <!-- Resultado -->
    <template v-if="resultado">
      <div class="aviso aviso--grande" role="status">
        <q-icon name="sym_r_check_circle" class="icone-interface" size="md" />
        <div>
          <p class="q-mb-xs text-weight-bold">LOA {{ resultado.exercicio }} gravada{{ resultado.loaCriada ? ' (criada agora)' : '' }}.</p>
          <p class="q-mb-none">
            {{ resultado.dotacoesCriadas }} dotação(ões) incluída(s), {{ resultado.dotacoesAtualizadas }} com valor atualizado,
            {{ resultado.classificacoesCriadas }} classificação(ões) nova(s), {{ resultado.classificacoesAtualizadas }} descrição(ões)
            corrigida(s), {{ resultado.fontesCriadas }} fonte(s) nova(s). Total: <strong class="codigo">{{ formatarMoeda(resultado.total) }}</strong>.
          </p>
        </div>
      </div>
      <p v-if="erroGravacao" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erroGravacao }}</p>
      <div class="row q-gutter-sm">
        <q-btn unelevated color="primary" icon="sym_r_open_in_new" :label="`Abrir LOA ${resultado.exercicio}`" @click="router.push(`/orcamento/loa/${resultado.exercicio}`)" />
        <q-btn outline color="primary" icon="sym_r_restart_alt" label="Importar outro arquivo" @click="recomecar" />
      </div>
    </template>

    <!-- Passo 1 -->
    <template v-else-if="!previa">
      <p class="texto-secundario">
        Envie o PDF da Lei Orçamentária publicada pelo Estado. O sistema procura a programação da unidade orçamentária
        (Defensoria: 42001) e mostra o que encontrou para você conferir e corrigir. Nada é gravado antes da sua confirmação.
      </p>
      <q-form class="caixa bg-creme q-pa-md" novalidate @submit.prevent="lerArquivo">
        <div class="row q-col-gutter-md items-start">
          <q-file
            v-model="arquivo"
            class="col-12 col-md-6"
            label="PDF da LOA *"
            accept=".pdf,application/pdf"
            outlined
            dense
            clearable
            bg-color="white"
          >
            <template #prepend><q-icon name="sym_r_upload_file" class="icone-interface" /></template>
          </q-file>
          <q-input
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
        <p v-if="ler.isPending.value" class="texto-secundario q-mt-sm q-mb-none">
          Lendo o arquivo… a LOA do Estado tem mais de mil páginas, pode levar até um minuto.
        </p>
        <p v-if="erroLeitura" role="alert" class="aviso aviso--alerta q-mt-sm"><q-icon name="sym_r_error" />{{ erroLeitura }}</p>
      </q-form>
    </template>

    <!-- Passo 2 -->
    <template v-else>
      <p class="aviso">
        <q-icon name="sym_r_fact_check" class="icone-interface" />
        Encontrei {{ previa.linhas.length }} dotação(ões) da unidade {{ previa.unidadeCodigo }}
        {{ previa.unidadeNome ? `- ${previa.unidadeNome}` : '' }}. Confira e corrija valores e descrições antes de gravar.
      </p>
      <p v-for="a in previa.avisos" :key="a" class="aviso aviso--alerta"><q-icon name="sym_r_warning" />{{ a }}</p>
      <p v-if="loaPublicada" role="alert" class="aviso aviso--alerta">
        <q-icon name="sym_r_lock" />A LOA {{ previa.exercicio }} já foi publicada e não pode receber importação.
      </p>
      <p v-else-if="previa.loaExistente" class="aviso aviso--alerta">
        <q-icon name="sym_r_info" />Já existe a LOA {{ previa.exercicio }} em elaboração com
        {{ previa.loaExistente.quantidadeDotacoes }} dotação(ões). As que forem iguais terão o valor substituído pelo da
        importação; as outras continuam como estão.
      </p>

      <div class="caixa q-pa-md">
        <h2 class="subtitulo">Dados da lei</h2>
        <div class="row q-col-gutter-md">
          <q-input v-model="lei.exercicio" class="col-6 col-md-2" label="Exercício *" outlined dense input-class="codigo" :error="!!erros.exercicio" :error-message="erros.exercicio" />
          <q-input v-model="lei.numeroLei" class="col-6 col-md-2" label="Número da lei" outlined dense />
          <q-input v-model="lei.dataLei" class="col-6 col-md-2" type="date" label="Data da lei" stack-label outlined dense />
          <SelectPesquisavel
            v-model="lei.unidadeGestoraId"
            class="col-12 col-md-6"
            rotulo="Unidade Gestora que recebe a despesa *"
            :opcoes="opcoesUg"
            :error="!!erros.unidadeGestoraId"
            :error-message="erros.unidadeGestoraId"
          />
        </div>
        <div class="row q-col-gutter-md q-mt-xs">
          <div class="col-12 col-md-4">
            <p class="rotulo">Total da unidade na lei</p>
            <p class="dado codigo">{{ previa.totalUnidade == null ? '—' : formatarMoeda(previa.totalUnidade) }}</p>
          </div>
          <div class="col-12 col-md-4">
            <p class="rotulo">Total a gravar</p>
            <p class="dado codigo">{{ formatarMoeda(totalEditado) }}</p>
          </div>
          <div class="col-12 col-md-4">
            <p class="rotulo">Diferença</p>
            <p class="dado codigo" :class="{ 'texto-alerta': diferencaLei !== 0 }">{{ formatarMoeda(diferencaLei) }}</p>
          </div>
        </div>
        <p v-if="previa.dataLei" class="texto-secundario text-caption q-mb-none">
          Lido no arquivo: Lei nº {{ previa.numeroLei }}, de {{ formatarData(previa.dataLei) }}.
        </p>
      </div>

      <div>
        <h2 class="subtitulo">Classificações</h2>
        <p class="texto-secundario text-caption">
          “Nova” será cadastrada em Tabelas. Nas que já existem, mudar a descrição corrige o cadastro.
        </p>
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
                  Na lei: {{ c.descricaoLei }}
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

      <div>
        <h2 class="subtitulo">Fontes de recurso</h2>
        <p class="texto-secundario text-caption">
          Confira a fonte sugerida para cada código da LOA (ex.: 1.760.20). Escolha outra já cadastrada ou crie uma nova.
        </p>
        <q-markup-table flat bordered dense class="tabela-grp">
          <thead>
            <tr>
              <ThOrdenavel :ordenacao="ordenacaoFontes" chave="fonte">Fonte na LOA</ThOrdenavel>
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
        <h2 class="subtitulo">Dotações (despesa fixada)</h2>
        <q-markup-table flat bordered dense class="tabela-grp">
          <thead>
            <tr>
              <ThOrdenavel :ordenacao="ordenacaoLinhas" chave="pt">Programa de trabalho</ThOrdenavel>
              <ThOrdenavel :ordenacao="ordenacaoLinhas" chave="natureza">Natureza</ThOrdenavel>
              <ThOrdenavel :ordenacao="ordenacaoLinhas" chave="fonte">Fonte</ThOrdenavel>
              <ThOrdenavel style="width: 200px" :ordenacao="ordenacaoLinhas" chave="valor" alinhar="right">Valor (R$)</ThOrdenavel>
              <th><span class="sr-only">Ações</span></th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="l in linhasConferencia" :key="l.chave">
              <td>
                <span class="codigo">{{ l.funcao }}.{{ l.subfuncao }}.{{ l.programa }}.{{ l.acao }}</span>
                <div class="detalhe">{{ descricaoDe('ACAO', l.acao) }}</div>
              </td>
              <td>
                <span class="codigo">{{ l.natureza }}</span>
                <div class="detalhe">{{ descricaoDe('NATUREZA', l.natureza) }}</div>
              </td>
              <td class="codigo">{{ l.fonteCodigoLoa }}</td>
              <td>
                <q-input
                  v-model="l.valorTexto"
                  dense
                  outlined
                  input-class="codigo text-right"
                  inputmode="decimal"
                  :aria-label="`Valor de ${l.funcao}.${l.subfuncao}.${l.programa}.${l.acao} ${l.natureza} ${l.fonteCodigoLoa}`"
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

      <q-checkbox v-model="guardarPdf" label="Guardar também este PDF nos arquivos da LOA" />
      <p v-if="erroGravacao" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erroGravacao }}</p>
      <div class="row q-gutter-sm">
        <q-btn
          unelevated
          color="primary"
          icon="sym_r_save"
          :label="`Gravar na LOA ${lei.exercicio}`"
          :disable="loaPublicada"
          :loading="gravar.isPending.value || guardarArquivo.isPending.value"
          @click="gravarNaLoa"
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
