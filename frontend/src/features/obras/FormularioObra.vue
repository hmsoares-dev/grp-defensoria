<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ErroApi } from '../../api/cliente'
import { useRegistroAberto } from '../../api/registroAberto'
import { cnpjValido, cpfValido, formatarDocumento } from '../contratos/contratos'
import { formatarData, formatarMoeda } from '../receita/formato'
import {
  type ContratoObra,
  type DadosObra,
  dadosDaObra,
  enderecoVazio,
  type Obra,
  obraVazia,
  opcoesDominio,
  useContratosDisponiveis,
  useDominiosObras,
  useSalvarObra,
} from './obras'

/**
 * Cadastro da obra. Sem "obra": inclusão (escolhe o contrato primeiro). Com "obra": alteração.
 * Os campos seguem o Audesp (Nova Fase IV): Ajuste + Dados Adicionais de Obras e Serviços de Engenharia.
 */
const props = defineProps<{ obra?: Obra | null }>()
const emit = defineEmits<{ salvo: [obra: Obra]; cancelar: [] }>()

const dominios = useDominiosObras()
const salvar = useSalvarObra()

const form = reactive<DadosObra>(props.obra ? dadosDaObra(props.obra) : obraVazia())
const contrato = ref<ContratoObra | null>(props.obra?.contrato ?? null)
const erros = ref<Record<string, string>>({})
const erroGeral = ref<string | null>(null)

// ---------- Escolha do contrato (só na inclusão) ----------
const termoContrato = ref('')
const disponiveis = useContratosDisponiveis(termoContrato)

function escolherContrato(c: ContratoObra) {
  contrato.value = c
  if (!form.nome.trim()) form.nome = c.objeto.slice(0, 200)
}

// ---------- Listas ----------
const opcoesCategoria = computed(() => opcoesDominio(dominios.data.value?.categoria, { comCodigo: false, atual: props.obra?.categoria }))
/** Obras: tipos 101 a 199; serviços de engenharia: 201 a 299. */
const opcoesTipoObra = computed(() =>
  opcoesDominio(dominios.data.value?.tipoObraServico, { comCodigo: false, atual: props.obra?.tipoObraServico }).filter((o) =>
    form.categoria === 9 ? o.value >= 200 : o.value < 200,
  ),
)
const opcoesRegime = computed(() => opcoesDominio(dominios.data.value?.regimeExecucao, { comCodigo: false, atual: props.obra?.regimeExecucao }))
const opcoesArea = computed(() => opcoesDominio(dominios.data.value?.areaAtuacao, { comCodigo: false, atual: props.obra?.areaAtuacao }))
const opcoesFonte = computed(() => opcoesDominio(dominios.data.value?.fonteRecurso, { atual: props.obra?.fonteRecursoAudesp }))
const opcoesTipoContrato = computed(() => opcoesDominio(dominios.data.value?.tipoContrato, { comCodigo: false, atual: props.obra?.tipoContrato }))
const opcoesTipoObjeto = computed(() => opcoesDominio(dominios.data.value?.tipoObjeto, { comCodigo: false, atual: props.obra?.tipoObjeto }))
const opcoesTipoPessoa = [
  { value: 'PJ', label: 'Pessoa jurídica' },
  { value: 'PF', label: 'Pessoa física' },
  { value: 'PE', label: 'Pessoa estrangeira' },
]

watch(
  () => form.categoria,
  () => {
    if (form.tipoObraServico != null && !opcoesTipoObra.value.some((o) => o.value === form.tipoObraServico)) {
      form.tipoObraServico = null
    }
  },
)

const temSubcontratada = ref(!!form.subcontratadaNome)
const aberto = useRegistroAberto({
  registro: () => props.obra,
  versao: (o) => o.versao,
  dados: dadosDaObra,
  preencher: (o) => {
    Object.assign(form, dadosDaObra(o))
    contrato.value = o.contrato
    temSubcontratada.value = !!form.subcontratadaNome
  },
  estado: () => form,
})
watch(temSubcontratada, (v) => {
  if (!v) {
    form.subcontratadaTipoPessoa = null
    form.subcontratadaDocumento = null
    form.subcontratadaNome = null
  } else if (!form.subcontratadaTipoPessoa) {
    form.subcontratadaTipoPessoa = 'PJ'
  }
})

