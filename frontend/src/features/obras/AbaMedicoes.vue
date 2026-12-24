<script setup lang="ts">
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { useOrdenacao } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { computed, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { useRegistroAberto } from '../../api/registroAberto'
import { useAcesso } from '../inicio/usuario'
import { formatarData, formatarMoeda, hojeIso } from '../receita/formato'
import {
  type BoletimMedicao,
  type LinhaMedicao,
  type Obra,
  urlBoletimMedicao,
  useAcaoMedicao,
  useBoletim,
  useMedicoes,
  usePlanilha,
  useSalvarMedicao,
} from './obras'

/**
 * Medições da obra (gestão interna): quanto de cada item da planilha foi executado em cada período. A medição nasce
 * em rascunho; Gestor ou Administrador aprova; só o Administrador reabre uma aprovada.
 */
const props = defineProps<{ obra: Obra }>()
const $q = useQuasar()
const { editar: podeEditar, completo: podeAprovar } = useAcesso('obras')
/** Reabrir medição aprovada é uma tarefa à parte no perfil de acesso. */
const podeReabrir = useAcesso('obras.reabertura-medicao').editar

const obraId = computed(() => props.obra.id)
const medicoes = useMedicoes(obraId)
const planilha = usePlanilha(obraId)
const salvar = useSalvarMedicao(obraId)
const acao = useAcaoMedicao(obraId)

/** null: nenhuma aberta; 'nova': lançando; número: medição aberta */
const aberta = ref<number | 'nova' | null>(null)
const idAberta = computed(() => (typeof aberta.value === 'number' ? aberta.value : null))
const boletim = useBoletim(obraId, idAberta)

const form = ref({ periodoInicio: '', periodoFim: '', observacao: '' })
const quantidades = ref<Record<number, string>>({})
const erro = ref<string | null>(null)
const aviso = ref<string | null>(null)

const numero = (v: number) => v.toLocaleString('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
const temPlanilha = computed(() => (planilha.data.value?.itens.length ?? 0) > 0)
const medicaoAberta = computed(() => {
  const b = boletim.data.value
  return b && b.medicao ? b.medicao : null
})
const editavel = computed(() => podeEditar.value && (aberta.value === 'nova' || medicaoAberta.value?.situacao === 'RASCUNHO'))
const linhas = computed<LinhaMedicao[]>(() => (aberta.value == null ? [] : (boletim.data.value?.linhas ?? [])))

/** Agrupa por etapa, na ordem da planilha. */
const grupos = computed(() => {
  const g: { etapa: string; linhas: LinhaMedicao[] }[] = []
  for (const l of linhas.value) {
    let x = g.find((y) => y.etapa === l.etapa)
    if (!x) g.push((x = { etapa: l.etapa, linhas: [] }))
    x.linhas.push(l)
  }
  return g
})

function lerQuantidade(t: string | undefined): number {
  if (!t || !t.trim()) return 0
  const limpo = t.trim().replace(/\s/g, '')
  const n = limpo.includes(',') ? limpo.replace(/\./g, '').replace(',', '.') : limpo
  return /^\d+(\.\d{1,2})?$/.test(n) ? Number(n) : NaN
}
const nesta = (l: LinhaMedicao) => lerQuantidade(quantidades.value[l.itemId])
const acumulado = (l: LinhaMedicao) => Math.round((l.anterior + (nesta(l) || 0)) * 100) / 100
const passou = (l: LinhaMedicao) => acumulado(l) > l.quantidadeContratada
const valorNesta = (l: LinhaMedicao) => Math.round((nesta(l) || 0) * l.precoUnitario * 100) / 100
const totalNesta = computed(() => Math.round(linhas.value.reduce((s, l) => s + valorNesta(l), 0) * 100) / 100)

function preencher(b: { medicao: BoletimMedicao['medicao'] | null; linhas: LinhaMedicao[] }) {
  const q: Record<number, string> = {}
  for (const l of b.linhas) if (l.nesta) q[l.itemId] = numero(l.nesta)
  quantidades.value = q
  if (b.medicao) {
    form.value = {
      periodoInicio: b.medicao.periodoInicio,
      periodoFim: b.medicao.periodoFim,
      observacao: b.medicao.observacao ?? '',
    }
  }
}
const boletimAberto = useRegistroAberto<{ medicao: BoletimMedicao['medicao'] | null; linhas: LinhaMedicao[] }>({
  registro: () => boletim.data.value,
  chave: (b) => b.medicao?.id ?? 'nova',
  versao: (b) => b.medicao?.versao ?? null,
  dados: (b) => [b.medicao?.periodoInicio, b.medicao?.periodoFim, b.medicao?.observacao, b.linhas.map((l) => [l.itemId, l.nesta])],
  preencher,
  estado: () => [form.value, quantidades.value],
})

function abrirNova() {
  erro.value = null
  aviso.value = null
  const ultima = medicoes.data.value?.at(-1)
  let inicio = ''
  if (ultima) {
    const d = new Date(`${ultima.periodoFim}T12:00:00`)
    d.setDate(d.getDate() + 1)
    inicio = d.toISOString().slice(0, 10)
  }
  form.value = { periodoInicio: inicio, periodoFim: '', observacao: '' }
  quantidades.value = {}
  aberta.value = 'nova'
  boletimAberto.reiniciar()
}

function abrir(id: number) {
  erro.value = null
  aviso.value = null
  aberta.value = id
  boletimAberto.reiniciar()
}

async function gravar() {
  erro.value = null
  aviso.value = null
  if (!form.value.periodoInicio || !form.value.periodoFim) return void (erro.value = 'Informe o início e o fim do período medido.')
  const itens: { itemId: number; quantidade: number }[] = []
  for (const l of linhas.value) {
    const q = nesta(l)
    if (Number.isNaN(q)) return void (erro.value = `Quantidade inválida no item ${l.codigo}: use números como 12,50.`)
    if (q > 0) itens.push({ itemId: l.itemId, quantidade: q })
  }
  try {
    const r = await salvar.mutateAsync({
      id: idAberta.value,
      versao: boletimAberto.versao.value,
      dados: { ...form.value, observacao: form.value.observacao || null, itens },
    })
    aberta.value = r.medicao.id
    boletimAberto.gravado(r)
    aviso.value = `Medição ${r.medicao.numero} salva: ${formatarMoeda(r.medicao.valor)} no período.`
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar a medição.'
  }
}

function executar(tipo: 'aprovacao' | 'reabertura' | 'exclusao') {
  const m = medicaoAberta.value
  if (!m) return
  const textos = {
    aprovacao: { titulo: `Aprovar a medição ${m.numero}?`, msg: 'Depois de aprovada ela não pode ser alterada e entra no medido do cronograma.', ok: 'Aprovar', cor: 'primary' },
    reabertura: { titulo: `Reabrir a medição ${m.numero}?`, msg: 'Ela volta a rascunho e sai do medido do cronograma até ser aprovada de novo.', ok: 'Reabrir', cor: 'primary' },
    exclusao: { titulo: `Excluir a medição ${m.numero}?`, msg: 'As quantidades lançadas serão apagadas.', ok: 'Excluir', cor: 'negative' },
  }[tipo]
  erro.value = null
  aviso.value = null
  $q.dialog({
    title: textos.titulo,
    message: textos.msg,
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: textos.ok, unelevated: true, color: textos.cor },
  }).onOk(async () => {
    try {
      await acao.mutateAsync({ id: m.id, acao: tipo })
      if (tipo === 'exclusao') {
        aberta.value = null
        aviso.value = `Medição ${m.numero} excluída.`
      } else {
        aviso.value = tipo === 'aprovacao' ? `Medição ${m.numero} aprovada.` : `Medição ${m.numero} reaberta.`
      }
    } catch (e) {
      erro.value = e instanceof ErroApi ? e.message : 'Não foi possível concluir.'
    }
  })
}

const { linhas: medicoesOrdenadas, ordenacao } = useOrdenacao(() => medicoes.data.value, {
  numero: (m) => m.numero,
  periodo: (m) => m.periodoInicio,
  valor: (m) => m.valor,
  acumulado: (m) => m.valorAcumulado,
  percentual: (m) => m.percentualAcumulado,
  situacao: (m) => m.situacao,
})
</script>

<template>
  <section class="q-gutter-y-md">
    <p class="texto-secundario q-my-none">
      Boletins de medição: quantidade executada de cada item da planilha no período. O acumulado de um item não pode
      passar da quantidade contratada. Controle interno: o TCE-SP não pede as medições.
    </p>

    <p v-if="!planilha.isPending.value && !temPlanilha" class="vazio">
      Importe a planilha orçamentária (aba Planilha orçamentária) para lançar medições.
    </p>

    <template v-else>
      <p v-if="aviso" role="status" class="aviso"><q-icon name="sym_r_check_circle" />{{ aviso }}</p>
      <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>

      <div class="row items-center justify-between">
        <h2 class="titulo-secao q-my-none">Medições</h2>
        <q-btn v-if="podeEditar && aberta !== 'nova'" unelevated color="primary" no-caps icon="sym_r_add" label="Nova medição" @click="abrirNova" />
      </div>

      <p v-if="medicoes.data.value && !medicoes.data.value.length" class="texto-secundario">Nenhuma medição lançada.</p>
      <q-markup-table v-else-if="medicoes.data.value" flat bordered dense class="tabela-grp">
        <thead>
          <tr>
            <ThOrdenavel :ordenacao="ordenacao" chave="numero">Nº</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="periodo">Período</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="valor" alinhar="right">Valor no período</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="acumulado" alinhar="right">Acumulado</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="percentual" alinhar="right">% da planilha</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="situacao">Situação</ThOrdenavel>
            <th></th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="m in medicoesOrdenadas" :key="m.id" :class="{ selecionada: aberta === m.id }">
            <td>{{ m.numero }}</td>
            <td>{{ formatarData(m.periodoInicio) }} a {{ formatarData(m.periodoFim) }}</td>
            <td class="text-right codigo">{{ numero(m.valor) }}</td>
            <td class="text-right codigo">{{ numero(m.valorAcumulado) }}</td>
            <td class="text-right codigo">{{ numero(m.percentualAcumulado) }}%</td>
            <td>
              <q-badge v-if="m.situacao === 'APROVADA'" color="primary" label="Aprovada" />
              <q-badge v-else outline color="primary" label="Rascunho" />
            </td>
            <td class="text-right">
              <q-btn flat dense no-caps color="primary" icon="sym_r_open_in_new" label="Abrir" @click="abrir(m.id)" />
              <q-btn flat dense no-caps color="primary" icon="sym_r_download" label="Boletim" :href="urlBoletimMedicao(obra.id, m.id)" />
            </td>
          </tr>
        </tbody>
      </q-markup-table>

      <div v-if="aberta != null" class="editor">
        <div class="row items-center justify-between q-mb-sm">
          <h3 class="titulo-secao q-my-none">
            {{ aberta === 'nova' ? 'Nova medição' : `Medição ${medicaoAberta?.numero ?? ''}` }}
            <q-badge v-if="medicaoAberta?.situacao === 'APROVADA'" color="primary" class="q-ml-sm" label="Aprovada" />
          </h3>
          <q-btn flat dense no-caps color="primary" icon="sym_r_close" label="Fechar" @click="aberta = null" />
        </div>
        <p v-if="medicaoAberta?.aprovadaPor" class="texto-secundario q-mt-none">
          Aprovada por {{ medicaoAberta.aprovadaPor }} em {{ formatarData(medicaoAberta.aprovadaEm!.slice(0, 10)) }}.
        </p>

        <div class="row q-col-gutter-md">
          <q-input v-model="form.periodoInicio" class="col-6 col-md-3" type="date" stack-label label="Início do período *" outlined dense :readonly="!editavel" />
          <q-input v-model="form.periodoFim" class="col-6 col-md-3" type="date" stack-label label="Fim do período *" outlined dense :max="hojeIso()" :readonly="!editavel" />
          <q-input v-model="form.observacao" class="col-12 col-md-6" label="Observação" maxlength="2000" outlined dense autogrow :readonly="!editavel" />
        </div>

        <p v-if="boletim.isPending.value" class="texto-secundario">Carregando…</p>
        <div v-else class="tabela-rolagem q-mt-md">
          <q-markup-table flat bordered dense class="tabela-grp">
            <thead>
              <tr>
                <th class="text-left">Código</th>
                <th class="text-left">Descrição</th>
                <th class="text-left">Un.</th>
                <th class="text-right">Contratado</th>
                <th class="text-right">Anterior</th>
                <th class="text-right">Nesta medição</th>
                <th class="text-right">Acumulado</th>
                <th class="text-right">Saldo</th>
                <th class="text-right">Preço unit.</th>
                <th class="text-right">Valor nesta</th>
              </tr>
            </thead>
            <tbody>
              <template v-for="g in grupos" :key="g.etapa">
                <tr class="linha-etapa"><td colspan="10">{{ g.etapa }}</td></tr>
                <tr v-for="l in g.linhas" :key="l.itemId" :class="{ excedido: passou(l) }">
                  <td class="codigo">{{ l.codigo }}</td>
                  <td class="quebra">{{ l.descricao }}</td>
                  <td>{{ l.unidade }}</td>
                  <td class="text-right codigo">{{ numero(l.quantidadeContratada) }}</td>
                  <td class="text-right codigo">{{ numero(l.anterior) }}</td>
                  <td class="text-right">
                    <input
                      v-if="editavel"
                      v-model="quantidades[l.itemId]"
                      class="entrada codigo"
                      inputmode="decimal"
                      :aria-label="`Quantidade medida de ${l.codigo}`"
                    />
                    <span v-else class="codigo">{{ numero(l.nesta) }}</span>
                  </td>
                  <td class="text-right codigo">{{ numero(acumulado(l)) }}</td>
                  <td class="text-right codigo">{{ numero(Math.round((l.quantidadeContratada - acumulado(l)) * 100) / 100) }}</td>
                  <td class="text-right codigo">{{ numero(l.precoUnitario) }}</td>
                  <td class="text-right codigo">{{ numero(valorNesta(l)) }}</td>
                </tr>
              </template>
              <tr class="linha-total">
                <td colspan="9">Total desta medição</td>
                <td class="text-right codigo">{{ numero(totalNesta) }}</td>
              </tr>
            </tbody>
          </q-markup-table>
        </div>
        <p v-if="linhas.some(passou)" class="texto-alerta q-mt-sm">
          Há item com acumulado acima do contratado (em vermelho): o GRP não deixa salvar assim.
        </p>

        <div class="row q-gutter-sm q-mt-md">
          <q-btn v-if="editavel" unelevated color="primary" no-caps icon="sym_r_save" label="Salvar medição" :loading="salvar.isPending.value" @click="gravar" />
          <template v-if="medicaoAberta">
            <q-btn v-if="podeAprovar && medicaoAberta.situacao === 'RASCUNHO'" outline color="primary" no-caps icon="sym_r_verified" label="Aprovar" @click="executar('aprovacao')" />
            <q-btn v-if="podeReabrir && medicaoAberta.situacao === 'APROVADA'" outline color="primary" no-caps icon="sym_r_lock_open" label="Reabrir" @click="executar('reabertura')" />
            <q-btn flat color="primary" no-caps icon="sym_r_download" label="Baixar boletim (Excel)" :href="urlBoletimMedicao(obra.id, medicaoAberta.id)" />
            <q-btn v-if="podeAprovar && medicaoAberta.situacao === 'RASCUNHO'" flat color="negative" no-caps icon="sym_r_delete" label="Excluir" @click="executar('exclusao')" />
          </template>
        </div>
      </div>
    </template>
  </section>
</template>

<style scoped>
.titulo-secao { font-size: 1.1rem; font-weight: 600; }
.editor {
  border: 1px solid var(--grp-interface);
  border-radius: 8px;
  padding: 1rem;
}
.tabela-rolagem { overflow-x: auto; }
.linha-etapa td { font-weight: 600; background: var(--grp-fundo-creme); }
.linha-total td { font-weight: 700; border-top: 2px solid var(--grp-interface); }
.quebra { white-space: normal; min-width: 240px; }
.selecionada td { background: var(--grp-fundo-creme); }
.excedido td { color: var(--grp-alerta, #A1260D); font-weight: 600; }
.entrada {
  width: 100px;
  text-align: right;
  border: 1px solid var(--grp-interface);
  border-radius: 4px;
  padding: 2px 6px;
  font: inherit;
}
.entrada:focus { outline: 2px solid var(--q-primary); outline-offset: 1px; }
.vazio {
  border: 1px dashed var(--grp-interface);
  border-radius: 8px;
  padding: 2rem;
  text-align: center;
  color: var(--grp-texto-secundario);
}
</style>
