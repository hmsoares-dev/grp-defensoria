<script setup lang="ts">
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { useOrdenacao } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { useAcesso } from '../inicio/usuario'
import { formatarData, formatarMoeda } from '../receita/formato'
import {
  type Conta,
  type DadosConta,
  type DadosFatura,
  type Fatura,
  formatarNumero,
  type Imovel,
  MESES_CURTOS,
  opcoesApoio,
  useApoioImoveis,
  useContas,
  useContratosDisponiveis,
  useExcluirRegistro,
  useSalvarRegistro,
} from './imoveis'

/** Contas de consumo da Unidade (água, energia, condomínio, telecom) e as faturas de cada mês. */
const props = defineProps<{ imovel: Imovel }>()
const $q = useQuasar()
const acesso = useAcesso('imoveis')
const lista = useContas(() => props.imovel.id)
const tipos = useApoioImoveis('TIPO_SERVICO')
const salvar = useSalvarRegistro(() => props.imovel.id)
const excluir = useExcluirRegistro(() => props.imovel.id)

const agora = new Date()
const anoAtual = agora.getFullYear()
const mesAtual = agora.getMonth() + 1
const ano = ref(anoAtual)
const anos = computed(() => {
  const todos = new Set<number>([anoAtual])
  for (const c of lista.data.value ?? []) for (const f of c.faturas) todos.add(f.ano)
  return [...todos].sort((a, b) => b - a)
})

const faturaDoMes = (c: Conta, mes: number) => c.faturas.find((f) => f.ano === ano.value && f.mes === mes)
const totalAno = (c: Conta) => c.faturas.filter((f) => f.ano === ano.value).reduce((s, f) => s + f.valor, 0)
const consumoAno = (c: Conta) => c.faturas.filter((f) => f.ano === ano.value).reduce((s, f) => s + (f.consumo ?? 0), 0)
const totalGeral = computed(() => (lista.data.value ?? []).reduce((s, c) => s + totalAno(c), 0))
const futuro = (mes: number) => ano.value > anoAtual || (ano.value === anoAtual && mes > mesAtual)

// ---------- Conta ----------
const dlgConta = ref(false)
const contaEditando = ref<Conta | null>(null)
const termoContrato = ref('')
const contratos = useContratosDisponiveis(termoContrato)
const formConta = reactive<DadosConta>({ tipoServicoId: null, fornecedor: '', identificador: null, contratoId: null, diaVencimento: null, ativo: true, observacao: null })
const erroConta = ref<string | null>(null)
const opcoesContrato = computed(() => {
  const l = (contratos.data.value ?? []).map((c) => ({ value: c.id, label: `${c.numeroAno} · ${c.fornecedores.join(', ')}` }))
  const atual = contaEditando.value
  if (atual?.contratoId && !l.some((o) => o.value === atual.contratoId)) l.unshift({ value: atual.contratoId, label: atual.contrato ?? '' })
  return l
})

function filtrarContrato(v: string, done: (fn: () => void) => void) {
  done(() => {
    termoContrato.value = v
  })
}

function abrirConta(c: Conta | null) {
  contaEditando.value = c
  Object.assign(formConta, {
    tipoServicoId: c?.tipoServicoId ?? null,
    fornecedor: c?.fornecedor ?? '',
    identificador: c?.identificador ?? null,
    contratoId: c?.contratoId ?? null,
    diaVencimento: c?.diaVencimento ?? null,
    ativo: c?.ativo ?? true,
    observacao: c?.observacao ?? null,
  })
  erroConta.value = null
  dlgConta.value = true
}

async function gravarConta() {
  erroConta.value = null
  try {
    await salvar.mutateAsync({
      base: 'contas',
      id: contaEditando.value?.id ?? null,
      versao: contaEditando.value?.versao ?? null,
      dados: { ...formConta, diaVencimento: formConta.diaVencimento || null },
    })
    dlgConta.value = false
  } catch (e) {
    erroConta.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
  }
}