watch(
  () => form.licencaAmbiental,
  (v) => {
    if (v && form.licencas.length === 0) adicionarLicenca()
  },
)

function adicionarLocal() {
  form.enderecos.push(enderecoVazio())
}
function removerLocal(i: number) {
  form.enderecos.splice(i, 1)
}
function adicionarLicenca() {
  form.licencas.push({ tipo: '', numero: '', dataEmissao: null, dataValidade: null })
}
function removerLicenca(i: number) {
  form.licencas.splice(i, 1)
}

/** Abre o ponto no mapa (OpenStreetMap) para conferir a latitude e a longitude. */
function linkMapa(lat: number | null, lon: number | null): string | null {
  if (lat == null || lon == null) return null
  return `https://www.openstreetmap.org/?mlat=${lat}&mlon=${lon}#map=17/${lat}/${lon}`
}

/** Aceita "-23,5505" (vírgula) ou "-23.5505" e também "-23.5505, -46.6333" colado do mapa no campo da latitude. */
function lerCoordenada(texto: string | number | null): number | null {
  if (texto === null || texto === '') return null
  const n = Number(String(texto).trim().replace(',', '.'))
  return Number.isFinite(n) ? n : null
}

function colarCoordenadas(i: number, texto: string | number | null) {
  const s = String(texto ?? '')
  const m = /^\s*(-?\d+[.,]\d+)\s*[,;\s]\s*(-?\d+[.,]\d+)\s*$/.exec(s)
  const e = form.enderecos[i]
  if (!e) return
  if (m?.[1] && m[2]) {
    e.latitude = lerCoordenada(m[1])
    e.longitude = lerCoordenada(m[2])
  } else {
    e.latitude = lerCoordenada(s)
  }
}

const dataPrevistaTermino = computed(() => {
  if (!form.dataInicioObra || !form.prazoExecucaoDias || form.prazoExecucaoDias < 1) return null
  const d = new Date(`${form.dataInicioObra}T12:00:00`)
  d.setDate(d.getDate() + Number(form.prazoExecucaoDias) - 1)
  return d.toISOString().slice(0, 10)
})

// ---------- Salvar ----------
function textoOuNulo(v: string | null): string | null {
  return v == null || v.trim() === '' ? null : v.trim()
}
function numeroOuNulo(v: number | string | null): number | null {
  if (v === null || v === '') return null
  const n = Number(String(v).replace(',', '.'))
  return Number.isFinite(n) ? n : null
}

function validar(): boolean {
  const e: Record<string, string> = {}
  if (!contrato.value) e.contrato = 'Escolha o contrato da obra'
  if (!form.nome.trim()) e.nome = 'Informe o nome da obra'
  if (!form.categoria) e.categoria = 'Escolha se é obra ou serviço de engenharia'
  if (!form.tipoObraServico) e.tipoObraServico = 'Escolha o tipo de obra ou serviço'
  if (!form.regimeExecucao) e.regimeExecucao = 'Escolha o regime de execução'
  if ((form.codigoContratoAudesp ?? '').trim().length > 25) e.codigoContratoAudesp = 'No máximo 25 caracteres'
  if ((form.codigoEditalAudesp ?? '').trim().length > 25) e.codigoEditalAudesp = 'No máximo 25 caracteres'
  if (form.subcontratadaTipoPessoa === 'PJ' && form.subcontratadaDocumento && !cnpjValido(form.subcontratadaDocumento)) e.subcontratadaDocumento = 'CNPJ inválido'
  if (form.subcontratadaTipoPessoa === 'PF' && form.subcontratadaDocumento && !cpfValido(form.subcontratadaDocumento)) e.subcontratadaDocumento = 'CPF inválido'
  if (form.remanescente && !textoOuNulo(form.codigoEditalRemanescente))
    e.codigoEditalRemanescente = 'Informe o código do edital da primeira contratação'
  form.enderecos.forEach((x, i) => {
    if (!x.descricao.trim()) e[`endereco${i}`] = 'Informe o endereço ou a descrição do local'
    if (x.latitude != null && (x.latitude < -90 || x.latitude > 90)) e[`lat${i}`] = 'Latitude entre -90 e 90'
    if (x.longitude != null && (x.longitude < -180 || x.longitude > 180)) e[`lon${i}`] = 'Longitude entre -180 e 180'
  })
  if (form.enderecos.length === 0) e.enderecos = 'Informe ao menos um local da obra'
  erros.value = e
  return Object.keys(e).length === 0
}

