<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ErroApi } from '../../api/cliente'
import { useRegistroAberto } from '../../api/registroAberto'
import { useAcesso } from '../inicio/usuario'
import { baixarArquivo } from '../obras/obras'
import { formatarData, formatarMoeda } from '../receita/formato'
import {
  AVALIACOES,
  COMBUSTIVEIS_ABASTECIMENTO,
  type DadosAtestado,
  dadosDoAtestado,
  TIPOS_ATESTADO,
  urlDocumentoAtestado,
  useAcaoAtestado,
  useAtestado,
  useEmpresasFrota,
  useSalvarAtestado,
  useVeiculos,
} from './frota'

/** Frota › Atestado: preenchimento pela Unidade, envio ao DIM, Word para o SEI e devolução para correção. */
const props = defineProps<{ id: number }>()
const router = useRouter()
const $q = useQuasar()
const id = computed(() => props.id)
const consulta = useAtestado(id)
const empresas = useEmpresasFrota()
const veiculos = useVeiculos()
const salvar = useSalvarAtestado(id)
const acao = useAcaoAtestado(id)
const { editar: podeEditar, completo: ehDim } = useAcesso('frota')

const a = computed(() => consulta.data.value)
const tipo = computed(() => a.value?.resumo.tipo ?? 'LOCACAO')
const travado = computed(() => !podeEditar.value || a.value?.resumo.situacao === 'ENVIADO')
const form = ref<DadosAtestado | null>(null)
const aberto = useRegistroAberto({
  registro: () => a.value,
  chave: (v) => v.resumo.id,
  versao: (v) => v.versao,
  dados: dadosDoAtestado,
  preencher: (v) => (form.value = dadosDoAtestado(v)),
  estado: () => form.value,
})

const erro = ref<string | null>(null)
const aviso = ref<string | null>(null)

const opcoesEmpresa = computed(() =>
  (empresas.data.value ?? [])
    .filter((e) => e.servico === tipo.value && (e.ativa || e.id === form.value?.empresaId))
    .map((e) => ({ value: e.id, label: e.numeroContrato ? `${e.nome} (contrato ${e.numeroContrato})` : e.nome })),
)
const opcoesLocados = computed(() =>
  (veiculos.data.value ?? [])
    .filter((v) => v.propriedade === 'LOCADO')
    .map((v) => ({ value: v.id, label: `${v.placa} - ${v.marcaModelo}${v.unidadeId === a.value?.resumo.unidadeId ? '' : ` (${v.unidade})`}` })),
)
const opcoesVeiculosUnidade = computed(() =>
  (veiculos.data.value ?? [])
    .filter((v) => v.ativo && (v.unidadeId === a.value?.resumo.unidadeId || form.value?.abastecimentos.some((b) => b.veiculoId === v.id)))
    .map((v) => ({ value: v.id, label: `${v.placa} - ${v.marcaModelo}` })),
)

const soma = (xs: (number | null)[]) => xs.reduce<number>((s, x) => s + (Number(x) || 0), 0)
const totais = computed(() => {
  const f = form.value
  if (!f) return { km: 0, valor: 0, litros: 0 }
  if (tipo.value === 'APLICATIVO') return { km: soma(f.corridas.map((c) => c.km)), valor: soma(f.corridas.map((c) => c.valor)), litros: 0 }
  if (tipo.value === 'COMBUSTIVEL')
    return { km: 0, valor: soma(f.abastecimentos.map((b) => b.valor)), litros: soma(f.abastecimentos.map((b) => b.litros)) }
  return {
    km: soma(f.veiculos.map((v) => (v.kmInicial != null && v.kmFinal != null ? v.kmFinal - v.kmInicial : null))),
    valor: a.value?.resumo.valor ?? 0,
    litros: 0,
  }
})