function excluirConta(c: Conta) {
  $q.dialog({
    title: `Excluir a conta ${c.tipoServico.toLowerCase()} (${c.fornecedor})?`,
    message: 'Só é possível excluir conta sem faturas. Conta com faturas deve ser desativada.',
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(async () => {
    try {
      await excluir.mutateAsync({ base: 'contas', id: c.id })
    } catch (e) {
      $q.notify({ message: e instanceof ErroApi ? e.message : 'Não foi possível excluir.', color: 'negative' })
    }
  })
}

// ---------- Fatura ----------
const dlgFatura = ref(false)
const contaDaFatura = ref<Conta | null>(null)
const faturaEditando = ref<Fatura | null>(null)
const formFatura = reactive<DadosFatura>({ ano: anoAtual, mes: 1, vencimento: null, valor: null, consumo: null, numeroDocumento: null, dataPagamento: null, observacao: null })
const erroFatura = ref<string | null>(null)

function abrirFatura(c: Conta, mes: number) {
  const f = faturaDoMes(c, mes) ?? null
  contaDaFatura.value = c
  faturaEditando.value = f
  const venc = c.diaVencimento
    ? (() => {
        const [a, m] = mes === 12 ? [ano.value + 1, 1] : [ano.value, mes + 1]
        const dia = Math.min(c.diaVencimento!, new Date(a, m, 0).getDate())
        return `${a}-${String(m).padStart(2, '0')}-${String(dia).padStart(2, '0')}`
      })()
    : null
  Object.assign(formFatura, {
    ano: ano.value,
    mes,
    vencimento: f?.vencimento ?? venc,
    valor: f?.valor ?? null,
    consumo: f?.consumo ?? null,
    numeroDocumento: f?.numeroDocumento ?? null,
    dataPagamento: f?.dataPagamento ?? null,
    observacao: f?.observacao ?? null,
  })
  erroFatura.value = null
  dlgFatura.value = true
}

async function gravarFatura() {
  erroFatura.value = null
  try {
    await salvar.mutateAsync({
      base: `contas/${contaDaFatura.value!.id}/faturas`,
      id: faturaEditando.value?.id ?? null,
      versao: faturaEditando.value?.versao ?? null,
      dados: { ...formFatura, consumo: formFatura.consumo === ('' as unknown) ? null : formFatura.consumo },
    })
    dlgFatura.value = false
  } catch (e) {
    erroFatura.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
  }
}

async function excluirFatura() {
  try {
    await excluir.mutateAsync({ base: `contas/${contaDaFatura.value!.id}/faturas`, id: faturaEditando.value!.id })
    dlgFatura.value = false
  } catch (e) {
    erroFatura.value = e instanceof ErroApi ? e.message : 'Não foi possível excluir.'
  }
}

const { linhas: contas, ordenacao } = useOrdenacao(() => lista.data.value, {
  conta: (c) => c.tipoServico,
  total: (c) => totalAno(c),
})
</script>

<template>
  <section class="q-gutter-y-md">
    <div class="row items-center justify-between q-col-gutter-sm">
      <p class="col texto-secundario q-my-none">
        Cadastre cada conta (instalação, ligação ou linha) uma vez e lance a fatura de cada mês clicando no mês.
      </p>
      <q-select v-model="ano" :options="anos" label="Ano" outlined dense class="campo-ano" />
      <q-btn v-if="acesso.editar.value" unelevated color="primary" no-caps icon="sym_r_add" label="Nova conta" @click="abrirConta(null)" />
    </div>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="!lista.data.value?.length" class="vazio">Nenhuma conta de consumo cadastrada nesta Unidade.</p>
    <template v-else>
      <q-markup-table flat bordered dense class="tabela-grp tabela-faturas">
        <thead>
          <tr>
            <ThOrdenavel :ordenacao="ordenacao" chave="conta">Conta</ThOrdenavel>
            <th v-for="m in MESES_CURTOS" :key="m" class="text-right">{{ m }}</th>
            <ThOrdenavel :ordenacao="ordenacao" chave="total" alinhar="right">Total {{ ano }}</ThOrdenavel>
          </tr>
        </thead>
        <tbody>
          <tr v-for="c in contas" :key="c.id" :class="{ 'linha-estornada': !c.ativo }">
            <td class="conta">
              <div class="row no-wrap items-start">
                <strong class="col">{{ c.tipoServico }}</strong>
                <span class="acoes">
                  <q-btn v-if="acesso.editar.value" flat dense round size="sm" color="primary" icon="sym_r_edit" aria-label="Alterar conta" @click="abrirConta(c)" />
                  <q-btn v-if="acesso.completo.value" flat dense round size="sm" color="negative" icon="sym_r_delete" aria-label="Excluir conta" @click="excluirConta(c)" />
                </span>
              </div>
              <div class="texto-secundario">{{ c.fornecedor }}<template v-if="c.identificador"> · nº {{ c.identificador }}</template></div>
              <div v-if="c.contrato" class="texto-secundario">Contrato {{ c.contrato }}</div>
              <q-badge v-if="!c.ativo" color="grey-7" label="Inativa" />
            </td>
            <td v-for="m in 12" :key="m" class="text-right mes">
              <q-btn
                v-if="faturaDoMes(c, m)"
                flat
                dense
                no-caps
                color="primary"
                class="valor"
                :label="formatarNumero(faturaDoMes(c, m)!.valor)"
                :title="`${MESES_CURTOS[m - 1]}/${ano}: ${formatarMoeda(faturaDoMes(c, m)!.valor)}${faturaDoMes(c, m)!.consumo != null ? ` · ${formatarNumero(faturaDoMes(c, m)!.consumo)} ${c.unidadeConsumo ?? ''}` : ''}`"
                @click="abrirFatura(c, m)"
              />
              <q-btn
                v-else-if="acesso.editar.value && c.ativo && !futuro(m)"
                flat
                dense
                round
                size="sm"
                color="grey-6"
                icon="sym_r_add"
                :aria-label="`Lançar fatura de ${MESES_CURTOS[m - 1]}/${ano}`"
                @click="abrirFatura(c, m)"
              />
              <span v-else class="texto-secundario">—</span>
            </td>
            <td class="text-right">
              <strong class="codigo">{{ formatarMoeda(totalAno(c)) }}</strong>
              <div v-if="c.unidadeConsumo && consumoAno(c)" class="texto-secundario">{{ formatarNumero(consumoAno(c)) }} {{ c.unidadeConsumo }}</div>
            </td>
          </tr>
        </tbody>
        <tfoot>
          <tr>
            <td colspan="13" class="text-right"><strong>Total das contas em {{ ano }}</strong></td>
            <td class="text-right"><strong class="codigo">{{ formatarMoeda(totalGeral) }}</strong></td>
          </tr>
        </tfoot>
      </q-markup-table>
    </template>

    <q-dialog v-model="dlgConta">
      <q-card class="dialogo">
        <q-card-section><h2 class="titulo-dialogo">{{ contaEditando ? 'Alterar conta' : 'Nova conta de consumo' }}</h2></q-card-section>
        <q-card-section class="q-pt-none">
          <div class="row q-col-gutter-md">
            <q-select v-model="formConta.tipoServicoId" class="col-12 col-sm-6" :options="opcoesApoio(tipos.data.value, contaEditando?.tipoServicoId)" emit-value map-options label="Tipo *" outlined dense />
            <q-input v-model="formConta.fornecedor" class="col-12 col-sm-6" label="Concessionária ou fornecedor *" maxlength="150" outlined dense />
            <q-input v-model="formConta.identificador" class="col-12 col-sm-6" label="Nº da instalação, cliente ou linha" maxlength="60" outlined dense />
            <q-input v-model.number="formConta.diaVencimento" class="col-6 col-sm-3" type="number" min="1" max="31" label="Dia do vencimento" outlined dense />
            <div class="col-6 col-sm-3 flex items-center"><q-toggle v-model="formConta.ativo" color="primary" label="Ativa" /></div>
            <q-select
              v-model="formConta.contratoId"
              class="col-12"
              :options="opcoesContrato"
              emit-value
              map-options
              use-input
              input-debounce="300"
              clearable
              clear-icon="sym_r_close"
              label="Contrato (se a conta vem de um contrato, ex.: telefonia)"
              hint="Com contrato informado, o custo vem das faturas, não dos pagamentos do contrato."
              outlined
              dense
              @filter="filtrarContrato"
            />
            <q-input v-model="formConta.observacao" class="col-12" label="Observação" maxlength="1000" outlined dense />
          </div>
          <p v-if="erroConta" role="alert" class="aviso aviso--alerta q-mt-md"><q-icon name="sym_r_error" />{{ erroConta }}</p>
        </q-card-section>
        <q-card-actions align="right">
          <q-btn outline color="primary" no-caps label="Cancelar" @click="dlgConta = false" />
          <q-btn unelevated color="primary" no-caps label="Salvar" :loading="salvar.isPending.value" @click="gravarConta" />
        </q-card-actions>
      </q-card>
    </q-dialog>

    <q-dialog v-model="dlgFatura">
      <q-card class="dialogo">
        <q-card-section>
          <h2 class="titulo-dialogo">Fatura de {{ MESES_CURTOS[formFatura.mes - 1] }}/{{ formFatura.ano }}</h2>
          <p class="texto-secundario q-my-none">{{ contaDaFatura?.tipoServico }} · {{ contaDaFatura?.fornecedor }}</p>
        </q-card-section>
        <q-card-section class="q-pt-none">
          <fieldset :disabled="!acesso.editar.value" class="sem-borda">
            <div class="row q-col-gutter-md">
              <q-input v-model.number="formFatura.valor" class="col-6" type="number" min="0" step="0.01" label="Valor (R$) *" outlined dense autofocus />
              <q-input
                v-model.number="formFatura.consumo"
                class="col-6"
                type="number"
                min="0"
                step="0.001"
                :label="`Consumo${contaDaFatura?.unidadeConsumo ? ` (${contaDaFatura.unidadeConsumo})` : ''}`"
                outlined
                dense
              />
              <q-input v-model="formFatura.vencimento" class="col-6" type="date" stack-label label="Vencimento" outlined dense />
              <q-input v-model="formFatura.dataPagamento" class="col-6" type="date" stack-label label="Pago em" outlined dense />
              <q-input v-model="formFatura.numeroDocumento" class="col-12 col-sm-6" label="Nº do documento" maxlength="50" outlined dense />
              <q-input v-model="formFatura.observacao" class="col-12 col-sm-6" label="Observação" maxlength="1000" outlined dense />
            </div>
          </fieldset>
          <p v-if="faturaEditando?.vencimento && !faturaEditando.dataPagamento" class="texto-secundario q-mt-sm q-mb-none">
            Vence em {{ formatarData(faturaEditando.vencimento) }}.
          </p>
          <p v-if="erroFatura" role="alert" class="aviso aviso--alerta q-mt-md"><q-icon name="sym_r_error" />{{ erroFatura }}</p>
        </q-card-section>
        <q-card-actions align="right">
          <q-btn v-if="faturaEditando && acesso.completo.value" flat color="negative" no-caps icon="sym_r_delete" label="Excluir" class="q-mr-auto" @click="excluirFatura" />
          <q-btn outline color="primary" no-caps label="Cancelar" @click="dlgFatura = false" />
          <q-btn v-if="acesso.editar.value" unelevated color="primary" no-caps label="Salvar" :loading="salvar.isPending.value" @click="gravarFatura" />
        </q-card-actions>
      </q-card>
    </q-dialog>
  </section>
</template>

<style scoped>
.dialogo { width: 620px; max-width: 95vw; }
.campo-ano { width: 110px; }
.tabela-faturas .mes { padding-left: 2px; padding-right: 2px; }
.tabela-faturas .valor { font-variant-numeric: tabular-nums; min-width: 0; padding: 0 4px; }
.tabela-faturas { font-size: 0.8rem; }
.tabela-faturas :deep(th), .tabela-faturas :deep(td) { padding-left: 4px; padding-right: 4px; }
.conta { min-width: 170px; max-width: 220px; white-space: normal; }
.acoes { white-space: nowrap; }
.sem-borda { border: 0; padding: 0; margin: 0; min-width: 0; }
.vazio { border: 1px dashed var(--grp-interface); border-radius: 8px; padding: 2rem; text-align: center; color: var(--grp-texto-secundario); }
</style>