async function enviar() {
  erroGeral.value = null
  if (!validar()) {
    erroGeral.value = 'Confira os campos destacados.'
    return
  }
  const dados: DadosObra = {
    ...form,
    nome: form.nome.trim(),
    codigoContratoAudesp: textoOuNulo(form.codigoContratoAudesp),
    codigoEditalAudesp: textoOuNulo(form.codigoEditalAudesp),
    itensLicitacao: textoOuNulo(form.itensLicitacao),
    numeroParcelas: numeroOuNulo(form.numeroParcelas),
    valorParcela: numeroOuNulo(form.valorParcela),
    subcontratadaDocumento: textoOuNulo(form.subcontratadaDocumento),
    subcontratadaNome: textoOuNulo(form.subcontratadaNome),
    codigoEditalRemanescente: form.remanescente ? textoOuNulo(form.codigoEditalRemanescente) : null,
    prazoExecucaoDias: numeroOuNulo(form.prazoExecucaoDias),
    responsavelTecnico: textoOuNulo(form.responsavelTecnico),
    artRrt: textoOuNulo(form.artRrt),
    observacao: textoOuNulo(form.observacao),
    enderecos: form.enderecos.map((x) => ({
      ...x,
      descricao: x.descricao.trim(),
      municipioNome: textoOuNulo(x.municipioNome),
      municipioAudesp: numeroOuNulo(x.municipioAudesp),
    })),
    licencas: form.licencaAmbiental ? form.licencas : [],
  }
  try {
    const salva = await salvar.mutateAsync({ id: props.obra?.id ?? null, versao: aberto.versao.value, contratoId: contrato.value?.id ?? null, dados })
    if (props.obra) aberto.gravado(salva)
    emit('salvo', salva)
  } catch (e) {
    if (e instanceof ErroApi) {
      erros.value = { ...e.campos }
      erroGeral.value = e.message
    } else {
      erroGeral.value = 'Não foi possível salvar a obra.'
    }
  }
}
</script>