function novaLinha() {
  const f = form.value!
  const data = a.value!.periodoInicio
  if (tipo.value === 'LOCACAO') f.veiculos.push({ veiculoId: null, kmInicial: null, kmFinal: null, observacao: null })
  else if (tipo.value === 'APLICATIVO')
    f.corridas.push({ data, numeroChamado: null, solicitante: '', passageiro: null, origem: null, destino: '', justificativa: '', km: null, valor: null })
  else {
    const ultimo = f.abastecimentos.at(-1)
    f.abastecimentos.push({
      data: ultimo?.data ?? data,
      cupom: null,
      veiculoId: ultimo?.veiculoId ?? (opcoesVeiculosUnidade.value.length === 1 ? Number(opcoesVeiculosUnidade.value[0]!.value) : null),
      posto: ultimo?.posto ?? null,
      hodometro: null,
      combustivel: ultimo?.combustivel ?? 'ETANOL',
      litros: null,
      valor: null,
    })
  }
}

function limparNumeros(d: DadosAtestado): DadosAtestado {
  const n = (v: number | null | string) => (v === '' || v == null ? null : Number(v))
  return {
    ...d,
    ocorrencias: d.ocorrencias || null,
    veiculos: d.veiculos.map((v) => ({ ...v, kmInicial: n(v.kmInicial), kmFinal: n(v.kmFinal), observacao: v.observacao || null })),
    corridas: d.corridas.map((c) => ({ ...c, km: n(c.km), valor: n(c.valor) })),
    abastecimentos: d.abastecimentos.map((b) => ({ ...b, hodometro: n(b.hodometro), litros: n(b.litros), valor: n(b.valor) })),
  }
}

async function gravar(silencioso = false): Promise<boolean> {
  erro.value = null
  aviso.value = null
  try {
    aberto.gravado(await salvar.mutateAsync({ versao: aberto.versao.value!, dados: limparNumeros(form.value!) }))
    if (!silencioso) aviso.value = 'Atestado salvo. Ele ainda não foi enviado ao DIM.'
    return true
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
    return false
  }
}

function enviar() {
  $q.dialog({
    title: 'Enviar o atestado ao DIM?',
    message: 'Depois de enviado, o atestado não pode mais ser alterado pela Unidade (só se o DIM devolver).',
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Enviar', unelevated: true, color: 'primary' },
  }).onOk(async () => {
    if (!(await gravar(true))) return
    try {
      await acao.mutateAsync({ acao: 'envio' })
      aviso.value = 'Atestado enviado ao DIM.'
    } catch (e) {
      erro.value = e instanceof ErroApi ? e.message : 'Não foi possível enviar.'
    }
  })
}

function devolver() {
  $q.dialog({
    title: 'Devolver o atestado à Unidade?',
    message: 'Diga o que precisa ser corrigido. O atestado volta para preenchimento.',
    prompt: { model: '', type: 'textarea', outlined: true, isValid: (v: string) => v.trim().length > 0 },
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Devolver', unelevated: true, color: 'negative' },
  }).onOk(async (motivo: string) => {
    try {
      await acao.mutateAsync({ acao: 'devolucao', motivo })
      aviso.value = 'Atestado devolvido à Unidade.'
    } catch (e) {
      erro.value = e instanceof ErroApi ? e.message : 'Não foi possível devolver.'
    }
  })
}

function excluir() {
  $q.dialog({
    title: 'Excluir este atestado?',
    message: 'O rascunho será apagado.',
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(async () => {
    try {
      await acao.mutateAsync({ acao: 'exclusao' })
      router.push('/frota/atestados')
    } catch (e) {
      erro.value = e instanceof ErroApi ? e.message : 'Não foi possível excluir.'
    }
  })
}

async function baixarWord() {
  erro.value = null
  try {
    if (!travado.value && !(await gravar(true))) return
    await baixarArquivo(urlDocumentoAtestado(id.value), 'atestado.docx')
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível gerar o Word.'
  }
}
</script>

<template>
  <section class="q-gutter-y-md">
    <p v-if="consulta.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="consulta.error.value" class="texto-alerta">Não foi possível carregar: {{ consulta.error.value.message }}</p>
    <template v-else-if="a && form">
      <header class="row items-end justify-between q-gutter-sm">
        <div>
          <p class="sobretitulo"><router-link to="/frota/atestados" class="link">Atestados</router-link> › {{ a.resumo.unidade }}</p>
          <h1 class="titulo-pagina">
            <q-icon :name="TIPOS_ATESTADO[a.resumo.tipo].icone" class="icone-interface" /> {{ TIPOS_ATESTADO[a.resumo.tipo].rotulo }}
          </h1>
          <p class="q-my-none">
            <strong>{{ a.resumo.referencia }}</strong>
            <span class="texto-secundario"> · {{ formatarData(a.periodoInicio) }} a {{ formatarData(a.periodoFim) }} · prazo {{ formatarData(a.resumo.prazo) }}</span>
            <q-badge v-if="a.resumo.situacao === 'ENVIADO'" class="q-ml-sm" :color="a.resumo.atrasado ? 'warning' : 'primary'" :label="a.resumo.atrasado ? 'Enviado com atraso' : 'Enviado'" />
            <q-badge v-else class="q-ml-sm" :color="a.resumo.atrasado ? 'negative' : 'info'" :label="a.resumo.atrasado ? 'Atrasado' : 'Em preenchimento'" />
          </p>
          <p v-if="a.resumo.situacao === 'ENVIADO' && a.resumo.enviadoEm" class="texto-secundario pequeno q-my-none">
            Enviado por {{ a.enviadoPor }} em {{ new Date(a.resumo.enviadoEm).toLocaleString('pt-BR') }}
          </p>
        </div>
        <div class="row q-gutter-sm">
          <q-btn outline color="primary" no-caps icon="sym_r_description" label="Baixar Word" @click="baixarWord" />
          <q-btn v-if="ehDim && a.resumo.situacao === 'ENVIADO'" outline color="negative" no-caps icon="sym_r_undo" label="Devolver à Unidade" @click="devolver" />
          <q-btn v-if="!travado" flat color="negative" no-caps icon="sym_r_delete" label="Excluir" @click="excluir" />
          <q-btn v-if="!travado" outline color="primary" no-caps icon="sym_r_save" label="Salvar" :loading="salvar.isPending.value" @click="gravar()" />
          <q-btn v-if="!travado" unelevated color="primary" no-caps icon="sym_r_send" label="Enviar ao DIM" :loading="acao.isPending.value" @click="enviar" />
        </div>
      </header>

      <p v-if="a.resumo.devolucaoMotivo && a.resumo.situacao === 'RASCUNHO'" role="alert" class="aviso aviso--alerta">
        <q-icon name="sym_r_undo" />Devolvido pelo DIM para correção: {{ a.resumo.devolucaoMotivo }}
      </p>
      <p v-if="aviso" role="status" class="aviso"><q-icon name="sym_r_check_circle" />{{ aviso }}</p>
      <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>

      <div class="bloco q-gutter-y-sm">
        <div class="row q-col-gutter-md">
          <q-select v-model="form.empresaId" class="col-12 col-md-6" :options="opcoesEmpresa" emit-value map-options label="Empresa contratada *" outlined dense :readonly="travado" />
          <div v-if="tipo !== 'LOCACAO'" class="col-12 col-md-6 row items-center">
            <q-toggle v-model="form.houveUtilizacao" color="primary" :disable="travado"
              :label="tipo === 'COMBUSTIVEL' ? 'Houve abastecimento na quinzena' : 'Houve utilização do serviço no mês'" />
          </div>
        </div>
      </div>

      <!-- Locação -->
      <div v-if="tipo === 'LOCACAO'" class="bloco">
        <h2 class="titulo-secao">Veículos locados utilizados no mês</h2>
        <div v-for="(v, i) in form.veiculos" :key="i" class="row q-col-gutter-sm items-center linha">
          <q-select v-model="v.veiculoId" class="col-12 col-md-4" :options="opcoesLocados" emit-value map-options label="Veículo *" outlined dense :readonly="travado" />
          <q-input v-model.number="v.kmInicial" class="col-6 col-md-2" type="number" min="0" label="Km inicial" outlined dense :readonly="travado" />
          <q-input v-model.number="v.kmFinal" class="col-6 col-md-2" type="number" min="0" label="Km final" outlined dense :readonly="travado" />
          <div class="col-6 col-md-1 texto-secundario pequeno">
            {{ v.kmInicial != null && v.kmFinal != null && String(v.kmInicial) !== '' && String(v.kmFinal) !== '' ? `${(Number(v.kmFinal) - Number(v.kmInicial)).toLocaleString('pt-BR')} km` : '' }}
          </div>
          <q-input v-model="v.observacao" class="col" label="Observação" outlined dense maxlength="1000" :readonly="travado" />
          <q-btn v-if="!travado" flat round dense color="negative" icon="sym_r_close" :aria-label="`Tirar o veículo ${i + 1}`" @click="form.veiculos.splice(i, 1)" />
        </div>
        <p v-if="!form.veiculos.length" class="vazio">Nenhum veículo. Inclua os veículos locados que a Unidade usou no mês.</p>
      </div>

      <!-- Aplicativo -->
      <div v-if="tipo === 'APLICATIVO' && form.houveUtilizacao" class="bloco">
        <h2 class="titulo-secao">Corridas do mês</h2>
        <div v-for="(c, i) in form.corridas" :key="i" class="linha">
          <div class="row q-col-gutter-sm items-center">
            <q-input v-model="c.data" class="col-6 col-md-2" type="date" stack-label label="Data *" outlined dense :min="a.periodoInicio" :max="a.periodoFim" :readonly="travado" />
            <q-input v-model="c.numeroChamado" class="col-6 col-md-2" label="Nº chamado" outlined dense maxlength="30" :readonly="travado" />
            <q-input v-model="c.solicitante" class="col-12 col-md-4" label="Solicitante *" outlined dense maxlength="150" :readonly="travado" />
            <q-input v-model="c.passageiro" class="col-12 col-md-4" label="Passageiro" outlined dense maxlength="150" :readonly="travado" />
            <q-input v-model="c.origem" class="col-12 col-md-4" label="Origem" outlined dense maxlength="300" :readonly="travado" />
            <q-input v-model="c.destino" class="col-12 col-md-4" label="Destino *" outlined dense maxlength="300" :readonly="travado" />
            <q-input v-model.number="c.km" class="col-6 col-md-2" type="number" min="0" step="0.1" label="Km" outlined dense :readonly="travado" />
            <q-input v-model.number="c.valor" class="col-6 col-md-2" type="number" min="0" step="0.01" label="Valor (R$)" outlined dense :readonly="travado" />
            <q-input v-model="c.justificativa" class="col" label="Justificativa *" outlined dense maxlength="500" :readonly="travado" />
            <q-btn v-if="!travado" flat round dense color="negative" icon="sym_r_close" :aria-label="`Tirar a corrida ${i + 1}`" @click="form.corridas.splice(i, 1)" />
          </div>
        </div>
        <p v-if="!form.corridas.length" class="vazio">Nenhuma corrida. Inclua as corridas ou desmarque “Houve utilização”.</p>
      </div>

      <!-- Combustível -->
      <div v-if="tipo === 'COMBUSTIVEL' && form.houveUtilizacao" class="bloco">
        <h2 class="titulo-secao">Abastecimentos da quinzena</h2>
        <div v-for="(b, i) in form.abastecimentos" :key="i" class="row q-col-gutter-sm items-center linha">
          <q-input v-model="b.data" class="col-6 col-md-2" type="date" stack-label label="Data *" outlined dense :min="a.periodoInicio" :max="a.periodoFim" :readonly="travado" />
          <q-input v-model="b.cupom" class="col-6 col-md-1" label="Cupom" outlined dense maxlength="30" :readonly="travado" />
          <q-select v-model="b.veiculoId" class="col-12 col-md-3" :options="opcoesVeiculosUnidade" emit-value map-options label="Veículo *" outlined dense :readonly="travado" />
          <q-input v-model="b.posto" class="col-12 col-md-2" label="Posto" outlined dense maxlength="150" :readonly="travado" />
          <q-select v-model="b.combustivel" class="col-6 col-md-1" :options="COMBUSTIVEIS_ABASTECIMENTO" emit-value map-options label="Comb. *" outlined dense :readonly="travado" />
          <q-input v-model.number="b.hodometro" class="col-6 col-md-1" type="number" min="0" label="Hodômetro" outlined dense :readonly="travado" />
          <q-input v-model.number="b.litros" class="col-6 col-md-1" type="number" min="0" step="0.001" label="Litros *" outlined dense :readonly="travado" />
          <q-input v-model.number="b.valor" class="col-5 col-md-1" type="number" min="0" step="0.01" label="R$ *" outlined dense :readonly="travado" />
          <q-btn v-if="!travado" flat round dense color="negative" icon="sym_r_close" :aria-label="`Tirar o abastecimento ${i + 1}`" @click="form.abastecimentos.splice(i, 1)" />
        </div>
        <p v-if="!form.abastecimentos.length" class="vazio">Nenhum abastecimento. Inclua os abastecimentos ou desmarque “Houve abastecimento”.</p>
      </div>

      <div v-if="(tipo === 'LOCACAO' || form.houveUtilizacao) && !travado" class="row items-center q-gutter-md">
        <q-btn outline color="primary" no-caps icon="sym_r_add" :label="tipo === 'LOCACAO' ? 'Incluir veículo' : tipo === 'APLICATIVO' ? 'Incluir corrida' : 'Incluir abastecimento'" @click="novaLinha" />
      </div>
      <p v-if="tipo === 'LOCACAO' || form.houveUtilizacao" class="q-my-none">
        <template v-if="tipo === 'LOCACAO'">{{ form.veiculos.length }} veículo(s) · km rodados: <strong>{{ totais.km.toLocaleString('pt-BR') }}</strong></template>
        <template v-else-if="tipo === 'APLICATIVO'">{{ form.corridas.length }} corrida(s) · <strong>{{ totais.km.toLocaleString('pt-BR') }} km</strong> · <strong>{{ formatarMoeda(totais.valor) }}</strong></template>
        <template v-else>Total: <strong>{{ totais.litros.toLocaleString('pt-BR', { maximumFractionDigits: 3 }) }} litros</strong> · <strong>{{ formatarMoeda(totais.valor) }}</strong></template>
      </p>

      <div class="bloco">
        <h2 class="titulo-secao">Avaliação e assinatura</h2>
        <div class="row q-col-gutter-md">
          <div class="col-12">
            <q-option-group v-model="form.avaliacao" :options="AVALIACOES" color="primary" inline :disable="travado" />
          </div>
          <q-input v-model="form.ocorrencias" class="col-12" type="textarea" autogrow label="Ocorrências" maxlength="4000" outlined dense :readonly="travado"
            hint="Obrigatório se a avaliação não for satisfatória." />
          <q-input v-model="form.responsavelNome" class="col-12 col-md-6" label="Quem atesta (nome) *" maxlength="150" outlined dense :readonly="travado" />
          <q-input v-model="form.responsavelCargo" class="col-12 col-md-6" label="Cargo" maxlength="150" outlined dense :readonly="travado" />
        </div>
        <p class="texto-secundario pequeno q-mb-none">
          O atestado assinado continua sendo feito no SEI: use “Baixar Word” para gerar o texto no modelo de sempre.
        </p>
      </div>
    </template>
  </section>
</template>

<style scoped>
.bloco { border: 1px solid var(--grp-interface); border-radius: 8px; padding: 1rem; }
.titulo-secao { font-size: 1.05rem; font-weight: 600; margin: 0 0 0.5rem; }
.linha { padding: 0.5rem 0; border-bottom: 1px dashed var(--grp-interface); }
.pequeno { font-size: 0.8rem; }
.link { color: var(--grp-texto-verde, #3E6B1F); font-weight: 600; }
.vazio {
  border: 1px dashed var(--grp-interface);
  border-radius: 8px;
  padding: 1.25rem;
  text-align: center;
  color: var(--grp-texto-secundario);
}
</style>