<template>
  <q-form novalidate class="q-gutter-y-lg" @submit.prevent="enviar">
    <!-- Contrato -->
    <fieldset class="bloco">
      <legend>Contrato da obra</legend>
      <template v-if="!obra && !contrato">
        <p class="texto-secundario q-mt-none">
          A obra é ligada a um contrato já cadastrado no módulo Contratos. Pesquise pelo número, processo, objeto ou
          fornecedor.
        </p>
        <q-input
          v-model="termoContrato"
          label="Pesquisar contrato"
          outlined
          dense
          clearable
          debounce="300"
          :error="!!erros.contrato"
          :error-message="erros.contrato"
        >
          <template #prepend><q-icon name="sym_r_search" /></template>
        </q-input>
        <p v-if="disponiveis.isPending.value" class="texto-secundario">Carregando…</p>
        <p v-else-if="(disponiveis.data.value ?? []).length === 0" class="texto-secundario">
          Nenhum contrato sem obra encontrado. Cadastre o contrato no módulo Contratos.
        </p>
        <q-list v-else bordered separator class="lista-contratos" aria-label="Contratos sem obra">
          <q-item v-for="c in disponiveis.data.value" :key="c.id" clickable @click="escolherContrato(c)">
            <q-item-section>
              <q-item-label>
                <strong>Contrato {{ c.numeroAno }}</strong>
                <span class="texto-secundario"> · UG {{ c.unidadeGestoraCodigo }} · processo {{ c.processo ?? '—' }}</span>
              </q-item-label>
              <q-item-label caption lines="2">{{ c.objeto }}</q-item-label>
              <q-item-label caption>{{ c.fornecedores.map((f) => f.nome).join(', ') }}</q-item-label>
            </q-item-section>
            <q-item-section side>
              <span class="codigo">{{ formatarMoeda(c.valorAtual) }}</span>
              <q-btn flat dense no-caps color="primary" label="Escolher" :aria-label="`Escolher contrato ${c.numeroAno}`" />
            </q-item-section>
          </q-item>
        </q-list>
      </template>
      <div v-else-if="contrato" class="resumo-contrato">
        <div><span class="texto-secundario">Contrato</span> <strong>{{ contrato.numeroAno }}</strong></div>
        <div><span class="texto-secundario">UG</span> {{ contrato.unidadeGestoraCodigo }} · {{ contrato.unidadeGestoraNome }}</div>
        <div><span class="texto-secundario">Processo</span> {{ contrato.processo ?? '—' }}</div>
        <div><span class="texto-secundario">Valor atualizado</span> {{ formatarMoeda(contrato.valorAtual) }}</div>
        <div>
          <span class="texto-secundario">Vigência</span>
          {{ contrato.dataInicioVigencia ? formatarData(contrato.dataInicioVigencia) : '—' }} a
          {{ contrato.dataFinalAtual ? formatarData(contrato.dataFinalAtual) : '—' }}
        </div>
        <div class="largo">
          <span class="texto-secundario">Contratada </span>
          <span v-for="f in contrato.fornecedores" :key="f.documento">
            {{ f.nome }} ({{ formatarDocumento(f.documento) }})
          </span>
        </div>
        <div class="largo"><span class="texto-secundario">Objeto</span> {{ contrato.objeto }}</div>
        <q-btn
          v-if="!obra"
          flat
          dense
          no-caps
          color="primary"
          icon="sym_r_swap_horiz"
          label="Trocar contrato"
          @click="contrato = null"
        />
      </div>
    </fieldset>

    <template v-if="contrato">
      <!-- Obra -->
      <fieldset class="bloco">
        <legend>Obra ou serviço de engenharia</legend>
        <div class="row q-col-gutter-md">
          <q-input
            v-model="form.nome"
            class="col-12"
            label="Nome da obra *"
            maxlength="200"
            outlined
            dense
            hint="Nome curto para achar a obra (ex.: Reforma da Unidade Santana)"
            :error="!!erros.nome"
            :error-message="erros.nome"
          />
          <q-select
            v-model="form.categoria"
            class="col-12 col-md-4"
            :options="opcoesCategoria"
            label="Categoria *"
            emit-value
            map-options
            outlined
            dense
            :error="!!erros.categoria"
            :error-message="erros.categoria"
          />
          <q-select
            v-model="form.tipoObraServico"
            class="col-12 col-md-8"
            :options="opcoesTipoObra"
            label="Tipo de obra ou serviço *"
            emit-value
            map-options
            outlined
            dense
            :error="!!erros.tipoObraServico"
            :error-message="erros.tipoObraServico"
          />
          <q-select
            v-model="form.regimeExecucao"
            class="col-12 col-md-6"
            :options="opcoesRegime"
            label="Regime de execução *"
            emit-value
            map-options
            outlined
            dense
            :error="!!erros.regimeExecucao"
            :error-message="erros.regimeExecucao"
          />
          <q-select
            v-model="form.areaAtuacao"
            class="col-12 col-md-6"
            :options="opcoesArea"
            label="Área de atuação"
            emit-value
            map-options
            outlined
            dense
            clearable
          />
          <q-input
            v-model="form.dataInicioObra"
            class="col-12 col-sm-6 col-md-3"
            type="date"
            label="Início da obra"
            stack-label
            outlined
            dense
          />
          <q-input
            v-model.number="form.prazoExecucaoDias"
            class="col-12 col-sm-6 col-md-3"
            type="number"
            min="1"
            label="Prazo de execução (dias)"
            outlined
            dense
            :hint="dataPrevistaTermino ? `Término previsto: ${formatarData(dataPrevistaTermino)}` : undefined"
          />
          <q-input
            v-model="form.responsavelTecnico"
            class="col-12 col-md-4"
            label="Responsável técnico"
            maxlength="200"
            outlined
            dense
          />
          <q-input v-model="form.artRrt" class="col-12 col-md-2" label="ART/RRT" maxlength="50" outlined dense />
        </div>
      </fieldset>

      <!-- Locais -->
      <fieldset class="bloco">
        <legend>Local da obra</legend>
        <p class="texto-secundario q-mt-none">
          O TCE-SP pede a latitude e a longitude de cada local. No Google Maps, clique com o botão direito no ponto e
          copie os números; você pode colar os dois juntos no campo da latitude.
        </p>
        <p v-if="erros.enderecos" class="texto-alerta">{{ erros.enderecos }}</p>
        <div v-for="(e, i) in form.enderecos" :key="i" class="row q-col-gutter-md local">
          <q-input
            v-model="e.descricao"
            class="col-12 col-md-6"
            :label="`Endereço ou descrição do local ${form.enderecos.length > 1 ? i + 1 : ''} *`"
            maxlength="300"
            outlined
            dense
            :error="!!erros[`endereco${i}`]"
            :error-message="erros[`endereco${i}`]"
          />
          <q-input v-model="e.municipioNome" class="col-12 col-sm-8 col-md-4" label="Município" maxlength="100" outlined dense />
          <q-input
            v-model.number="e.municipioAudesp"
            class="col-12 col-sm-4 col-md-2"
            type="number"
            label="Cód. Audesp"
            outlined
            dense
            hint="Código do município no Audesp"
          />
          <q-input
            :model-value="e.latitude ?? ''"
            class="col-12 col-sm-5 col-md-3"
            label="Latitude"
            outlined
            dense
            inputmode="decimal"
            hint="Ex.: -23.550520"
            :error="!!erros[`lat${i}`]"
            :error-message="erros[`lat${i}`]"
            @update:model-value="colarCoordenadas(i, $event)"
          />
          <q-input
            :model-value="e.longitude ?? ''"
            class="col-12 col-sm-5 col-md-3"
            label="Longitude"
            outlined
            dense
            inputmode="decimal"
            hint="Ex.: -46.633308"
            :error="!!erros[`lon${i}`]"
            :error-message="erros[`lon${i}`]"
            @update:model-value="e.longitude = lerCoordenada($event)"
          />
          <div class="col-12 col-md-6 row items-center q-gutter-sm">
            <q-btn
              v-if="linkMapa(e.latitude, e.longitude)"
              flat
              dense
              no-caps
              color="primary"
              icon="sym_r_map"
              label="Ver no mapa"
              :href="linkMapa(e.latitude, e.longitude)!"
              target="_blank"
            />
            <q-btn
              v-if="form.enderecos.length > 1"
              flat
              dense
              no-caps
              color="primary"
              icon="sym_r_delete"
              label="Remover local"
              @click="removerLocal(i)"
            />
          </div>
        </div>
        <q-btn outline color="primary" icon="sym_r_add_location_alt" label="Adicionar outro local" no-caps @click="adicionarLocal" />
      </fieldset>

      <!-- Licenças e remanescente -->
      <fieldset class="bloco">
        <legend>Licença ambiental e remanescente</legend>
        <q-toggle v-model="form.licencaAmbiental" label="A obra tem licença ambiental" color="primary" />
        <div v-if="form.licencaAmbiental" class="q-mt-sm">
          <div v-for="(l, i) in form.licencas" :key="i" class="row q-col-gutter-md local">
            <q-input v-model="l.tipo" class="col-12 col-md-3" label="Tipo (LP, LI, LO…)" maxlength="60" outlined dense />
            <q-input v-model="l.numero" class="col-12 col-md-3" label="Número" maxlength="60" outlined dense />
            <q-input v-model="l.dataEmissao" class="col-6 col-md-2" type="date" stack-label label="Emissão" outlined dense />
            <q-input v-model="l.dataValidade" class="col-6 col-md-2" type="date" stack-label label="Validade" outlined dense />
            <div class="col-12 col-md-2 row items-center">
              <q-btn flat dense no-caps color="primary" icon="sym_r_delete" label="Remover" @click="removerLicenca(i)" />
            </div>
          </div>
          <q-btn outline color="primary" icon="sym_r_add" label="Adicionar licença" no-caps @click="adicionarLicenca" />
        </div>
        <div class="q-mt-md">
          <q-toggle
            v-model="form.remanescente"
            label="É remanescente de obra (contratação para concluir obra iniciada por outro contrato)"
            color="primary"
          />
          <q-input
            v-if="form.remanescente"
            v-model="form.codigoEditalRemanescente"
            class="q-mt-sm campo-medio"
            label="Código do edital da primeira contratação (Audesp) *"
            maxlength="25"
            outlined
            dense
            :error="!!erros.codigoEditalRemanescente"
            :error-message="erros.codigoEditalRemanescente"
          />
        </div>
      </fieldset>

      <!-- Audesp -->
      <fieldset class="bloco">
        <legend>Dados do contrato para o TCE-SP (Audesp)</legend>
        <p class="texto-secundario q-mt-none">
          Informações que o Audesp pede no documento "Ajuste" e que não ficam no cadastro do contrato. Os códigos são os
          gerados pelo PNCP/Audesp para o edital e o contrato.
        </p>
        <div class="row q-col-gutter-md">
          <q-input
            v-model="form.codigoEditalAudesp"
            class="col-12 col-md-6"
            label="Código do edital no Audesp"
            maxlength="25"
            outlined
            dense
            counter
            :error="!!erros.codigoEditalAudesp"
            :error-message="erros.codigoEditalAudesp"
          />
          <q-input
            v-model="form.codigoContratoAudesp"
            class="col-12 col-md-6"
            label="Código do contrato no Audesp"
            maxlength="25"
            outlined
            dense
            counter
            :error="!!erros.codigoContratoAudesp"
            :error-message="erros.codigoContratoAudesp"
          />
          <q-input
            v-model="form.itensLicitacao"
            class="col-12 col-md-4"
            label="Itens da licitação"
            outlined
            dense
            hint="Números dos itens do edital, separados por vírgula (ex.: 1, 2)"
          />
          <q-select
            v-model="form.tipoContrato"
            class="col-12 col-md-4"
            :options="opcoesTipoContrato"
            label="Tipo de contrato"
            emit-value
            map-options
            outlined
            dense
          />
          <q-select
            v-model="form.tipoObjeto"
            class="col-12 col-md-4"
            :options="opcoesTipoObjeto"
            label="Tipo de objeto"
            emit-value
            map-options
            outlined
            dense
          />
          <q-select
            v-model="form.fonteRecursoAudesp"
            class="col-12 col-md-6"
            :options="opcoesFonte"
            label="Fonte de recursos (Audesp)"
            emit-value
            map-options
            outlined
            dense
            clearable
          />
          <q-input
            v-model.number="form.numeroParcelas"
            class="col-6 col-md-3"
            type="number"
            min="1"
            label="Número de parcelas"
            outlined
            dense
          />
          <q-input
            v-model.number="form.valorParcela"
            class="col-6 col-md-3"
            type="number"
            min="0"
            step="0.01"
            label="Valor da parcela (R$)"
            outlined
            dense
          />
        </div>
        <q-toggle v-model="temSubcontratada" class="q-mt-sm" label="Há empresa subcontratada" color="primary" />
        <div v-if="temSubcontratada" class="row q-col-gutter-md q-mt-xs">
          <q-select
            v-model="form.subcontratadaTipoPessoa"
            class="col-12 col-md-3"
            :options="opcoesTipoPessoa"
            label="Tipo de pessoa"
            emit-value
            map-options
            outlined
            dense
          />
          <q-input v-model="form.subcontratadaDocumento" class="col-12 col-md-3" label="CNPJ/CPF" outlined dense :error="!!erros.subcontratadaDocumento" :error-message="erros.subcontratadaDocumento" />
          <q-input v-model="form.subcontratadaNome" class="col-12 col-md-6" label="Nome" maxlength="100" outlined dense />
        </div>
      </fieldset>

      <q-input v-model="form.observacao" type="textarea" autogrow label="Observações" maxlength="2000" outlined dense />
    </template>

    <p v-if="erroGeral" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erroGeral }}</p>

    <div class="row justify-end q-gutter-sm">
      <q-btn outline color="primary" label="Cancelar" @click="emit('cancelar')" />
      <q-btn
        type="submit"
        unelevated
        color="primary"
        icon="sym_r_save"
        :label="obra ? 'Salvar alterações' : 'Cadastrar obra'"
        :disable="!contrato"
        :loading="salvar.isPending.value"
      />
    </div>
  </q-form>
</template>

<style scoped>
.bloco {
  border: 1px solid var(--grp-interface);
  border-radius: 8px;
  padding: 0.75rem 1rem 1rem;
  margin: 0;
}
.bloco legend {
  color: var(--grp-primario);
  font-weight: 600;
  padding: 0 0.25rem;
}
.lista-contratos {
  border-radius: 8px;
  max-height: 420px;
  overflow: auto;
}
.resumo-contrato {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem 2rem;
  align-items: center;
}
.resumo-contrato .largo { flex-basis: 100%; }
.local {
  padding-bottom: 0.5rem;
  margin-bottom: 0.5rem;
  border-bottom: 1px dashed var(--grp-interface);
}
.campo-medio { max-width: 420px; }
</style>
